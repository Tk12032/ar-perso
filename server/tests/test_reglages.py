import re
from pathlib import Path

import pytest

from app import tuning
from conftest import ADMIN

URL = "/api/admin/tuning"


def put(world, **values):
    return world.client.put(URL, json={"values": values}, headers=ADMIN)


def current(world):
    return world.hunt(world.player(f"J{world.sql('SELECT COUNT(*) FROM players')[0][0]}"), 0, test=True)["tuning"]


def test_same_keys_and_defaults_as_the_app():
    kt = (Path(__file__).parents[2] / "app/src/main/java/com/leo/arperso/MissionTypes.kt")
    source = kt.read_text()
    props = dict(re.findall(r"val (\w+): (?:Double|Int|Boolean) = ([\w.]+)", source.split("class Tuning(")[1].split("companion")[0]))
    keys = re.findall(r'(?:v|optInt|optBoolean)\("(\w+)", d\.(\w+)\)', source)
    parse = {"true": True, "false": False}
    assert {k: parse.get(props[p]) if props[p] in parse else float(props[p]) for k, p in keys} == tuning.DEFAULTS
    assert len(keys) == len(props) == len(tuning.DEFAULTS)


def test_defaults_respect_their_own_rules():
    for s in tuning.SETTINGS.values():
        assert tuning.parse(s.key, s.default) == s.default and s.label
    for low, high, equal in tuning.ORDER:
        assert tuning.DEFAULTS[low] < tuning.DEFAULTS[high] or (equal and tuning.DEFAULTS[low] == tuning.DEFAULTS[high])


def test_round_trip_and_reset(world):
    assert current(world) == tuning.DEFAULTS
    r = put(world, calm=33.5, contact_max=2, neutral_tint=False, telegraph=3)
    assert r.status_code == 200
    shown = {s["key"]: s["value"] for g in r.json()["groups"] for s in g["settings"]}
    assert shown == current(world) == tuning.DEFAULTS | {"calm": 33.5, "contact_max": 2, "neutral_tint": False}
    assert shown["neutral_tint"] is False and isinstance(shown["contact_max"], int)
    # Seuls les écarts sont en base.
    assert {r["key"] for r in world.sql("SELECT key FROM tuning")} == {"calm", "contact_max", "neutral_tint"}
    put(world, calm=None)
    assert current(world)["calm"] == 25 and current(world)["contact_max"] == 2
    assert world.client.delete(URL, headers=ADMIN).status_code == 200
    assert current(world) == tuning.DEFAULTS


@pytest.mark.parametrize("values, message", [
    ({"run_speed": 50}, "Vitesse jugée trop rapide (« Ralentis ») : entre 1,5 et 3 m/s"),
    ({"calm": -1}, "entre 0 et 180 s"),
    ({"calm": 10**400}, "entre 0 et 180 s"),
    ({"calm": "30"}, "nombre attendu"),
    ({"calm": True}, "nombre attendu"),
    ({"contact_max": 2.5}, "nombre entier attendu"),
    ({"neutral_tint": 1}, "oui ou non attendu"),
    ({"gravity": 9.8}, "Réglage inconnu : gravity"),
    ({"gravity": None}, "Réglage inconnu : gravity"),
    ({"start_min": 40}, "doit être inférieur à « Distance de départ maximale » (40)"),
    ({"tape": 300}, "« Annonce de fin de bande à » (480)"),
    ({"manifest_max": 40}, "doit être au plus égal à"),
])
def test_validation(world, values, message):
    r = world.client.put(URL, json={"values": {"battery": 60} | values}, headers=ADMIN)
    assert r.status_code == 400 and message in r.json()["detail"], r.text
    assert world.sql("SELECT * FROM tuning") == []  # tout ou rien


def test_nan_and_admin_only(world):
    r = world.client.put(URL, content='{"values": {"calm": NaN}}', headers=ADMIN)
    assert r.status_code in (400, 422) and isinstance(r.json()["detail"], str)
    me = world.player()
    for call in (world.client.get, world.client.delete):
        assert call(URL, headers=me).status_code == 401
    assert world.client.put(URL, json={"values": {"calm": 30}}, headers=me).status_code == 401


def test_bad_stored_values_are_ignored(world):
    world.sql("INSERT INTO tuning VALUES ('calm', 99999), ('disparu', 1), ('jam', 7)")
    assert current(world) == tuning.DEFAULTS | {"jam": 7}
