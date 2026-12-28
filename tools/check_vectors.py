"""Compare the JVM fixtures with installed TinyTuya 1.22 using synthetic data only."""
import argparse
from pathlib import Path
from unittest.mock import patch

import tinytuya
from tinytuya.core import header, udp_helper
from tinytuya.core.message_helper import TuyaMessage, pack_message, unpack_message

FIXTURE = Path(__file__).resolve().parents[1] / "android/app/src/test/resources/tuya35.properties"


def vectors():
    key, local, remote = (bytes(range(i, i + 16)) for i in (0, 16, 32))
    device = tinytuya.Device("fixture", "192.0.2.1", key.hex()[:16], version=3.5)
    device.real_local_key = device.local_key = key
    device.local_nonce = local

    def packet(seq, cmd, data, secret, response=False):
        iv = bytes(range(64 + seq, 76 + seq))
        msg = TuyaMessage(seq, cmd, 0 if response else None, data, 0, True, header.PREFIX_6699_VALUE, iv)
        raw = pack_message(msg, hmac_key=secret)
        decoded = unpack_message(raw, hmac_key=secret, no_retcode=not response)
        assert decoded.crc_good and decoded.payload == data
        return raw

    import hashlib
    import hmac
    start = packet(1, 3, local, key)
    challenge = packet(2, 4, remote + hmac.digest(key, local, hashlib.sha256), key, True)
    step = device._negotiate_session_key_generate_step_3(unpack_message(challenge, hmac_key=key))
    finish = packet(3, step.cmd, step.payload, key)
    assert device._negotiate_session_key_generate_finalize()
    session = device.local_key
    query = device.generate_payload(10)
    with patch("time.time", return_value=1700000000):
        control = device.generate_payload(7, {"20": True, "21": "white", "22": 540, "23": 320})
    status = b'{"data":{"dps":{"20":true,"21":"white","22":540,"23":320,"24":"007803e801f4","26":900}}}'
    return {
        "start": start, "challenge": challenge, "finish": finish, "session": session,
        "query": packet(4, query.cmd, query.payload, session),
        "control": packet(5, control.cmd, device.version_header + control.payload, session),
        "reply": packet(6, query.cmd, device.version_header + status, session, True),
        "ack": packet(7, control.cmd, b"", session, True),
        "announcement": packet(8, 19, b'{"gwId":"fixture"}', udp_helper.udpkey),
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--generate", action="store_true", help="Replace only the synthetic test fixtures")
    args = parser.parse_args()
    expected = "".join(f"{k}={v.hex()}\n" for k, v in vectors().items())
    if args.generate:
        FIXTURE.parent.mkdir(exist_ok=True, parents=True)
        FIXTURE.write_text(expected, encoding="ascii")
    if FIXTURE.read_text(encoding="ascii") != expected:
        raise SystemExit("TinyTuya and JVM fixtures differ")
    print("All 9 synthetic TinyTuya 3.5 fixtures match.")
