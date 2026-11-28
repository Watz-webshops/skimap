#!/usr/bin/env python3
"""Haalt pistes, liften en voorzieningen uit OpenStreetMap (Overpass) en schrijft een kaartpakket v1.

Gebruik (Python 3, geen extra pakketten):
    python backend/tools/overpass_to_package.py ehrwald "Ehrwald" 10.88,47.38,10.96,47.44 wear/src/main/assets/ehrwald.json

bbox is minLon,minLat,maxLon,maxLat. Bij een time-out of 429 probeert het script opnieuw.
"""
import json, sys, time, urllib.parse, urllib.request
from datetime import datetime, timezone

SERVERS = ["https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter"]
LIFT = "gondola|chair_lift|cable_car|drag_lift|t-bar|j-bar|platter|magic_carpet|mixed_lift|rope_tow"
AMENITY = "restaurant|cafe|toilets|bar|pub|fast_food|first_aid|ski_rental|ski_school"


def fetch(query):
    data = urllib.parse.urlencode({"data": query}).encode()
    for attempt in range(6):
        server = SERVERS[attempt % len(SERVERS)]
        try:
            req = urllib.request.Request(server, data=data, headers={"User-Agent": "skimap-tool/0.1"})
            with urllib.request.urlopen(req, timeout=120) as r:
                return json.load(r)
        except Exception as e:  # time-out, 429, verbinding weg
            print(f"poging {attempt + 1} mislukt ({server}): {e}", file=sys.stderr)
            time.sleep(5 * (attempt + 1))
    sys.exit("Overpass bleef falen")


def simplify(pts, eps_m=3.0):
    """Douglas-Peucker op [lat, lon, ele]; behoudt de volgorde (afdalingsrichting)."""
    if len(pts) < 3:
        return pts
    import math
    k = math.cos(math.radians(pts[0][0])) * 111320.0
    xy = [(p[1] * k, p[0] * 110540.0) for p in pts]

    def dist(i, a, b):
        (x, y), (x1, y1), (x2, y2) = xy[i], xy[a], xy[b]
        dx, dy = x2 - x1, y2 - y1
        l2 = dx * dx + dy * dy
        t = 0 if l2 == 0 else max(0, min(1, ((x - x1) * dx + (y - y1) * dy) / l2))
        return math.hypot(x - (x1 + t * dx), y - (y1 + t * dy))

    keep = {0, len(pts) - 1}
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        best, idx = 0, None
        for i in range(a + 1, b):
            d = dist(i, a, b)
            if d > best:
                best, idx = d, i
        if idx is not None and best > eps_m:
            keep.add(idx)
            stack += [(a, idx), (idx, b)]
    return [pts[i] for i in sorted(keep)]


def main():
    if len(sys.argv) != 5:
        sys.exit(__doc__)
    area_id, name, bbox_s, out = sys.argv[1:]
    min_lon, min_lat, max_lon, max_lat = map(float, bbox_s.split(","))
    b = f"{min_lat},{min_lon},{max_lat},{max_lon}"
    q = f"""[out:json][timeout:90];
(way["piste:type"="downhill"]({b});
 way["aerialway"~"^({LIFT})$"]({b});
 nwr["amenity"~"^({AMENITY})$"]({b}););
out geom tags;"""
    els = fetch(q)["elements"]
    pistes, lifts, pois = [], [], []
    for e in els:
        t = e.get("tags", {})
        if e["type"] == "way" and "geometry" in e and t.get("piste:type") == "downhill":
            pts = [[g["lat"], g["lon"], 0.0] for g in e["geometry"]]
            pistes.append({"id": f"osm-way-{e['id']}", "name": t.get("name"), "ref": t.get("piste:ref"),
                           "difficulty": t.get("piste:difficulty"), "points": simplify(pts)})
        elif e["type"] == "way" and "geometry" in e and "aerialway" in t:
            pts = [[g["lat"], g["lon"], 0.0] for g in e["geometry"]]
            lifts.append({"id": f"osm-way-{e['id']}", "name": t.get("name"), "type": t["aerialway"], "points": simplify(pts)})
        elif "amenity" in t:
            if e["type"] == "node":
                lat, lon = e["lat"], e["lon"]
            elif "center" in e:
                lat, lon = e["center"]["lat"], e["center"]["lon"]
            elif e.get("geometry"):
                g = e["geometry"]
                lat, lon = sum(p["lat"] for p in g) / len(g), sum(p["lon"] for p in g) / len(g)
            else:
                continue
            pois.append({"id": f"osm-{e['type']}-{e['id']}", "name": t.get("name"), "category": t["amenity"], "lat": lat, "lon": lon})
    pkg = {"version": 1, "areaId": area_id, "name": name, "bbox": [min_lon, min_lat, max_lon, max_lat],
           "generated": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
           "attribution": "© OpenStreetMap contributors (ODbL)", "pistes": pistes, "lifts": lifts, "pois": pois}
    with open(out, "w", encoding="utf-8") as f:
        json.dump(pkg, f, ensure_ascii=False, separators=(",", ":"))
    print(f"{len(pistes)} pistes, {len(lifts)} liften, {len(pois)} voorzieningen -> {out}")


if __name__ == "__main__":
    main()
