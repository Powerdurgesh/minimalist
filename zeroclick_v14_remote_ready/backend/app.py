import hmac
import json
import os
import secrets
import sqlite3
from datetime import datetime, timezone
from functools import wraps
from pathlib import Path

from flask import Flask, jsonify, render_template, request, Response

app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = 16 * 1024
DB = Path(os.environ.get("DB_PATH", str(Path(__file__).with_name("events.db"))))

SCENARIOS = {
    "benign_image": ("Normal image message", "Synthetic valid message-processing event.", "info", [], False),
    "malformed_metadata": ("Malformed attachment metadata", "Synthetic metadata validation failure.", "high",
                           ["metadata_length_mismatch", "parser_exception_simulated"], True),
    "resource_exhaustion": ("Parser resource limit", "Synthetic resource-limit threshold exceeded.", "medium",
                            ["resource_limit_exceeded"], True),
    "unexpected_format": ("Unexpected attachment format", "Synthetic format allowlist violation.", "medium",
                          ["unsupported_format"], True),
}

def db():
    DB.parent.mkdir(parents=True, exist_ok=True)
    con = sqlite3.connect(DB)
    con.row_factory = sqlite3.Row
    return con

def init_db():
    with db() as con:
        con.execute("""CREATE TABLE IF NOT EXISTS events (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            created_at TEXT NOT NULL,
            source TEXT NOT NULL,
            scenario TEXT NOT NULL,
            title TEXT NOT NULL,
            description TEXT NOT NULL,
            severity TEXT NOT NULL,
            indicators TEXT NOT NULL,
            blocked INTEGER NOT NULL
        )""")

def admin_credentials():
    return os.environ.get("ADMIN_USERNAME", ""), os.environ.get("ADMIN_PASSWORD", "")

def device_tokens():
    raw = os.environ.get("DEVICE_TOKENS", "{}")
    try:
        value = json.loads(raw)
        return value if isinstance(value, dict) else {}
    except json.JSONDecodeError:
        return {}

def require_admin():
    username, password = admin_credentials()
    if not username or not password:
        return Response("Admin access is not configured.", 503)
    auth = request.authorization
    if not auth or not (hmac.compare_digest(auth.username or "", username)
                        and hmac.compare_digest(auth.password or "", password)):
        return Response("Authentication required.", 401,
                        {"WWW-Authenticate": 'Basic realm="ZeroClick Admin"'})
    return None

@app.before_request
def protect_admin_routes():
    # Dashboard and its event-management APIs are admin-only.
    if request.path == "/" or request.path in ("/api/events", "/api/simulate", "/api/reset"):
        failure = require_admin()
        if failure:
            return failure

@app.after_request
def security_headers(response):
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "no-referrer"
    response.headers["Cache-Control"] = "no-store"
    if request.is_secure:
        response.headers["Strict-Transport-Security"] = "max-age=31536000; includeSubDomains"
    return response

def save_event(source, scenario_key):
    title, description, severity, indicators, blocked = SCENARIOS[scenario_key]
    stamp = datetime.now(timezone.utc).isoformat()
    with db() as con:
        cur = con.execute("""INSERT INTO events
            (created_at, source, scenario, title, description, severity, indicators, blocked)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
            (stamp, source, scenario_key, title, description, severity,
             ", ".join(indicators), int(blocked)))
        event_id = cur.lastrowid
    return {"id": event_id, "created_at": stamp, "source": source, "scenario": scenario_key,
            "title": title, "description": description, "severity": severity,
            "indicators": ", ".join(indicators), "blocked": blocked}

@app.get("/")
def dashboard():
    return render_template("index.html")

@app.get("/api/health")
def health():
    return jsonify({"status": "online", "mode": "safe-simulation-only"})

@app.get("/api/events")
def events():
    with db() as con:
        rows = con.execute("SELECT * FROM events ORDER BY id DESC LIMIT 100").fetchall()
    return jsonify([dict(r) for r in rows])

@app.post("/api/simulate")
def simulate():
    data = request.get_json(silent=True) or {}
    key = data.get("scenario")
    if key not in SCENARIOS:
        return jsonify({"error": "Unknown simulation scenario"}), 400
    return jsonify(save_event("web-dashboard", key)), 201

@app.post("/api/mobile-event")
def mobile_event():
    # Each phone receives its own token. Never accept personal data.
    auth = request.headers.get("Authorization", "")
    if not auth.startswith("Bearer "):
        return jsonify({"error": "Device token required"}), 401
    supplied = auth[7:].strip()
    matched_label = None
    for token, label in device_tokens().items():
        if isinstance(token, str) and secrets.compare_digest(supplied, token):
            matched_label = str(label)[:48]
            break
    if matched_label is None:
        return jsonify({"error": "Invalid device token"}), 403

    data = request.get_json(silent=True) or {}
    key = data.get("scenario")
    if key not in SCENARIOS:
        return jsonify({"error": "Unknown simulation scenario"}), 400
    return jsonify(save_event(matched_label, key)), 201

@app.post("/api/reset")
def reset():
    with db() as con:
        con.execute("DELETE FROM events")
    return jsonify({"ok": True})

init_db()

if __name__ == "__main__":
    # Local development only. Public deployment uses Gunicorn behind HTTPS.
    app.run(host="127.0.0.1", port=5000, debug=False)
