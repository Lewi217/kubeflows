#!/usr/bin/env python3
"""Fetch road shapes from OSRM once and save them as GeoJSON in this repo.

Run by hand only when the route list changes; the app never calls OSRM.
Town coordinates come from OpenStreetMap (Nominatim) and mark town centres,
not real stages.
"""
import json
import time
import urllib.request
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/routes"
TOWNS = {  # lon, lat
    "Nairobi": (36.82771, -1.28183),  # Accra Road
    "Thika": (37.07752, -1.03665),
    "Karatina": (37.12522, -0.48225),
    "Nyeri": (36.95170, -0.41930),
    "Nyahururu": (36.36660, 0.03330),
    "Nakuru": (36.07120, -0.28027),
}
ROUTES = [  # towns, saccos (busiest first), electric
    (["Nairobi", "Thika", "Karatina", "Nyeri"], ["2nk"], False),
    (["Nyeri", "Nakuru"], ["4nte", "2nk"], False),
    (["Nyeri", "Nyahururu"], ["4nte"], True),
    (["Nyahururu", "Nakuru"], ["4nte"], True),
    (["Nairobi", "Nyahururu"], ["4nte"], False),
]


def fetch(towns):
    coords = ";".join(f"{lon},{lat}" for lon, lat in (TOWNS[t] for t in towns))
    url = (f"https://router.project-osrm.org/route/v1/driving/{coords}"
           "?overview=full&geometries=geojson")
    request = urllib.request.Request(url, headers={"User-Agent": "route-shape-fetch/1.0"})
    with urllib.request.urlopen(request, timeout=30) as response:
        body = json.load(response)
    if body["code"] != "Ok":
        raise SystemExit(f"OSRM error for {towns}: {body}")
    return body["routes"][0]


OUT.mkdir(parents=True, exist_ok=True)
for towns, saccos, electric in ROUTES:
    route = fetch(towns)
    distance, stops = 0, []
    for i, town in enumerate(towns):
        if i:
            distance += route["legs"][i - 1]["distance"]
        lon, lat = TOWNS[town]
        stops.append({"town": town, "latitude": lat, "longitude": lon,
                      "distanceMeters": round(distance)})
    route_id = f"{towns[0]}-{towns[-1]}".lower()
    feature = {
        "type": "Feature",
        "properties": {
            "id": route_id,
            "name": f"{towns[0]} ⇄ {towns[-1]}",
            "operators": saccos,
            "electric": electric,
            "distanceMeters": round(route["distance"]),
            "durationSeconds": round(route["duration"]),
            "stops": stops,
            "attribution": "Road shape © OpenStreetMap contributors (ODbL), via OSRM",
        },
        "geometry": route["geometry"],
    }
    path = OUT / f"{route_id}.geojson"
    path.write_text(json.dumps(feature, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"{route_id}: {distance / 1000:.0f} km, {len(route['geometry']['coordinates'])} points")
    time.sleep(1)
