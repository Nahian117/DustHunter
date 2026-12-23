# MODEL - everything that is saved in the SQLite database
import sqlite3
import time
import os

DB_FILE = os.getenv("DUST_HUNTER_DB", "dust_hunter.db")


def run(sql, values=()):
    # run one query, save it, and return the rows
    db = sqlite3.connect(DB_FILE)
    db.row_factory = sqlite3.Row
    rows = db.execute(sql, values).fetchall()
    db.commit()
    db.close()
    return rows


def create_tables():
    run("CREATE TABLE IF NOT EXISTS readings (id INTEGER PRIMARY KEY AUTOINCREMENT, dust INTEGER, type TEXT, time INTEGER)")
    run("CREATE TABLE IF NOT EXISTS commands (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, time INTEGER)")
    run("CREATE TABLE IF NOT EXISTS settings (id INTEGER PRIMARY KEY, auto_mode INTEGER, threshold INTEGER)")
    run("INSERT OR IGNORE INTO settings VALUES (1, 0, 50)")


# ---------- readings ----------

def add_reading(dust, type):
    run("INSERT INTO readings (dust, type, time) VALUES (?, ?, ?)", (dust, type, int(time.time())))


def get_last_reading():
    rows = run("SELECT dust, time FROM readings ORDER BY id DESC LIMIT 1")
    if len(rows) == 0:
        return None
    return dict(rows[0])


def get_graph_readings():
    # readings of the last 2 hours
    start = int(time.time()) - 2 * 60 * 60
    rows = run("SELECT dust, time FROM readings WHERE time >= ? ORDER BY id", (start,))
    return [dict(row) for row in rows]


# ---------- commands ----------

def add_command(name):
    run("INSERT INTO commands (name, time) VALUES (?, ?)", (name, int(time.time())))


def get_last_command():
    rows = run("SELECT id, name FROM commands ORDER BY id DESC LIMIT 1")
    if len(rows) == 0:
        return {"id": 0, "name": "NONE"}
    return dict(rows[0])


# ---------- settings ----------

def get_settings():
    return dict(run("SELECT auto_mode, threshold FROM settings WHERE id = 1")[0])


def save_auto_mode(on):
    run("UPDATE settings SET auto_mode = ? WHERE id = 1", (int(on),))


def save_threshold(value):
    run("UPDATE settings SET threshold = ? WHERE id = 1", (value,))
