"""PARADISO Map 3.3. Resolve §8.2 against the project's unrounded metric records.

Run with --extract once to recover the inherited geometry from the ALPHA revision.
Ordinary rebuilds work entirely from the reviewed Phase 1 sources on disk.
"""
from __future__ import annotations

import argparse
import csv
import io
from itertools import combinations
import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PD = ROOT / "PARADISO"
SOURCE = PD / "source"
GAME = ROOT / "game/src/main/resources/maps/PARADISO"
QA = PD / "QA/Phase_01"
BASE = "7af3b9e1e5a1a9be3a89971a5987872ff8969600"
BUILD = "0.0.2.5"
VERSION = "3.3"
sys.path.insert(0, str(ROOT / "game/build/paradiso-tools"))

import shapely as sh
import numpy as np
from PIL import Image
from shapely import Polygon, LineString, Point, get_coordinates, union_all


def require(condition, description):
    if not condition:
        raise ValueError(description)


def extract():
    def inherited(name):
        return subprocess.check_output(
            ["git", "show", f"{BASE}:Paradiso_Engineer_Reference/{name}"], cwd=ROOT)

    SOURCE.mkdir(parents=True, exist_ok=True)
    records = json.loads(inherited("world_geometry_2.3.geojson"))["features"]
    # The city limits, district rings and Palm Canal moved in Map 3.1.
    # Only retain the unchanged boundaries and natural waterways here.
    rings = {}
    for feature in records:
        p, geom = feature["properties"], feature["geometry"]
        if p["kind"] in ("county", "island", "water", "river"):
            key = "Lutetia River" if p["id"] == "Puerto River" else p["id"]
            c = geom["coordinates"]
            rings[key] = c[0] if geom["type"] == "Polygon" else c
    profiles = {}
    for row in csv.DictReader(io.StringIO(inherited("river_profile_register.csv").decode())):
        name = row["river"].replace("Puerto River", "Lutetia River")
        i = int(row["vertex"])
        pair = [float(row["x_east_m"]), float(row["y_north_m"])]
        require(np.allclose(pair, rings[name][i], rtol=0, atol=.0005), name)
        require(i == len(profiles.setdefault(name, [])), "river station order")
        profiles[name].append([float(row["design_water_surface_m"]), float(row["design_bed_m"])])
    doc = dict(revision=BASE, axes="E,N metres, heights relative to mean sea level",
               coordinates=rings, water_and_bed_m=profiles)
    (SOURCE / "metric.json").write_text(json.dumps(doc, indent=2) + "\n", encoding="utf8")
    for name in ("terrain_5m_conditioned.tif", "land_use_5m.tif", "island_mask_1m.tif"):
        (SOURCE / name).write_bytes(inherited(name))


def pairs(s):
    return [[float(x), float(y)] for x, y in re.findall(r"\(([-\d.]+),\s*([-\d.]+)\)", s)]


def geometry():
    """Read the same unrounded rings as Island and convert positive north to -Z."""
    data = json.loads((GAME/"geography.geojson").read_text(encoding="utf8"))
    require(data["version"] == VERSION, "Rebuild the Map 3.3 geography register first")
    result = {}
    for f in data["features"]:
        g = f["geometry"]
        p = g["coordinates"] if g["type"] == "LineString" else g["coordinates"][0]
        if g["type"] == "MultiPolygon":
            p = p[0]
        result[f["id"]] = dict(f["properties"], points=np.array(p)*[1, -1],
                               shape=sh.transform(sh.geometry.shape(g), lambda xy: xy*[1,-1]))
    return result


def districts(rows, county, route):
    """Recover shared intersections from the decimetre district table.

    An urban vertex on the coastline, on Route 1 or at a district T junction
    must stay on that line. Use the incident straight lines to reconstruct its
    unrounded position, once per shared point. Never fit vertices to areas.
    """
    rings = {row[0]: [tuple(p) for p in pairs(row[-1])] for row in rows}
    adjacent = {}
    for key, ring in rings.items():
        require(len(ring) >= 4 and ring[0] == ring[-1], f"{key} closure")
        for a, b in zip(ring, ring[1:]):
            adjacent.setdefault(a, set()).add(b)
            adjacent.setdefault(b, set()).add(a)

    references = [county.exterior, route]
    controls = [*county.exterior.coords, *route.coords, *get_coordinates(county.exterior.intersection(route))]
    resolved = {}
    for p, neighbors in adjacent.items():
        candidates, inferred = list(controls), []
        # A district boundary can meet the straight edge of two other
        # districts, splitting the long edge at an intermediate station.
        chords = [LineString([a, b]) for a, b in combinations(sorted(neighbors), 2)]
        for axis in range(2):
            if not any(q[axis] == p[axis] for q in neighbors):
                continue
            cut = LineString([(p[0]-1, p[1]), (p[0]+1, p[1])] if axis else
                             [(p[0], p[1]-1), (p[0], p[1]+1)])
            for line in references + chords:
                cross = line.intersection(cut)
                if cross.geom_type == "Point" and not cross.is_empty:
                    (candidates if line in references else inferred).append(cross.coords[0])
        # Within half of the last printed unit on BOTH axes. Shared straight
        # boundaries may coincide with a printed tie such as -804.95.
        # The unrounded county and route have priority over a chord inferred
        # from neighbouring district vertices, which are themselves rounded.
        for source in (candidates, inferred):
            close = [tuple(q) for q in source if max(abs(p[i]-q[i]) for i in (0, 1)) <= .05000001]
            if close:
                break
        require(len(set((round(x, 8), round(y, 8)) for x, y in close)) <= 1,
                f"Ambiguous district control {p}: {close}")
        resolved[p] = close[0] if close else p
    return {key: [resolved[p] for p in ring] for key, ring in rings.items()}


def bends(line, profile, crossings):
    """Keep survey stations and deck approaches fixed. Interpolate in chainage."""
    points = np.asarray(line.coords)
    distances = np.r_[0., np.cumsum(np.linalg.norm(np.diff(points, axis=0), axis=1))]
    decks = [line.project(c) for c in crossings]
    out, levels, controls = [], [], []
    for i, (a, b) in enumerate(zip(points, points[1:])):
        controls.append(len(out))
        length = distances[i+1]-distances[i]
        normal = np.array([a[1]-b[1], b[0]-a[0]]) / length
        # Let the current carry on round a corner instead of folding the
        # banks like a sheet of paper. Keep the mouth aimed at the shore.
        def tangent(j):
            if j == 0 or j == len(points)-1:
                return 0.
            chord = points[j+1]-points[j-1]
            return np.clip(chord @ normal / np.linalg.norm(chord), -.43, .43)
        for t in np.arange(n := max(2, round(length/7))) / n:
            d = length*t
            fade = min([1.] + [np.clip((abs(distances[i]+d-x)-11)/65, 0, 1) for x in decks])
            phase = i*2.37 + line.length*.019
            # Alternate long sweeps with shorter, asymmetric return bends.
            # A flat-ended envelope preserves each station's shared tangent.
            wave = 2*np.pi*t
            sweep = np.sin(wave + phase + .45*np.sin(wave-phase))
            ripple = np.sin((2.3+.32*np.cos(phase))*wave - phase)
            drift = min(29., length*.083, length**2*.00034)*np.sin(np.pi*t)**2 * (
                .94*sweep + .22*ripple + .38*np.cos(phase*1.7))
            turn = d*(1-t)**2*tangent(i) - (length-d)*t*t*tangent(i+1)
            offset = (drift + turn)*fade**2*(3-2*fade)
            out.append((a+t*(b-a)+normal*offset).tolist())
            levels.append([(1-t)*u+t*v for u,v in zip(profile[i],profile[i+1])])
    controls.append(len(out))
    out.append(points[-1].tolist())
    levels.append(profile[-1])
    curve = LineString(out)
    require(curve.is_simple and np.array_equal(np.array(out)[controls],points), "river controls")
    require(all(abs(curve.distance(c)-line.distance(c))<1e-6 for c in crossings), f"crossing moved {[(line.distance(c),curve.distance(c)) for c in crossings]}")
    return curve, levels, controls


def annex(row, core, county, taken):
    # Planning vertices are printed to whole metres. Resolve a shared control
    # first, then a point on an edge, within the half-metre rounding diagonal.
    vertices = []
    for a in pairs(row[3]):
        pt = Point(a)
        for bound in (core.exterior, county.exterior):
            near = min(bound.coords, key=lambda b: pt.distance(Point(b)))
            if pt.distance(Point(near)) <= .71:
                a = near
                break
            if pt.distance(bound) <= .71:
                a = bound.interpolate(bound.project(pt)).coords[0]
                break
        vertices.append(a)
    require(vertices[0] == vertices[-1], row[0]+" closure")
    # SU-D4 doubles back on the rounded county edge. Discard line remnants.
    raw = sh.make_valid(Polygon(vertices)).intersection(county).difference(taken)
    land = union_all([p for p in sh.get_parts(raw) if p.geom_type == "Polygon"])
    require(abs(land.area-int(row[2])) < 200, row[0]+" exceeds planning tolerance")
    return land


def build():
    source = json.loads((SOURCE / "metric.json").read_text(encoding="utf8"))
    gdd = (ROOT / "GDD.md").read_text(encoding="utf8")
    require(f"Map Version {VERSION} defines" in gdd, "Review the GDD map revision")
    route = LineString(pairs(next(l for l in gdd.splitlines() if l.startswith("| R1 |"))))
    section = gdd.split("### 8.2. National geography", 1)[1].split("### 8.3.", 1)[0]
    lines = section.splitlines()
    rows = [[s.strip() for s in line.strip("|").split("|")] for line in lines if line.startswith("| ")]
    precision = source["coordinates"]
    errors = []
    district_errors = []
    features = []

    def record(kind, key, display, printed=None, **props):
        coords = precision[key]
        linear = kind in ("river", "canal")
        if printed is not None:
            require(len(coords) == len(printed), f"{key} vertex count")
            # A closed polygon's starting vertex and winding are immaterial.
            if linear:
                error = np.max(np.abs(np.array(coords) - np.array(printed)))
            else:
                require(coords[0] == coords[-1] and printed[0] == printed[-1], f"{key} closure")
                error = min(np.max(np.abs(np.roll(c, i, axis=0) - printed[:-1]))
                            for c in (coords[:-1], coords[-2::-1]) for i in range(len(coords)-1))
            limit = .05000001 if kind == "district" else .00050001
            require(error <= limit, f"{key} differs from §8.2 by {error} m")
            (district_errors if kind == "district" else errors).append(float(error))
        geom = (LineString if linear else Polygon)(coords)
        require(geom.is_valid and geom.is_simple, f"invalid {key}")
        features.append(dict(type="Feature", id=key, properties=dict(kind=kind, name=display, **props),
                             geometry=geom.__geo_interface__))
        return geom

    island = record("island", "PD", "PARADISO", pairs(next(l for l in lines if l.startswith("**Coastline**"))))
    require(abs(island.area - 10_000_000) < .00001, "coast area")
    counties, places, cities, district_areas = [], {}, {}, {}
    city_rows = [r for r in rows if len(r) == 7 and r[2] in ("PC", "RS", "SU", "VT")]
    annexes = {r[1]:r for r in rows if re.fullmatch(r"[A-Z]{2}-D[1-4]-A1",r[0])}
    require(len(annexes)==14,"Map 3.3 annex count")
    for county, city, cid, area, population, city_area, bounds in city_rows:
        contour = next(l for l in lines if l.startswith(f"**{county} County boundary."))
        poly = record("county", "COUNTY-" + cid, county, pairs(contour), city=cid)
        require(abs(poly.area - float(area)*1e6) < .51, county)
        counties.append(poly)
        places[cid] = city
        parts, residents = [], 0
        district_rows = [r for r in rows if re.fullmatch(cid+r"-D[1-4]",r[0])]
        precision.update(districts(district_rows, poly, route))
        core = taken = union_all([Polygon(precision[r[0]]) for r in district_rows])
        for did, label, people, meters, ring in district_rows:
            district = record("district", did, label, pairs(ring), city=cid, population=int(people))
            original = district.area
            extra = annexes.get(did)
            if extra:
                land = annex(extra, core, poly, taken)
                district = district.union(land)
                taken = taken.union(land)
                require(district.is_valid and district.geom_type in ("Polygon","MultiPolygon"), did)
                features[-1]["geometry"] = district.__geo_interface__
                features[-1]["properties"].update(annex=extra[0], core=precision[did])
            require(abs(original + (int(extra[2]) if extra else 0) - int(meters)) < 1, did+" core area")
            district_areas[did] = dict(measured_m2=district.area, gdd_m2=int(meters), core_m2=original,
                                       delta_m2=district.area-int(meters))
            parts.append(district)
            residents += int(people)
        require(len(parts) == 4 and residents == int(population), city)
        urban = union_all(parts)
        require(urban.geom_type == "Polygon" and urban.is_valid, f"{city} split or gap")
        require(abs(sum(p.area for p in parts)-urban.area) < .00001, city + " overlap")
        require(np.allclose(urban.bounds, np.array(pairs(bounds)).ravel(), rtol=0, atol=.50000001),
                city + " bounds")
        require(urban.difference(poly).area < .00001, f"{city} outside county")
        require(abs(urban.area - float(city_area)*1e6) < 500, f"{city} area")
        precision[cid] = list(urban.exterior.coords)
        record("city", cid, city, county="COUNTY-"+cid, population=residents)
        features[-1]["geometry"] = urban.__geo_interface__
        cities[cid] = dict(area_m2=urban.area, bounds_EN=urban.bounds, population=residents)
    city_total = sum(place["area_m2"] for place in cities.values())
    require(len(district_areas) == 16 and sum(p["population"] for p in cities.values()) == 500,
            "district register")
    planned = sum(a["gdd_m2"] for a in district_areas.values())
    require(abs(planned-4_008_000)<500 and abs(city_total-planned)<500, "combined city area")
    union = union_all(counties)
    overlap = sum(c.area for c in counties) - union.area
    gap = island.symmetric_difference(union).area
    require(len(counties) == 4 and abs(overlap) < .00001 and gap < .00001, "county partition")
    lake = record("lake", "Great Lake", "Lake Eden", surface=65)
    require(abs(lake.area - 600_000) < .00001 and island.contains(lake), "Great Lake")
    waterways = {}
    for name, width, direction, verts in (r for r in rows if len(r) == 4 and r[1].isdigit()):
        key = {"Esmerelda River":"Emerald River", "Delgado River":"Lutetia River"}.get(name,name)
        canal = name == "Palm Canal"
        coords = pairs(verts)
        if canal:
            policy = json.loads((SOURCE / "canal.json").read_text(encoding="utf8"))
            precision[name] = coords
            line = LineString(coords)
            require(Polygon(precision["PC"]).covers(line.buffer(float(width)/2)), "canal outside Paradise City")
            levels = [policy["west_m"] + (policy["east_m"]-policy["west_m"]) * line.project(Point(p), normalized=True)
                      for p in coords]
            profile = [[h, h-policy["depth_m"]] for h in levels]
        else:
            profile = source["water_and_bed_m"][key]
        require(len(profile) == len(coords) and all(w > b for w, b in profile), name)
        require(all(b[0] < a[0] for a, b in zip(profile, profile[1:])), f"{name} grade")
        curve = record("canal" if canal else "river", key, name, coords, width=float(width),
                       profile=profile, provisional=canal)
        if not canal:
            decks = [Point(float(row[3]),float(row[4])) for row in
                     ([s.strip() for s in line.strip("|").split("|")]
                      for line in gdd.splitlines() if re.match(r"^\| BR-\d{2} \|",line)) if row[2]==name]
            shaped, grades, controls = bends(curve,profile,decks)
            features[-1]["geometry"] = shaped.__geo_interface__
            features[-1]["properties"].update(profile=grades,controls=controls)
            start, end = Point(curve.coords[0]), Point(curve.coords[-1])
            if profile[0][0] == 65:
                require(lake.exterior.distance(start) < .00001, name + " outlet")
            target = lake if profile[-1][0] == 65 else island
            require(target.exterior.distance(end) < .00001, name + " mouth")
        waterways[name] = {"stations": len(coords), "length_m": round(curve.length, 4), "width_m": int(width),
                           "surface_m": [p[0] for p in profile], "provisional": canal}
        if not canal:
            waterways[name].update(interpolated_length_m=round(shaped.length,4),
                                   interpolated_stations=len(grades),
                                   crossing_offsets_m=[round(shaped.distance(c),6) for c in decks])
    require(len(waterways) == 6 and len(features) == 32, "incomplete register")
    GAME.mkdir(parents=True, exist_ok=True)
    QA.mkdir(parents=True, exist_ok=True)
    geo = dict(type="FeatureCollection", map="PARADISO", version=VERSION, build=BUILD, author="Shadow",
               coordinates="Local E,N in metres. X=E Y=H Z=-N", features=features)

    terrain = np.asarray(Image.open(SOURCE / "terrain_5m_conditioned.tif"))
    land = np.asarray(Image.open(SOURCE / "land_use_5m.tif"))
    mask = np.asarray(Image.open(SOURCE / "island_mask_1m.tif"))
    r, c = np.unravel_index(terrain.argmax(), terrain.shape)
    peak = [-2560+5*(float(c)+.5), 2560-5*(float(r)+.5), float(terrain[r, c])]
    require(peak[2] == 480 and terrain.shape == land.shape == (1024, 1024), "elevation survey")
    area1 = int(np.count_nonzero(mask))
    area5 = int(np.count_nonzero(land)*25)
    require(area1 == 10_000_042 and area5 == 9_999_875, "raster coverage")
    report = dict(build=BUILD, author="Shadow", map="PARADISO", version=VERSION, revision=source["revision"],
                  vector_m2=island.area, inherited_1m_mask_m2=area1, inherited_5m_cover_m2=area5,
                  counties_m2=[c.area for c in counties], cities=places, city_polygons=cities,
                  total_city_m2=city_total, city_coverage_pct=100*city_total/island.area,
                  district_count=len(district_areas), districts=district_areas,
                  county_overlap_m2=abs(overlap), county_difference_m2=gap, peak_ENH_m=peak,
                  lake_m2=lake.area, lake_perimeter_m=lake.length, lake_H_m=65,
                  max_printed_axis_difference_m=max(errors), max_district_axis_difference_m=max(district_errors),
                  waterways=waterways)
    (GAME / "geography.geojson").write_text(json.dumps(geo, ensure_ascii=False, separators=(",", ":"))+"\n", encoding="utf8")
    (QA / "geography.json").write_text(json.dumps(report, indent=2)+"\n", encoding="utf8")
    print("PARADISO", BUILD, "coast", island.area, "lake", lake.area, "summit", peak, "max rounding", max(errors))


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--extract", action="store_true", help="re-extract the inherited spatial reference from Git")
    if cli.parse_args().extract:
        extract()
    build()
