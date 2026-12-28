"""Local pre-publish check. Never print matched values or private file contents."""
import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PRIVATE = {"devices.json", "snapshot.json", "tuya-raw.json", "tinytuya.json", "presets.json",
           ".env", "local.properties", "keystore.properties", "setup.json"}
FIELDS = {"id", "deviceid", "gwid", "devid", "key", "localkey", "apikey", "apisecret",
          "apideviceid", "accessid", "accesssecret", "clientid", "clientsecret", "secret",
          "ip", "mac", "uuid", "productkey", "productid", "token", "password", "passwd", "pwd"}


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, stderr=subprocess.DEVNULL)


def collect(value):
    if isinstance(value, list):
        for item in value:
            yield from collect(item)
    elif isinstance(value, dict):
        for key, item in value.items():
            name = re.sub("[^a-z0-9]", "", key.lower())
            if isinstance(item, str) and item and (name in FIELDS or name.endswith(("password", "secret"))):
                yield item
            elif isinstance(item, (dict, list)):
                yield from collect(item)


def main():
    values = set()
    for name in ("devices.json", "tinytuya.json", "snapshot.json"):
        source = ROOT / name
        if source.exists():
            values.update(collect(json.loads(source.read_text(encoding="utf-8-sig"))))
    if not values:
        raise SystemExit("No private reference values found. Cannot certify a match check.")
    needles = {form.encode().lower() for v in values
               for form in (v, json.dumps(v)[1:-1])}

    def matches(data):
        lower = data.lower()
        return sum(lower.count(value) for value in needles)

    paths = set(git("ls-files", "-co", "--exclude-standard", "-z").split(b"\0")) - {b""}
    hits = 0
    for raw in paths:
        path = ROOT / raw.decode()
        hits += matches(raw)
        if path.name.lower() in PRIVATE or path.suffix.lower() in {".secret", ".jks", ".keystore", ".apk", ".aab", ".exe"}:
            hits += 1
        if path.is_file():
            hits += matches(path.read_bytes())
    staged = 0
    for entry in git("ls-files", "--stage", "-z").split(b"\0"):
        if entry:
            oid = entry.split(b" ", 2)[1].decode("ascii")
            hits += matches(git("cat-file", "blob", oid))
            staged += 1
    if hits:
        raise SystemExit(f"STOP. {hits} private matches or forbidden files. Do not publish.")
    print(f"Checked {len(paths)} Git-visible paths and {staged} index blobs. Zero private matches.")


if __name__ == "__main__":
    try:
        main()
    except Exception:
        raise SystemExit("Audit incomplete. Check Git and private JSON files locally.") from None
