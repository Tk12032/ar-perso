import sqlite3

import pytest
from fastapi.testclient import TestClient

from app import main

ADMIN = {"Authorization": "Bearer secret-admin"}
HOUR = 3600
T0 = 500_000 * HOUR + 600  # 10 min après le début d'une heure


class World:
    """Serveur de test, avec une horloge réglable et un accès direct à la base."""

    def __init__(self, client, path):
        self.client, self.path, self.time = client, path, T0

    def sql(self, query, *args):
        con = sqlite3.connect(self.path)
        con.row_factory = sqlite3.Row
        try:
            rows = con.execute(query, args).fetchall()
            con.commit()
            return rows
        finally:
            con.close()

    def player(self, pseudo="Léo"):
        r = self.client.post("/api/players", json={"pseudo": pseudo})
        assert r.status_code == 200, r.text
        return {"Authorization": "Bearer " + r.json()["token"]}

    def zone(self, creature="pale", **kw):
        body = {"name": "Bois", "kind": "forest", "lat": 50.6, "lon": 4.6, "radius_m": 60, "creature": creature} | kw
        r = self.client.post("/api/admin/zones", json=body, headers=ADMIN)
        assert r.status_code == 200, r.text
        return r.json()["id"]

    def hunt(self, who, zone_id, **kw):
        r = self.client.post("/api/hunts", json={"zone_id": zone_id, "lat": 50.6, "lon": 4.6} | kw, headers=who)
        assert r.status_code == 200, r.text
        return r.json()

    def submit(self, who, hunt_id, guess="pale", **kw):
        return self.client.post(f"/api/hunts/{hunt_id}/notebook", json={"guess": guess} | kw, headers=who)

    def play(self, who, zone_id, guess="pale", test=False, **kw):
        """Une enquête de 5 minutes, carnet compris."""
        h = self.hunt(who, zone_id, test=test)
        self.time += 300
        r = self.submit(who, h["hunt_id"], guess, **kw)
        self.time -= 300
        assert r.status_code == 200, r.text
        return r.json()

    def board(self):
        return self.client.get("/api/leaderboard").json()["players"]


@pytest.fixture
def db_path(tmp_path, monkeypatch):
    path = str(tmp_path / "ff.db")
    monkeypatch.setattr(main, "DB_PATH", path)
    monkeypatch.setattr(main, "ADMIN_TOKEN", "secret-admin")
    return path


@pytest.fixture
def world(db_path, monkeypatch):
    with TestClient(main.app) as client:
        w = World(client, db_path)
        monkeypatch.setattr(main, "now", lambda: w.time)
        yield w
