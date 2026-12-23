"""Shadow · 0.0.2.1. Resolve §8.2 against the project's unrounded metric records.

Run with --extract once to recover the inherited geometry from the ALPHA revision.
Ordinary rebuilds work entirely from the reviewed Phase 1 sources on disk.
"""
from __future__ import annotations

import argparse
import csv
import io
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
BUILD = "0.0.2.1"
sys.path.insert(0, str(ROOT / "game/build/paradiso-tools"))

import numpy as np
from PIL import Image
from shapely import Polygon, LineString, Point, union_all


def require(condition, description):
    if not condition:
        raise ValueError(description)


def extract():
    def inherited(name):
        return subprocess.check_output(
            ["git", "show", f"{BASE}:Paradiso_Engineer_Reference/{name}"], cwd=ROOT)

    SOURCE.mkdir(parents=True, exist_ok=True)
    records = json.loads(inherited("world_geometry_2.3.geojson"))["features"]
    # Only inherited geographic coordinates. No historical name, route or site
    # register is allowed to drive labels, development or services in Map 3.0.
    rings = {}
    for feature in records:
        p, geom = feature["properties"], feature["geometry"]
        if p["kind"] in ("county", "district", "city", "island", "water", "river", "canal"):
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


def build():
    source = json.loads((SOURCE / "metric.json").read_text(encoding="utf8"))
    gdd = (ROOT / "GDD.md").read_text(encoding="utf8")
    section = gdd.split("### 8.2. National geography", 1)[1].split("### 8.3.", 1)[0]
    lines = section.splitlines()
    rows = [[s.strip() for s in line.strip("|").split("|")] for line in lines if line.startswith("| ")]
    precision = source["coordinates"]
    errors = []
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
            require(error <= .00050001, f"{key} differs from §8.2 by {error} m")
            errors.append(float(error))
        geom = (LineString if linear else Polygon)(coords)
        require(geom.is_valid and geom.is_simple, f"invalid {key}")
        features.append(dict(type="Feature", id=key, properties=dict(kind=kind, name=display, **props),
                             geometry=geom.__geo_interface__))
        return geom

    island = record("island", "PD", "PARADISO", pairs(next(l for l in lines if l.startswith("**Coastline**"))))
    require(abs(island.area - 10_000_000) < .00001, "coast area")
    counties, districts, places = [], [], {}
    for county, city, cid, area, population, bounds in (r for r in rows if len(r) == 6 and r[2] in ("PC", "RS", "SU", "VT")):
        contour = next(l for l in lines if l.startswith(f"**{county} County boundary."))
        poly = record("county", "COUNTY-" + cid, county, pairs(contour), city=cid)
        require(abs(poly.area - float(area)*1e6) < .51, county)
        counties.append(poly)
        (x0, y0), (x1, y1) = pairs(bounds)
        envelope = record("city", cid, city, [[x0,y0],[x0,y1],[x1,y1],[x1,y0],[x0,y0]])
        require(poly.covers(envelope), f"{city} outside county")
        places[cid] = city
        parts, residents = [], 0
        for did, label, people, meters, ring in (r for r in rows if r[0].startswith(cid+"-D")):
            district = record("district", did, label, pairs(ring))
            require(abs(district.area - float(meters)) < .001, did)
            parts.append(district)
            residents += int(people)
        require(len(parts) == 4 and residents == int(population), city)
        require(union_all(parts).equals(envelope) and abs(sum(p.area for p in parts)-envelope.area) < .001, city)
        districts.extend(parts)
    union = union_all(counties)
    overlap = sum(c.area for c in counties) - union.area
    gap = island.symmetric_difference(union).area
    require(len(counties) == 4 and abs(overlap) < .00001 and gap < .00001, "county partition")
    lake = record("lake", "Great Lake", "Great Lake", surface=65)
    require(abs(lake.area - 600_000) < .00001 and island.contains(lake), "Great Lake")
    waterways = {}
    for name, width, direction, verts in (r for r in rows if len(r) == 4 and r[1].isdigit()):
        canal = name == "Palm Canal"
        coords = pairs(verts)
        if canal:
            policy = json.loads((SOURCE / "canal.json").read_text(encoding="utf8"))
            line = LineString(precision[name])
            levels = [policy["west_m"] + (policy["east_m"]-policy["west_m"]) * line.project(Point(p), normalized=True)
                      for p in precision[name]]
            profile = [[h, h-policy["depth_m"]] for h in levels]
        else:
            profile = source["water_and_bed_m"][name]
        require(len(profile) == len(coords) and all(w > b for w, b in profile), name)
        require(all(b[0] < a[0] for a, b in zip(profile, profile[1:])), f"{name} grade")
        curve = record("canal" if canal else "river", name, name, coords, width=float(width),
                       profile=profile, provisional=canal)
        if not canal:
            start, end = Point(curve.coords[0]), Point(curve.coords[-1])
            if profile[0][0] == 65:
                require(lake.exterior.distance(start) < .00001, name + " outlet")
            target = lake if profile[-1][0] == 65 else island
            require(target.exterior.distance(end) < .00001, name + " mouth")
        waterways[name] = {"stations": len(coords), "length_m": round(curve.length, 4), "width_m": int(width),
                           "surface_m": [p[0] for p in profile], "provisional": canal}
    require(len(waterways) == 6 and len(features) == 32, "incomplete register")
    GAME.mkdir(parents=True, exist_ok=True)
    QA.mkdir(parents=True, exist_ok=True)
    geo = dict(type="FeatureCollection", map="PARADISO", version="3.0", build=BUILD, author="Shadow",
               coordinates="Local E,N in metres. X=E Y=H Z=-N", features=features)
    (GAME / "geography.geojson").write_text(json.dumps(geo, ensure_ascii=False, separators=(",", ":"))+"\n", encoding="utf8")

    terrain = np.asarray(Image.open(SOURCE / "terrain_5m_conditioned.tif"))
    land = np.asarray(Image.open(SOURCE / "land_use_5m.tif"))
    mask = np.asarray(Image.open(SOURCE / "island_mask_1m.tif"))
    r, c = np.unravel_index(terrain.argmax(), terrain.shape)
    peak = [-2560+5*(float(c)+.5), 2560-5*(float(r)+.5), float(terrain[r, c])]
    require(peak[2] == 480 and terrain.shape == land.shape == (1024, 1024), "elevation survey")
    area1 = int(np.count_nonzero(mask))
    area5 = int(np.count_nonzero(land)*25)
    require(area1 == 10_000_042 and area5 == 9_999_875, "raster coverage")
    report = dict(build=BUILD, author="Shadow", map="PARADISO", revision=source["revision"],
                  vector_m2=island.area, inherited_1m_mask_m2=area1, inherited_5m_cover_m2=area5,
                  counties_m2=[c.area for c in counties], cities=places, district_count=len(districts),
                  county_overlap_m2=abs(overlap), county_difference_m2=gap, peak_ENH_m=peak,
                  lake_m2=lake.area, lake_perimeter_m=lake.length, lake_H_m=65,
                  max_printed_axis_difference_m=max(errors), waterways=waterways)
    (QA / "geography.json").write_text(json.dumps(report, indent=2)+"\n", encoding="utf8")
    print("PARADISO", BUILD, "coast", island.area, "lake", lake.area, "summit", peak, "max rounding", max(errors))


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--extract", action="store_true", help="re-extract the inherited spatial reference from Git")
    if cli.parse_args().extract:
        extract()
    build()
