"""Parcours complet par l'API : carnet, classement, anciennes versions, valeurs douteuses."""
import json

import pytest

from conftest import ADMIN, HOUR

FULL = dict(evidences=["camera", "steps", "emf5", "light"], shown=["camera", "steps", "emf5", "light"], film_s=12.5,
            contacts=2)


def test_notebook_response(world):
    me, z = world.player(), world.zone()
    assert world.play(me, z, **FULL) == {
        "score": 180, "proof": 60, "ident": 100, "film": 20, "creature": "pale", "correct": True,
        "truth": ["camera", "steps", "emf5", "light"], "ranked": True, "note": None}
    row = world.sql("SELECT * FROM hunts")[0]
    assert (row["score"], row["scoring"], row["ranked"], row["test"], row["film_s"], row["contacts"]) == (180, 2, 1, 0, 12.5, 2)
    assert json.loads(row["shown"]) == ["camera", "emf5", "light", "steps"]
    assert world.board() == [{"pseudo": "Léo", "total": 180, "hunts": 1, "identified": 1}]
    assert world.client.get("/api/me", headers=me).json() == {"id": 1, "pseudo": "Léo", "total": 180, "hunts": 1}


def test_unknown(world):
    r = world.play(world.player(), world.zone(), "unknown", **FULL)
    assert (r["score"], r["ident"], r["correct"], r["ranked"]) == (80, 0, False, True)
    assert world.board()[0]["identified"] == 0


def test_old_client_payload(world):
    me, z = world.player(), world.zone()
    r = world.play(me, z, evidences=["camera", "emf5", "steps"], survived=True)
    assert r["score"] == 40 and r["ranked"] and r["truth"]
    r = world.play(me, world.zone("red"), "black", evidences=["camera"], survived=False)
    assert r["score"] == 0 and not r["correct"]


def test_hunt_response(world):
    h = world.hunt(world.player(), world.zone("red"))
    assert {"present", "hunt_id", "zone", "creature", "color", "evidences", "behavior", "lair", "tuning"} == set(h)
    assert h["tuning"]["start_min"] == 20 and h["behavior"]["speed"] == 1.1


def test_test_hunts_never_ranked(world):
    me, z = world.player(), world.zone()
    r = world.play(me, z, test=True, **FULL)
    assert r["score"] == 180 and not r["ranked"] and "test" in r["note"]
    h = world.hunt(me, 0, test=True)
    assert h["lair"] is None
    assert not world.submit(me, h["hunt_id"], h["creature"]).json()["ranked"]
    # La zone cachée du téléphone reste un test même si l'appli oublie de le dire.
    local = world.sql("SELECT id FROM zones WHERE osm_id = 'local-test'")[0]["id"]
    h = world.hunt(me, local, lat=None, lon=None)
    assert not world.submit(me, h["hunt_id"], h["creature"]).json()["ranked"]
    assert world.board() == []
    # Un test ne prend pas la place de l'enquête classée de l'heure.
    assert world.play(me, z, **FULL)["ranked"]


def test_one_ranked_hunt_per_player_zone_hour(world):
    me, other, z = world.player(), world.player("Ana"), world.zone()
    early = world.hunt(me, z)["hunt_id"]
    assert world.play(me, z)["ranked"]
    again = world.play(me, z, **FULL)
    assert not again["ranked"] and "déjà" in again["note"] and again["score"] == 180
    world.time += HOUR  # commencée à la même heure, rendue plus tard : la réponse est connue
    assert not world.submit(me, early).json()["ranked"]
    world.time -= HOUR
    assert world.play(other, z)["ranked"]
    assert world.play(me, world.zone())["ranked"]
    world.time += 50 * 60 - 1
    assert not world.play(me, z)["ranked"]  # dernière seconde de l'heure
    world.time += 1
    assert world.play(me, z)["ranked"]
    assert {r["pseudo"]: (r["hunts"], r["total"]) for r in world.board()} == {"Léo": (3, 120), "Ana": (1, 40)}


def test_leaderboard_ten_best_and_ties(world):
    z = world.zone()
    scores = {"Léo": [10] * 11 + [50], "Zoé": [140], "éric": [100, 40], "Fanny": [100, 40], "Bob": [140, 0, 0]}
    for pseudo, values in scores.items():
        world.player(pseudo)
        pid = world.sql("SELECT id FROM players WHERE pseudo = ?", pseudo)[0]["id"]
        for i, v in enumerate(values):
            world.sql("INSERT INTO hunts (player_id, zone_id, creature, started_at, finished_at, guess, score, ranked, test)"
                      " VALUES (?, ?, 'pale', ?, 1, 'pale', ?, 1, 0)", pid, z, i * HOUR, v)
    assert [(r["pseudo"], r["total"], r["hunts"]) for r in world.board()] == [
        ("Zoé", 140, 1), ("éric", 140, 2), ("Fanny", 140, 2), ("Bob", 140, 3), ("Léo", 140, 12)]
    assert len(world.client.get("/api/leaderboard?limit=2").json()["players"]) == 2


def test_notebook_refusals(world):
    me, z = world.player(), world.zone()
    h = world.hunt(me, z)["hunt_id"]
    assert world.submit(world.player("Ana"), h).status_code == 404
    r = world.submit(me, h, "vampire")
    assert (r.status_code, r.json()["detail"]) == (400, "Créature inconnue")
    assert world.submit(me, h).status_code == 200
    r = world.submit(me, h)
    assert (r.status_code, r.json()["detail"]) == (409, "Carnet déjà rendu")


def test_untrusted_numbers_are_bounded(world):
    me = world.player()
    r = world.play(me, world.zone(), film_s=1e300, contacts=10**30)
    assert r["film"] == 20
    assert world.play(me, world.zone(), film_s=-50, contacts=-3)["film"] == 0
    rows = world.sql("SELECT film_s, contacts FROM hunts")
    assert [tuple(r) for r in rows] == [(301, 99), (0, 0)]
    # On ne peut pas avoir filmé 10 s dans une enquête de 2 s.
    h = world.hunt(me, world.zone())["hunt_id"]
    world.time += 2
    assert world.submit(me, h, film_s=10).json()["film"] == 6


@pytest.mark.parametrize("raw, message", [
    ('{"guess": "pale", "film_s": NaN}', "Temps filmé : nombre attendu"),
    ('{"guess": "pale", "film_s": 1e999}', "Temps filmé : nombre attendu"),
    ('{"guess": "pale", "film_s": "beaucoup"}', "Temps filmé : nombre attendu"),
    ('{"guess": "pale", "contacts": []}', "Contacts : nombre attendu"),
    ('{"guess": "pale", "shown": ["camera"%s]}' % (', "camera"' * 30), "Indices montrés : liste trop longue (20 au plus)"),
    ('{"guess": "pale", "evidences": ["%s"]}' % ("x" * 50), "Indices cochés : au plus 40 caractères"),
    ('{}', "Créature : manquant"),
    ('{oups', "Requête illisible"),
])
def test_bad_payloads_get_readable_errors(world, raw, message):
    me = world.player()
    h = world.hunt(me, world.zone())["hunt_id"]
    r = world.client.post(f"/api/hunts/{h}/notebook", content=raw, headers=me | {"Content-Type": "application/json"})
    assert (r.status_code, r.json()["detail"]) == (422, message)
    assert world.submit(me, h).status_code == 200  # rien n'est perdu


def test_huge_ids_and_bad_pseudos(world):
    me = world.player()
    assert world.client.post("/api/hunts", json={"zone_id": 10**30}, headers=me).status_code == 422
    assert world.submit(me, 10**30).status_code == 422
    for pseudo in ("<b>x</b>", "   ", "x"):
        r = world.client.post("/api/players", json={"pseudo": pseudo})
        assert r.status_code in (400, 422) and r.json()["detail"].startswith("Pseudo : ")


def test_start_point_uses_position_and_tuning(world):
    from app.main import haversine_m
    me, z = world.player(), world.zone(radius_m=300)
    for lo, hi in ((20, 40), (50, 60)):
        world.client.put("/api/admin/tuning", headers=ADMIN,
                         json={"values": {"start_min": lo, "start_max": hi, "leash": 70}})
        for _ in range(10):
            lair = world.hunt(me, z)["lair"]
            assert lo - 0.1 <= haversine_m(50.6, 4.6, lair["lat"], lair["lon"]) <= hi + 0.1


def test_empty_zone_still_answers(world):
    r = world.hunt(world.player(), world.zone(spawn_chance=0))
    assert r["present"] is False and "tuning" in r
