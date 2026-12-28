import json
import re
import socket
import sys
import threading
from pathlib import Path
from typing import Literal

import uvicorn
from fastapi import FastAPI, HTTPException, Path as PathParam
from fastapi.responses import JSONResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field, StrictBool, TypeAdapter, ValidationError

import bulb_controller as bulb

app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
WEB = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent)) / "web"
PRESETS = bulb.get_data_dir() / "presets.json"
preset_lock = threading.Lock()
on_presets_changed = None


@app.exception_handler(bulb.BulbError)
async def unavailable(request, exc):
    return JSONResponse({"online": False, "detail": str(exc)}, status_code=503)


@app.middleware("http")
async def local_requests(request, call_next):
    if request.headers.get("sec-fetch-site") == "cross-site":
        return JSONResponse({"detail": "Cross-site request blocked"}, status_code=403)
    response = await call_next(request)
    response.headers["Cache-Control"] = "no-store"
    response.headers["X-Frame-Options"] = "DENY"
    return response


class Power(BaseModel):
    on: StrictBool


class Timer(BaseModel):
    minutes: int = Field(ge=0, le=1440, strict=True)


class Level(BaseModel):
    brightness: int = Field(ge=1, le=100, strict=True)


class White(Level):
    temp: int = Field(ge=0, le=100, strict=True)


class Color(Level):
    hex: str = Field(pattern=r"^#[0-9a-fA-F]{6}$")


class Mood(BaseModel):
    name: str = Field(min_length=1, max_length=28)
    slug: str = Field(pattern=r"^[a-z0-9-]+$")


class WhiteMood(Mood, White):
    mode: Literal["white"]


class ColorMood(Mood, Color):
    mode: Literal["color"]


moods = TypeAdapter(list[WhiteMood | ColorMood])
defaults = [
    dict(name="Warm Chill", slug="warm-chill", mode="white", brightness=45, temp=5),
    dict(name="Daylight", slug="daylight", mode="white", brightness=100, temp=95),
    dict(name="Gaming Purple", slug="gaming-purple", mode="color", brightness=80, hex="#922bff"),
    dict(name="Deep Red", slug="deep-red", mode="color", brightness=55, hex="#ff1028"),
    dict(name="Cyber Cyan", slug="cyber-cyan", mode="color", brightness=90, hex="#00edff"),
]


def _presets():
    if not PRESETS.exists():
        bulb.save_json(PRESETS, defaults)
    try:
        return [p.model_dump() for p in moods.validate_json(PRESETS.read_bytes())]
    except (ValidationError, OSError):
        raise bulb.BulbError("Cannot read presets.json. Check or rename it.") from None


@app.get("/api/status")
def status():
    return bulb.get_status()


@app.post("/api/timer")
def timer(data: Timer):
    return bulb.set_countdown(data.minutes * 60)


@app.get("/api/timer/{minutes}")
def timer_widget(minutes: int = PathParam(ge=0, le=1440)):
    return bulb.set_countdown(minutes * 60)


@app.post("/api/power")
def power(data: Power):
    return bulb.set_power(data.on)


@app.get("/api/toggle")
@app.post("/api/toggle")
def toggle():
    return bulb.toggle()


@app.post("/api/white")
def white(data: White):
    return bulb.set_white(data.brightness, data.temp)


@app.post("/api/color")
def color(data: Color):
    return bulb.set_colour(*bytes.fromhex(data.hex[1:]), data.brightness)


@app.get("/api/presets")
def presets():
    with preset_lock:
        return _presets()


@app.post("/api/presets")
def save(data: dict):
    name = data.get("name")
    if not isinstance(name, str) or not name.strip():
        raise HTTPException(422, "Enter a preset name.")
    name = name.strip()
    slug = re.sub("[^a-z0-9]+", "-", name.lower()).strip("-")
    if not slug:
        raise HTTPException(422, "Include a letter A-Z or number.")
    with preset_lock:
        items = _presets()
        if any(p["slug"] == slug for p in items):
            raise HTTPException(409, "That preset already exists.")
        try:
            item = moods.validate_python([{**data, "slug": slug, "name": name}])[0].model_dump()
        except ValidationError:
            raise HTTPException(422, "Invalid preset settings.") from None
        bulb.save_json(PRESETS, items + [item])
    if on_presets_changed:
        on_presets_changed()
    return item


def apply_mood(item):
    if item["mode"] == "white":
        return white(White(**item))
    return color(Color(**item))


@app.get("/api/preset/{slug}")
@app.post("/api/preset/{slug}")
def preset(slug: str):
    for item in presets():
        if item["slug"] == slug:
            return apply_mood(item)
    raise HTTPException(404, "Unknown preset.")


@app.post("/api/rescan")
def rescan():
    return bulb.rescan_ip()


@app.get("/api/network-info")
def network_info():
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
            # Route lookup only. No packets are sent.
            sock.connect(("192.0.2.1", 80))
            ip = sock.getsockname()[0]
    except OSError:
        try:
            ip = socket.gethostbyname(socket.gethostname())
        except OSError:
            raise bulb.BulbError("Connect this PC to Wi-Fi.") from None
    url = f"http://{ip}:8765"
    return {"url": url, "toggle": url + "/api/toggle",
            "presets": {p["slug"]: url + "/api/preset/" + p["slug"] for p in presets()}}


app.mount("/", StaticFiles(directory=WEB, html=True), name="web")

if __name__ == "__main__":
    uvicorn.run(app, host="0.0.0.0", port=8765, access_log=False)
