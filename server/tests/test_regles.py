"""Table de vérité (D5), personnalités (D7), score (D9) et point de départ (D2)."""
import json
import math
from itertools import combinations
from statistics import mean

import pytest

from app.main import CREATURES, EVIDENCES, haversine_m, point_in_polygon, score_notebook, start_point


def test_truth_table():
    table = {c: set(v["evidences"]) for c, v in CREATURES.items()}
    assert table == {"pale": {"camera", "steps", "emf5", "light"}, "red": {"emf5", "light", "voice", "cold"},
                     "black": {"camera", "steps", "voice", "cold"}}
    for e in EVIDENCES:
        assert sum(e in t for t in table.values()) == 2, e
    for c, t in table.items():
        def concludes(evs):
            return [k for k, v in table.items() if set(evs) <= v] == [c]
        assert sum(concludes(p) for p in combinations(t, 2)) == 4
        assert all(concludes(p) for p in combinations(t, 3))


def test_personalities():
    assert {c: v["behavior"]["speed"] for c, v in CREATURES.items()} == {"pale": 0.7, "red": 1.1, "black": 0.5}
    assert not any(v["behavior"]["jump"] for v in CREATURES.values())


def score(creature, guess, checked=(), shown=(), film=0.0):
    return score_notebook(creature, guess, list(checked), list(shown), film)["score"]


def average(play):
    """Moyenne sur les trois créatures ; play(créature) rend la moyenne sur les réponses jouées."""
    return round(mean(play(c) for c in CREATURES))


def single_tool(ev, film=0.0):
    """Un seul outil : on déduit de la présence ou de l'absence du signe, puis on tire au sort."""
    def play(c):
        seen = {ev} & set(CREATURES[c]["evidences"])
        left = [k for k, v in CREATURES.items() if (ev in v["evidences"]) == bool(seen)]
        return mean(score(c, g, seen, seen, film) for g in left)
    return play


def test_d9_averages():
    assert average(lambda c: mean(score(c, g) for g in CREATURES)) == 13
    assert average(lambda c: mean(score(c, g, EVIDENCES) for g in CREATURES)) == 13
    assert average(single_tool("steps")) == 37
    assert average(single_tool("emf5")) == 37
    assert average(single_tool("camera", film=60)) == 57


@pytest.mark.parametrize("args, expected", [
    (("pale", "red", ["camera", "emf5"], ["camera", "emf5"], 5), 40),  # mauvaise créature
    (("pale", "pale", ["camera", "steps", "cold"], ["camera", "steps"], 5), 70),  # paire qui ne conclut pas
    (("pale", "pale", ["camera", "emf5", "cold"], ["camera", "emf5"], 5), 130),  # paire qui conclut
    (("pale", "pale", ["camera", "emf5"], ["camera", "emf5"], 4), 138),
    (("red", "red", ["emf5", "voice", "cold"], ["emf5", "voice", "cold"], 7), 159),
    (("black", "black", CREATURES["black"]["evidences"], CREATURES["black"]["evidences"], 10), 180),
])
def test_d9_examples(args, expected):
    assert score(*args) == expected


def test_score_details():
    # Coché sans avoir été montré : pas étayé, mais pas faux. Montré sans être coché : rien.
    assert score_notebook("pale", "pale", ["camera", "emf5"], ["camera"], 0) == {
        "score": 55, "proof": 15, "ident": 40, "film": 0}
    assert score("pale", "pale", [], ["camera", "emf5"]) == 40
    assert score("pale", "unknown", ["camera", "emf5"], ["camera", "emf5"]) == 30
    # Un faux indice annoncé comme montré par le téléphone ne compte pas ; les preuves ne descendent pas sous 0.
    assert score("pale", "red", ["cold", "voice"], ["cold", "voice"]) == 0
    assert score("pale", "red", ["camera", "camera", "camera"], ["camera"]) == 15
    assert [score("pale", "red", film=f) for f in (-5, 0.2, 0.25, 9.9, 1e9)] == [0, 0, 1, 20, 20]


# ---------------------------------------------------------------- départ

LAT, LON = 50.6, 4.6
NORTH = 180 / (math.pi * 6371000)
EAST = NORTH / math.cos(math.radians(LAT))


def at(x, y):
    return LAT + y * NORTH, LON + x * EAST


def distances(radius=60.0, player=(0, 0), polygon=None, n=150):
    zone = {"lat": LAT, "lon": LON, "radius_m": radius, "polygon": json.dumps(polygon) if polygon else None}
    me, out = at(*player), []
    for _ in range(n):
        lat, lon = start_point(zone, me, 20.0, 40.0)
        if polygon:
            assert point_in_polygon(lat, lon, polygon)
        else:
            assert haversine_m(lat, lon, LAT, LON) <= radius
        out.append(haversine_m(*me, lat, lon))
    return out


@pytest.mark.parametrize("radius, player", [(40, (0, 0)), (40, (35, 0)), (300, (0, 0)), (300, (0, 290)), (1000, (500, 500))])
def test_start_distance(radius, player):
    d = distances(radius, player)
    assert 19.99 <= min(d) and max(d) <= 40.01
    assert max(d) - min(d) > 5  # pas toujours au même endroit


def test_start_small_zone_as_far_as_possible():
    assert min(distances(10, n=20)) >= 8.4
    assert min(distances(10, (8, 0), n=20)) >= 16


def test_start_player_outside_zone():
    # 50 m dehors : au plus près, soit le bord de la zone.
    assert max(distances(300, (350, 0), n=20)) <= 75


def test_start_polygon():
    corridor = [at(-150, -2), at(150, -2), at(150, 2), at(-150, 2)]  # 300 m sur 4 m
    d = distances(polygon=corridor, radius=150, n=40)
    assert 19.99 <= min(d) and max(d) <= 40.01
    tiny = [at(-6, -6), at(6, -6), at(6, 6), at(-6, 6)]
    assert min(distances(polygon=tiny, radius=9, n=20)) >= 6
