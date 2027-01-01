"""Mise à jour en place de bases créées par les versions précédentes du serveur."""
import sqlite3

import pytest
from fastapi.testclient import TestClient

from app import main
from conftest import T0, World

FIRST_VERSION = """
CREATE TABLE zones (id INTEGER PRIMARY KEY, name TEXT NOT NULL, kind TEXT NOT NULL, lat REAL NOT NULL, lon REAL NOT NULL,
    radius_m REAL NOT NULL DEFAULT 60, active INTEGER NOT NULL DEFAULT 1, osm_id TEXT UNIQUE, created_at INTEGER NOT NULL);
CREATE INDEX zones_lat ON zones(lat);
CREATE TABLE players (id INTEGER PRIMARY KEY, pseudo TEXT NOT NULL UNIQUE COLLATE NOCASE, token TEXT NOT NULL UNIQUE,
    created_at INTEGER NOT NULL);
CREATE TABLE hunts (id INTEGER PRIMARY KEY, player_id INTEGER NOT NULL REFERENCES players(id),
    zone_id INTEGER NOT NULL REFERENCES zones(id), creature TEXT NOT NULL, started_at INTEGER NOT NULL, finished_at INTEGER,
    guess TEXT, evidences TEXT, survived INTEGER, score INTEGER);
CREATE TABLE commands (id INTEGER PRIMARY KEY, player_id INTEGER NOT NULL REFERENCES players(id), kind TEXT NOT NULL,
    payload TEXT NOT NULL DEFAULT '{}', created_at INTEGER NOT NULL, delivered_at INTEGER);
"""
LATER_COLUMNS = ["creature TEXT", "spawn_chance REAL NOT NULL DEFAULT 1.0", "polygon TEXT", "legend TEXT"]
N_ZONES = 4500


def dump(con):
    con.row_factory = sqlite3.Row
    return {t: [dict(r) for r in con.execute(f"SELECT * FROM {t} ORDER BY id")] for t in ("zones", "players", "hunts", "commands")}


def old_database(path, columns):
    con = sqlite3.connect(path)
    con.executescript(FIRST_VERSION)
    for c in columns:
        con.execute(f"ALTER TABLE zones ADD COLUMN {c}")
    con.executemany("INSERT INTO zones (id, name, kind, lat, lon, osm_id, created_at) VALUES (?, ?, 'cemetery', 50.6, 4.6, ?, 1)",
                    [(i, f"Cimetière {i}", f"way/{i}") for i in range(1, N_ZONES + 1)])
    con.execute("INSERT INTO zones (id, name, kind, lat, lon, active, osm_id, created_at) "
                "VALUES (9000, 'Zone de test (téléphone)', 'test', 0, 0, 0, 'local-test', 1)")
    con.executemany("INSERT INTO players VALUES (?, ?, ?, 1)", [(1, "Léo", "jeton-leo"), (2, "Ana", "jeton-ana")])
    con.executemany("INSERT INTO hunts VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", [
        (1, 1, 5, "pale", T0 - 9000, T0 - 8000, "pale", '["camera"]', 1, 205),
        (2, 1, 5, "pale", T0 - 9000, T0 - 7000, "pale", "[]", 1, 190),  # même heure : permis autrefois
        (3, 2, 9000, "red", T0 - 500, None, None, None, None, None),
        (4, 2, 6, "red", T0 - 400, None, None, None, None, None),
        (5, 2, 7, "red", T0 - 300, T0 - 200, "red", "[]", 1, 150),
    ])
    con.execute("INSERT INTO commands VALUES (1, 1, 'zone_near', '{}', 1, NULL)")
    con.commit()
    before = dump(con)
    con.close()
    return before


@pytest.mark.parametrize("n_columns", [0, 2, 4])
def test_migration_keeps_everything(db_path, monkeypatch, n_columns):
    before = old_database(db_path, LATER_COLUMNS[:n_columns])
    main.init_db()
    with main.db() as con:
        after = dump(con)
    for table, rows in before.items():
        assert len(after[table]) == len(rows)
        for old, new in zip(rows, after[table]):
            assert {k: new[k] for k in old} == old
    assert [h["test"] for h in after["hunts"]] == [None, None, 1, None, None]
    assert all(h["ranked"] == 0 and h["scoring"] == 1 for h in after["hunts"])
    # Rejouable sans effet, y compris une fois le serveur utilisé.
    main.init_db()
    with main.db() as con:
        assert dump(con) == after

    with TestClient(main.app) as client:
        w = World(client, db_path)
        monkeypatch.setattr(main, "now", lambda: w.time)
        leo, ana = ({"Authorization": f"Bearer jeton-{n}"} for n in ("leo", "ana"))
        assert client.get("/api/health").json()["zones"] == N_ZONES
        assert w.board() == []  # l'ancien barème n'entre pas au nouveau classement
        assert client.get("/api/me", headers=leo).json()["total"] == 0
        # Enquête commencée avant la mise à jour : réponse valable, mais on ignore si c'était un test.
        r = w.submit(ana, 4, "red").json()
        assert r["score"] == 40 and not r["ranked"] and "mise à jour" in r["note"]
        # Réponse déjà vue cette heure-ci sous l'ancien barème.
        assert not w.play(ana, 7)["ranked"]
        assert w.play(leo, 5)["ranked"]
        assert [(p["pseudo"], p["hunts"]) for p in w.board()] == [("Léo", 1)]
        assert len(client.get("/api/commands", headers=leo).json()["commands"]) == 1
        before_restart = [tuple(r) for r in w.sql("SELECT * FROM hunts")]
        main.init_db()
        assert [tuple(r) for r in w.sql("SELECT * FROM hunts")] == before_restart


def test_interrupted_migration_is_rolled_back_then_redone(db_path, monkeypatch):
    before = old_database(db_path, [])
    monkeypatch.setattr(main, "now", lambda: 1 / 0)  # panne au milieu de la transaction
    with pytest.raises(ZeroDivisionError):
        main.init_db()
    con = sqlite3.connect(db_path)
    assert dump(con) == before
    con.close()
    monkeypatch.undo()
    monkeypatch.setattr(main, "DB_PATH", db_path)
    main.init_db()
    with main.db() as con:
        assert len(dump(con)["hunts"]) == 5
