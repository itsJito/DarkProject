"""Audit the Map 3.3 public alignments for the in-world terrain survey.

Only the Lake circuit is specified by reference in §8.3. The source file
holds that one curve so ordinary builds do not depend on a Git checkout.
"""
from __future__ import annotations

import argparse
import csv
import io
import json
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
PD = ROOT / "PARADISO"
LAKE = PD / "source/lake_circuit.json"
OUTPUT = ROOT / "game/src/main/resources/maps/PARADISO/routes.json"
QA = PD / "QA/Phase_01/route-survey.json"
SOURCE = "7af3b9e1e5a1a9be3a89971a5987872ff8969600"
sys.path.insert(0, str(ROOT/"game/build/paradiso-tools"))


def require(valid, message):
    if not valid:
        raise ValueError(message)


def extract():
    name = "Paradiso_Engineer_Reference/street_and_path_register.csv"
    text = subprocess.check_output(["git", "show", f"{SOURCE}:{name}"], cwd=ROOT).decode("utf-8-sig")
    row, = [r for r in csv.DictReader(io.StringIO(text)) if r["id"] == "Lake circuit"]
    data = dict(source=name, revision=SOURCE, id=row["id"], points=json.loads(row["coordinates"]))
    LAKE.write_text(json.dumps(data, separators=(",", ":"))+"\n", encoding="utf-8")


def tables():
    gdd = (ROOT/"GDD.md").read_text(encoding="utf-8")
    section = gdd.split("### 8.3. ", 1)[1].split("### 8.4.", 1)[0]
    return [[s.strip() for s in line.strip("|").split("|")] for line in section.splitlines()
            if line.startswith("| ")]


def read_routes():
    routes = []
    for row in tables():
        if len(row) != 7 or not row[4].replace(".", "").isdigit():
            continue
        key, name, region, kind, width, length, path = row
        if key == "Lake circuit" and "street_and_path_register.csv" in path:
            points = json.loads(LAKE.read_text(encoding="utf-8"))["points"]
        else:
            points = [[float(e), float(n)] for e,n in re.findall(r"\(([-\d.]+),\s*([-\d.]+)\)", path)]
        require(len(points) >= 2 and all(a != b for a,b in zip(points, points[1:])), f"Bad control on {key}")
        require(kind in ("road","alley","trail") and float(width) > 0, key)
        routes.append(dict(id=key, name=name, region=region, kind=kind, width=float(width),
                           length=float(length.replace(",","")), points=points))
    require(len(routes) == len({r["id"] for r in routes}) == 149, "Map 3.3 public route count")
    return routes


def build():
    from shapely.geometry import LineString, Point
    routes = read_routes()
    lines = {r["id"]:LineString(r["points"]) for r in routes}
    for key in ("R1","Lake circuit"):
        require(lines[key].is_ring, f"{key} must close")
    for key in ("R2","R3"):
        require(all(lines["R1"].intersects(Point(lines[key].coords[i])) for i in (0,-1)),
                f"{key} must begin and end on Route 1")
    errors = {r["id"]:round(abs(lines[r["id"]].length-r["length"]),6) for r in routes}
    # Landmark trailheads are printed to a decimetre. Preserve the coordinates
    # and report the rounding instead of quietly moving a trail onto the road.
    for key,error in errors.items():
        require(error < (.05*2**.5+.005 if key.startswith("TR-LM-") else .03), f"Route length mismatch {key}")
    reached = {"R1"}
    while True:
        found = {key for key,line in lines.items() if key not in reached and
                 any(line.intersects(lines[seen]) for seen in reached)}
        if not found:
            break
        reached.update(found)
    exact=len(reached)
    joins=[]
    for key in sorted(set(lines)-reached):
        if not key.startswith("TR-LM-"):
            continue
        start=Point(lines[key].coords[0])
        gap,parent=min((start.distance(lines[k]),k) for k in reached)
        if gap<=.05*2**.5:
            joins.append(dict(route=key,parent=parent,gap_m=round(gap,6)))
            reached.add(key)
    require(len(reached)==len(routes), f"Disconnected public lines {set(lines)-reached}")

    bridges = []
    for row in tables():
        if not row[0].startswith("BR-"):
            continue
        bid, street, water, e,n, structure = row
        point = Point(float(e),float(n))
        candidates = [r["id"] for r in routes if r["name"]==street]
        if street=="Service Walk (MIL-W3)":
            gdd=(ROOT/"GDD.md").read_text(encoding="utf-8")
            walk=next(s for s in gdd.splitlines() if s.startswith("| MIL-W3 |"))
            key="MIL-W3"
            alignment=LineString([(float(e),float(n)) for e,n in re.findall(r"\(([-\d.]+),\s*([-\d.]+)\)",walk)])
        else:
            require(candidates,f"Unknown street on {bid}")
            key=min(candidates,key=lambda k:lines[k].distance(point))
            alignment=lines[key]
        bridges.append(dict(id=bid, route=key, water=water, east=point.x, north=point.y,
                            structure=structure, offset=round(alignment.distance(point),6)))
    require(len(bridges) == len({b["id"] for b in bridges}) == 20,"Bridge register count")
    require(any(b["id"]=="BR-20" and b["route"]=="R3" and b["water"]=="Esmerelda River"
                and b["offset"]<.001 for b in bridges), "Missing Orchard Highway crossing")
    coverage = {region:sum(1 for r in routes if r["region"] == region)
                for region in ("PC","VT","RS","SU","national")}
    summary = dict(version="3.3", routes=len(lines), by_region=coverage, connected_to_R1=exact,
                   within_print_precision=len(reached), trailhead_offsets=joins,
                   highway_length_m=round(lines["R1"].length,4),
                   total_centerline_m=round(sum(line.length for line in lines.values()),3),
                   largest_length_residual_m=max(errors.values()), crossings=bridges,
                   scope="Printed lines, including 16 landmark spurs. MIL-W3 is an internal walk. No physical walkability claim.")
    data = dict(version="3.3", coordinates="E,N metres", routes=routes, crossings=bridges)
    OUTPUT.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":"))+"\n",encoding="utf-8")
    QA.parent.mkdir(exist_ok=True,parents=True)
    QA.write_text(json.dumps(summary,indent=2)+"\n",encoding="utf-8")
    print(f"Map 3.3: {exact} linked exactly, {len(reached)} within print precision, {len(bridges)} reservations.")
    for b in bridges:
        if b["offset"]>.05:
            print(f'{b["id"]}: {b["route"]} offset {b["offset"]} m')


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--extract-loop",action="store_true",help="recover only the GDD-linked closed curve")
    if parser.parse_args().extract_loop:
        extract()
    build()
