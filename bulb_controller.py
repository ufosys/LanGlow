"""Local control of a single RGBCW bulb."""
import colorsys
import json
import sys
import threading
import time
from ipaddress import IPv4Address
from pathlib import Path
from tempfile import NamedTemporaryFile

import tinytuya


def get_data_dir():
    if getattr(sys, "frozen", False):
        return Path(sys.executable).parent
    return Path(__file__).resolve().parent


class BulbError(Exception):
    pass


# A command can re-enter the lock for discovery. Keep toggle's read and
# absolute power write together, including any retries.
_lock = threading.RLock()
_last_scan = float("-inf")
_config = get_data_dir() / "devices.json"


def save_json(path, data):
    temp = None
    try:
        with NamedTemporaryFile("w", encoding="utf-8", dir=path.parent,
                                suffix=".tmp", delete=False) as f:
            temp = Path(f.name)
            json.dump(data, f, indent=2, ensure_ascii=False)
        temp.replace(path)
    except OSError:
        raise BulbError(f"Could not save {path.name}. Check folder permissions.") from None
    finally:
        if temp:
            temp.unlink(missing_ok=True)


def _load(require_ip=True):
    try:
        rows = json.loads(_config.read_text(encoding="utf-8-sig"))
        row = next(d for d in rows if isinstance(d, dict) and
                   (d.get("category") == "dj" or "24" in (d.get("mapping") or {})
                    or len(rows) == 1))
        if not all(isinstance(row[k], str) and row[k].strip() for k in ("id", "key")):
            raise ValueError
        if float(row["version"]) not in (3.1, 3.2, 3.3, 3.4, 3.5):
            raise ValueError
    except (OSError, ValueError, KeyError, StopIteration, TypeError):
        raise BulbError("Check the bulb entry in devices.json or run the TinyTuya wizard.") from None
    if require_ip:
        try:
            IPv4Address(str(row.get("ip")))
        except ValueError:
            raise BulbError("Missing or invalid bulb IP. Try Rescan Bulb IP.") from None
    return rows, row


_UNREACHABLE = "Bulb unreachable. Check power, Wi-Fi and local key, or rescan."


def _attempt(row, values):
    device = None
    try:
        device = tinytuya.Device(row["id"], row["ip"], row["key"],
                                 version=float(row["version"]),
                                 connection_retry_delay=0.35, send_retry_limit=0)
        device.set_socketPersistent(False)
        device.set_socketTimeout(3)
        device.set_socketRetryLimit(2)
        result = device.status() if values is None else device.set_multiple_values(values)
        if isinstance(result, dict) and ("Err" in result or "Error" in result):
            return None, int(result["Err"])
        # A write can receive an empty ACK. A status read needs a payload.
        if values is None and not result:
            return None, tinytuya.ERR_TIMEOUT
        return result, None
    except TimeoutError:
        return None, tinytuya.ERR_TIMEOUT
    except OSError:
        return None, tinytuya.ERR_CONNECT
    except Exception:
        raise BulbError(_UNREACHABLE) from None
    finally:
        if device is not None:
            device.close()


def _exchange(row, values=None):
    result, error = _attempt(row, values)
    if error in (tinytuya.ERR_TIMEOUT, tinytuya.ERR_CONNECT, tinytuya.ERR_OFFLINE):
        time.sleep(0.35)
        result, error = _attempt(row, values)

    if error == tinytuya.ERR_OFFLINE and time.monotonic() - _last_scan >= 60:
        # FastAPI's synchronous handlers and the tray executor already run on
        # background workers. Keep discovery serialized with the original command.
        try:
            rescan_ip()
            row.update(_load()[1])
        except BulbError:
            # Wi-Fi may have recovered even without a discovery broadcast.
            pass
        result, error = _attempt(row, values)
    if error is not None:
        raise BulbError(_UNREACHABLE)
    return result


def _read(row):
    result = _exchange(row)
    try:
        dps = result["dps"]
        dps = dps.get("dps", dps)
        color = dps["24"]
        h, s, v = (int(color[i:i+4], 16) for i in (0, 4, 8))
        rgb = colorsys.hsv_to_rgb(h / 360, s / 1000, 1)
        mode = "color" if dps["21"] == "colour" else dps["21"]
        level = v if mode == "color" else int(dps["22"])
        return dict(online=True, name=row.get("name") or "RGBCW Bulb", on=dps["20"],
                    countdown_seconds=int(dps.get("26") or 0),
                    mode=mode, brightness=max(1, round(level / 10)),
                    temp=round(int(dps["23"]) / 10),
                    hex="#" + "".join(f"{round(c * 255):02x}" for c in rgb))
    except (KeyError, AttributeError, ValueError, TypeError):
        raise BulbError("Incomplete bulb status. Check the bulb configuration.") from None


def get_status():
    with _lock:
        return _read(_load()[1])


def _write(values):
    with _lock:
        _exchange(_load()[1], values)
    return {"ok": True}


def set_countdown(seconds: int):
    """Set the bulb's hardware timer. Zero cancels it without changing power."""
    if type(seconds) is not int or not 0 <= seconds <= 86400:
        raise ValueError("Countdown must be 0 to 86400 whole seconds.")
    return _write({"26": seconds})


def set_power(on: bool):
    return _write({"20": on})


def toggle():
    with _lock:
        row = _load()[1]
        on = not _read(row)["on"]
        _exchange(row, {"20": on})
        return {"ok": True, "on": on}


def set_white(brightness: int, temp: int):
    return _write({"20": True, "21": "white", "22": brightness * 10, "23": temp * 10})


def set_colour(r: int, g: int, b: int, brightness: int):
    h, s, _ = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
    hsv = f"{round(h * 360):04x}{round(s * 1000):04x}{brightness * 10:04x}"
    return _write({"20": True, "21": "colour", "24": hsv})


def rescan_ip():
    global _last_scan
    with _lock:
        rows, row = _load(require_ip=False)
        try:
            found = tinytuya.deviceScan(poll=False, byID=True, maxretry=8)
            ip = str(IPv4Address(found[row["id"]]["ip"]))
        except Exception:
            raise BulbError("Bulb not found. Check Wi-Fi and try again.") from None
        finally:
            _last_scan = time.monotonic()
        if ip != row.get("ip"):
            row["ip"] = ip
            save_json(_config, rows)
        return {"ok": True}
