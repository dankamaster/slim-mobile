"""Offline local staging for explicit SLIM-MOBILE exports. Standard library only."""
import argparse
import json
import re
import sqlite3
from pathlib import Path

CHANNELS = {"telegram", "max", "phone"}
MANUAL = {"interview_scheduled", "interview_completed", "second_stage", "offer", "hired", "rejected"}
CALL = {"call_in", "call_out", "call_missed"}
REQUIRED = {"id", "case_id", "channel", "stage", "at_ms", "evidence"}
CASE = re.compile(r"[A-Za-z0-9_-]{1,64}")
HEX = re.compile(r"[0-9a-f]{64}")
MAX_BYTES = 16 * 1024 * 1024

def strict_loads(raw):
    def pairs(items):
        result = {}
        for key, value in items:
            if key in result:
                raise ValueError("duplicate JSON key")
            result[key] = value
        return result
    def constant(value):
        raise ValueError("nonfinite JSON value")
    return json.loads(raw, object_pairs_hook=pairs, parse_constant=constant)

def validate(row):
    if not isinstance(row, dict) or not REQUIRED <= row.keys() or row.keys() - REQUIRED - {"duration_s"}:
        raise ValueError("unexpected event shape")
    if not isinstance(row["id"], str) or not HEX.fullmatch(row["id"]):
        raise ValueError("invalid event id")
    if not isinstance(row["case_id"], str) or not CASE.fullmatch(row["case_id"]):
        raise ValueError("invalid case id")
    channel, stage, evidence = (row[k] for k in ("channel", "stage", "evidence"))
    if not all(isinstance(v, str) for v in (channel, stage, evidence)) or channel not in CHANNELS:
        raise ValueError("invalid channel or stage")
    if type(row["at_ms"]) is not int or not 0 < row["at_ms"] < 4102444800000:
        raise ValueError("invalid timestamp")
    if stage in MANUAL:
        valid = evidence == "manual" and "duration_s" not in row
    elif stage in CALL:
        valid = channel == "phone" and evidence == "call_log" and type(row.get("duration_s")) is int and 0 <= row["duration_s"] <= 86400
    else:
        valid = stage == "notification" and channel != "phone" and evidence == "notification" and "duration_s" not in row
    if not valid:
        raise ValueError("invalid evidence/stage combination")
    return json.dumps(row, sort_keys=True, separators=(",", ":"), ensure_ascii=True)

def connect(path):
    db = sqlite3.connect(path)
    db.execute("PRAGMA foreign_keys=ON")
    db.executescript("""
    CREATE TABLE IF NOT EXISTS events(id TEXT PRIMARY KEY, case_id TEXT NOT NULL, channel TEXT NOT NULL,
      stage TEXT NOT NULL, at_ms INTEGER NOT NULL, payload TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS case_links(case_id TEXT PRIMARY KEY, vacancy_id TEXT NOT NULL);
    CREATE INDEX IF NOT EXISTS events_case_stage ON events(case_id,stage);
    """)
    return db

def import_payload(db, payload):
    if not isinstance(payload, dict) or set(payload) != {"schema","events"} or payload["schema"] != "slim-mobile.events.v1" or not isinstance(payload["events"], list):
        raise ValueError("invalid export envelope")
    if len(payload["events"]) > 100000:
        raise ValueError("too many events")
    checked = [(row, validate(row)) for row in payload["events"]]
    added = duplicate = 0
    with db:
        for row, canonical in checked:
            old = db.execute("SELECT payload FROM events WHERE id=?", (row["id"],)).fetchone()
            if old:
                if old[0] != canonical:
                    raise ValueError("event ID collision; import rolled back")
                duplicate += 1
            else:
                db.execute("INSERT INTO events VALUES(?,?,?,?,?,?)",
                           (row["id"],row["case_id"],row["channel"],row["stage"],row["at_ms"],canonical))
                added += 1
    return {"added": added, "duplicate": duplicate}

def link(db, case_id, vacancy_id):
    if not isinstance(case_id, str) or not isinstance(vacancy_id, str) or not CASE.fullmatch(case_id) or not re.fullmatch(r"[0-9]{1,20}", vacancy_id):
        raise ValueError("invalid link")
    with db:
        old=db.execute("SELECT vacancy_id FROM case_links WHERE case_id=?", (case_id,)).fetchone()
        if old and old[0]!=vacancy_id:
            raise ValueError("link conflict; resolve explicitly")
        db.execute("INSERT OR IGNORE INTO case_links VALUES(?,?)",(case_id,vacancy_id))

def report(db):
    return {"distinct_cases": db.execute("SELECT count(DISTINCT case_id) FROM events").fetchone()[0],
            "linked_cases": db.execute("SELECT count(*) FROM case_links WHERE case_id IN (SELECT case_id FROM events)").fetchone()[0],
            "events_by_channel": dict(db.execute("SELECT channel,count(*) FROM events GROUP BY channel")),
            "distinct_cases_by_stage": dict(db.execute("SELECT stage,count(DISTINCT case_id) FROM events GROUP BY stage")),
            "note": "Stages overlap. Notification/call is not an interview. Manual stage counts are cases, not session counts."}

def report_window(db, start_ms, end_ms):
    if type(start_ms) is not int or type(end_ms) is not int or not 0 <= start_ms < end_ms <= 4102444800000:
        raise ValueError("invalid half-open time window")
    rows = db.execute("""
        SELECT e.stage, count(*), count(DISTINCT e.case_id), count(DISTINCT l.vacancy_id)
        FROM events e LEFT JOIN case_links l ON e.case_id=l.case_id
        WHERE e.at_ms>=? AND e.at_ms<?
        GROUP BY e.stage
    """, (start_ms,end_ms))
    return {"start_ms":start_ms,"end_ms":end_ms,"stages":{
        stage:{"events":n,"cases":cases,"linked_vacancies":vacancies}
        for stage,n,cases,vacancies in rows},
        "note":"Half-open UTC epoch window; manual events are not independently verified sessions; distinct cases and linked vacancies are separate."}

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("command",choices=["import","report","link","window"])
    parser.add_argument("args",nargs="*")
    parser.add_argument("--db",required=True)
    a=parser.parse_args()
    db=connect(a.db)
    try:
        if a.command=="import" and len(a.args)==1:
            with Path(a.args[0]).open("rb") as f:
                raw=f.read(MAX_BYTES+1)
            if len(raw)>MAX_BYTES: raise ValueError("file too large")
            result=import_payload(db,strict_loads(raw))
        elif a.command=="link" and len(a.args)==2:
            link(db,*a.args); result={"linked":True}
        elif a.command=="window" and len(a.args)==2:
            result=report_window(db,int(a.args[0]),int(a.args[1]))
        elif a.command=="report" and not a.args:
            result=report(db)
        else:
            parser.error("invalid command arguments")
        print(json.dumps(result,ensure_ascii=False,indent=2))
    except (ValueError, OSError, sqlite3.Error, RecursionError) as e:
        parser.exit(1, f"Import or operation rejected: {type(e).__name__}\n")
    finally:
        db.close()

if __name__=="__main__":
    main()
