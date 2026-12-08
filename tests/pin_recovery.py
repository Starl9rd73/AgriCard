"""Crash the disposable backend after a real card CHANGE and before PostgreSQL commits."""
import argparse
import base64
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
import json
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import tempfile
import time
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen
from uuid import uuid4

import card_crypto_apdu as oracle

ROOT = oracle.ROOT
SIM_PORT = 19088


def exercise(compose, offline_card):
    def sql(statement):
        return compose("exec", "-T", "db", "psql", "-XAtq", "-v", "ON_ERROR_STOP=1",
                       "-U", "agricard", "-d", "agricard", "-f", "-", input=statement).strip()

    address = compose("port", "backend", "8180").strip()

    def api(path, token=None, body=None):
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = "Bearer " + token
        request = Request("http://" + address + "/api/" + path, headers=headers,
                          data=None if body is None else json.dumps(body).encode())
        with urlopen(request, timeout=60) as response:
            return json.load(response)

    def login(name, password):
        return api("auth/login", body={"username": name, "password": password})["token"]

    admin = login("admin", "AgriAdmin@2026")
    employee = login("nv01", "NhanVien@2026")
    assert sql("SELECT count(*) FROM cards;") == "0"
    old, new, final = "001234", "005678", "009876"
    photo = "data:image/jpeg;base64," + base64.b64encode((ROOT / "demo/portraits/nv01.jpg").read_bytes()).decode()
    request = api("employee/requests", employee, {"fullName": "Recovery Test", "dob": "2000-01-01",
                  "cccd": "000000000001", "photo": photo, "pin": old})
    issued = api(f"admin/requests/{request['id']}/issue", admin, {"groupId": 1})
    cid = int(issued["id"])

    def kiosk(pin):
        session = api("kiosk/login", body={"cardId": cid, "pin": pin})
        assert session["serial"] == issued["serial"] and api("kiosk/areas", session["token"])
        return session["token"]

    def read(admin_token):
        result = api(f"admin/cards/{cid}/read", admin_token, {})
        assert result["profile"] == f"{issued['serial']}|2|Recovery Test|2000-01-01|000000000001"
        assert result["photo"] == photo

    def snapshot():
        return sql("""SELECT md5(c.pin_cipher), md5(r.pin_cipher) FROM cards c
                      JOIN card_requests r ON r.id=c.request_id""")

    sql("""CREATE FUNCTION pause_pin_commit() RETURNS trigger LANGUAGE plpgsql AS $$
           BEGIN PERFORM pg_sleep(60); RETURN NEW; END $$;""")

    def interrupted_change(session, current, fresh):
        nonlocal address
        before = snapshot()
        sql("""CREATE TRIGGER pause_pin_update BEFORE UPDATE OF pin_cipher ON cards
               FOR EACH ROW EXECUTE FUNCTION pause_pin_commit();""")
        with ThreadPoolExecutor(max_workers=1) as pool:
            call = pool.submit(api, "kiosk/pin", session, {"oldPin": current, "newPin": fresh})
            try:
                deadline = time.monotonic() + 20
                while sql("""SELECT EXISTS(SELECT 1 FROM pg_stat_activity WHERE wait_event='PgSleep'
                             AND query ILIKE 'UPDATE cards SET pin_cipher=%');""") != "t":
                    if call.done():
                        call.result()
                        raise AssertionError("PIN change completed without reaching the DB barrier")
                    if time.monotonic() > deadline:
                        raise AssertionError("Backend did not reach the post-APDU update")
                    time.sleep(.1)
            finally:
                compose("kill", "-s", "SIGKILL", "backend")
            try:
                call.result(timeout=10)
            except HTTPError:
                raise
            except (ConnectionError, URLError):
                pass
            else:
                raise AssertionError("Interrupted request unexpectedly succeeded")
        # PostgreSQL can stay asleep after its client has been killed. Release only
        # that abandoned test connection so rollback finishes before removing the trigger.
        sql("""SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE wait_event='PgSleep'
               AND query ILIKE 'UPDATE cards SET pin_cipher=%';""")
        assert snapshot() == before, "Confirmed PIN changed before restart"
        sql("DROP TRIGGER pause_pin_update ON cards;")
        compose("start", "--wait", "--wait-timeout", "90", "backend")
        address = compose("port", "backend", "8180").strip()
        assert api("health")["status"] == "UP"
        print("Backend restarted after confirmed card CHANGE with the previous DB PIN still committed", flush=True)
        return before

    def confirmed(before):
        after = snapshot()
        card, request = after.split("|")
        assert after != before and card == request
        assert sql("SELECT pending_pin_cipher IS NULL AND status='ACTIVE' FROM cards;") == "t"

    before = interrupted_change(kiosk(old), old, new)
    session = kiosk(new)
    admin = login("admin", "AgriAdmin@2026")
    read(admin)
    confirmed(before)
    print("PASS crash after card CHANGE: kiosk accepted new PIN, admin read exact profile/JPEG, both DB copies synchronized", flush=True)

    before = interrupted_change(session, new, final)
    assert sql("SELECT pending_pin_cipher IS NOT NULL AND pending_pin_cipher <> pin_cipher FROM cards;") == "t"
    admin = login("admin", "AgriAdmin@2026")
    read(admin)
    confirmed(before)
    kiosk(final)
    print("PASS admin-first recovery after second crash, followed by kiosk login", flush=True)

    # Definite wrong-old-PIN errors must keep OwnerPIN's normal attempt counting.
    session = kiosk(final)
    try:
        api("kiosk/pin", session, {"oldPin": old, "newPin": new})
    except HTTPError as error:
        assert error.code == 401
    else:
        raise AssertionError("Wrong old PIN was accepted")
    assert sql("SELECT pending_pin_cipher IS NULL FROM cards;") == "t"
    api("kiosk/pin", session, {"oldPin": final, "newPin": old})
    kiosk(old)
    read(admin)
    print("PASS rejected old PIN and ordinary subsequent PIN change", flush=True)

    # The other ambiguous outcome: CHANGE could not reach the card at all.
    session = kiosk(old)
    with offline_card():
        try:
            api("kiosk/pin", session, {"oldPin": old, "newPin": final})
        except HTTPError as error:
            assert error.code == 503
        else:
            raise AssertionError("Offline CHANGE unexpectedly succeeded")
    assert sql("SELECT pending_pin_cipher IS NOT NULL FROM cards;") == "t"
    for operation in ("read", "read", "crypto", "read"):
        try:
            api(f"admin/cards/{cid}/{operation}", admin, {})
        except HTTPError as error:
            assert error.code == 409
        else:
            raise AssertionError("An unconfirmed candidate was accepted")
    kiosk(old)
    read(admin)
    assert sql("SELECT pending_pin_cipher IS NULL AND status='ACTIVE' FROM cards;") == "t"
    print("PASS interrupted before card CHANGE: repeated admin reads preserved retries, kiosk confirmed original PIN", flush=True)

    for status in (401, 401, 423):
        try:
            kiosk(final)
        except HTTPError as error:
            assert error.code == status
        else:
            raise AssertionError("Incorrect kiosk PIN was accepted")
    assert sql("SELECT status FROM cards;") == "PIN_BLOCKED"
    print("PASS three incorrect kiosk logins still lock the disposable card", flush=True)


def main(image):
    project = "agricard-pin-test-" + uuid4().hex[:12]
    (ROOT / "data").mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="pin-test-", dir=ROOT / "data") as directory:
        work = Path(directory)
        for name in ("scripts", "bridge"):
            (work / name).mkdir()
        shutil.copytree(ROOT / "card", work / "card", ignore=shutil.ignore_patterns("build"))
        shutil.copy(ROOT / "scripts/Build-Card.ps1", work / "scripts")
        shutil.copy(ROOT / "bridge/CardWorker.java", work / "bridge")
        env = dict(os.environ, SMARTCARD_HOME=str(oracle.TOOLS),
                   ORACLE_CLIENT_PROPERTIES=oracle.scp03_config().as_posix(),
                   ORACLE_SIMULATOR_DIR=oracle.SIM.as_posix(), DB_PASSWORD=secrets.token_hex(24),
                   AGRI_MASTER_KEY=secrets.token_hex(32), ADMIN_PASSWORD="AgriAdmin@2026")
        oracle.run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File",
                    work / "scripts/Build-Card.ps1"], env=env)
        backend = {"restart": "no", "ports": ["127.0.0.1::8180"],
                   "environment": {"AGRI_SIMULATOR_PORT": str(SIM_PORT)},
                   "volumes": [{"type": "bind", "source": (work / "card/build/cap").as_posix(),
                                "target": "/app/card/build/cap", "read_only": True}]}
        if image:
            backend["image"] = image
        overlay = work / "compose.json"
        overlay.write_text(json.dumps({"services": {"backend": backend, "db": {"restart": "no",
            "volumes": [{"type": "tmpfs", "target": "/var/lib/postgresql/data"}]}}}), encoding="utf-8")

        def compose(*args, **kwargs):
            result = subprocess.run(["docker", "compose", "-p", project, "-f", ROOT / "compose.yaml",
                                     "-f", ROOT / "compose.card.yaml", "-f", overlay, *args],
                                    cwd=ROOT, env=env, text=True, capture_output=True, timeout=600, **kwargs)
            if result.returncode:
                raise RuntimeError(f"Test compose {args[0]} failed: {result.stderr[-1500:]}")
            return result.stdout

        sim, log = oracle.start(work, SIM_PORT)

        @contextmanager
        def offline_card():
            nonlocal sim, log
            oracle.stop(sim, log)
            try:
                yield
            finally:
                sim, log = oracle.start(work, SIM_PORT, restore=True)

        try:
            compose("up", "-d", "--no-build" if image else "--build", "--wait", "--wait-timeout", "90", "backend")
            exercise(compose, offline_card)
        finally:
            try:
                cleanup = ["down", "--timeout", "1", "--volumes"]
                if not image:
                    cleanup.extend(["--rmi", "local"])
                compose(*cleanup)
            finally:
                oracle.stop(sim, log)


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O to enable the assertions")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--image", help="use a prebuilt local backend image instead of building the current sources")
    main(parser.parse_args().image)
