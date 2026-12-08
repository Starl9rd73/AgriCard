"""Actual Oracle APDU tests, two disposable simulators. No employee card is modified.
The second CAP is generated from production source with test-only corruption hooks;
those hooks are never compiled into the production CAP or committed as an applet.
"""
import json
import os
from pathlib import Path
import shutil
import socket
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parents[1]
TOOLS = Path(os.environ.get("SMARTCARD_HOME", "D:/SmartCard"))
JAVA = TOOLS / "tools/jdk-25.0.5+8/bin/java.exe"
SIM = TOOLS / "tools/oracle-javacard-26.0"
MODULES = os.pathsep.join(str(SIM / f"client/{p}") for p in ("AMService", "COMService"))
JARS = os.pathsep.join(str(SIM / f"client/{p}") for p in ("AMService/amservice.jar", "COMService/socketprovider.jar"))
RESULTS = []

def passed(name):
    RESULTS.append({"name": name, "status": "PASS"})
    print("PASS", name, flush=True)

def run(command, **kwargs):
    p = subprocess.run([str(x) for x in command], capture_output=True, text=True, timeout=120, **kwargs)
    if p.returncode:
        raise RuntimeError(f"Command failed: {command[0]}\n{p.stderr[-1500:]}")
    return p.stdout

def worker(work, port, operation, aid, extra="", photo="", public=""):
    env = dict(os.environ, AGRI_SIMULATOR_PORT=str(port))
    output = run([JAVA, "--module-path", MODULES, "--add-modules", "ALL-MODULE-PATH",
                  "-cp", work / "bridge/build", "CardWorker", TOOLS, work],
                 input=f"{operation};{aid};313233343536;{extra};{photo};{public}\n", env=env)
    lines = [x for x in output.splitlines() if x.startswith(("OK|", "SW|", "ERROR|"))]
    if not lines or not lines[-1].startswith("OK|"):
        tail = (work / f"sim-{port}.log").read_text(errors="replace")[-1800:]
        raise AssertionError(f"Worker did not confirm success: {operation} {aid}; {lines[-1:]}; {tail}")
    return lines[-1].split("|")

def start(work, port, restore=False):
    # Bind check before launch; never connect a test to somebody else's listener.
    with socket.socket() as s:
        s.bind(("127.0.0.1", port))
    log = open(work / f"sim-{port}.log", "ab")
    cmd = [str(SIM / "runtime/bin/jcsw.exe"), f"-p={port}", f"-o={work / 'test.eeprom'}"]
    if restore: cmd.append(f"-i={work / 'test.eeprom'}")
    p = subprocess.Popen(cmd, stdout=log, stderr=log, creationflags=subprocess.CREATE_NO_WINDOW)
    for _ in range(100):
        if p.poll() is not None: raise RuntimeError("Test simulator exited")
        try:
            with socket.create_connection(("127.0.0.1", port), timeout=.2): return p, log
        except OSError: time.sleep(.1)
    p.terminate(); p.wait(); log.close(); raise RuntimeError("Test simulator timeout")

def stop(p, log):
    p.terminate(); p.wait(timeout=15); log.close()

def suite(tamper, port):
    with tempfile.TemporaryDirectory(prefix="card-crypto-", dir=ROOT / "data") as folder:
        work = Path(folder)
        (work / "scripts").mkdir()
        shutil.copy(ROOT / "scripts/Build-Card.ps1", work / "scripts")
        shutil.copytree(ROOT / "card", work / "card", ignore=shutil.ignore_patterns("build"))
        (work / "bridge").mkdir()
        shutil.copy(ROOT / "bridge/CardWorker.java", work / "bridge")
        if tamper:
            source = work / "card/src/vn/agricard/card/EmployeeApplet.java"
            text = source.read_text(encoding="utf-8")
            text = text.replace("      default: ISOException.throwIt", """
      case 0x7f: require(); receive(a); info[(short) (input[0] & 255)] ^= 1; break;
      case 0x7e:
        require();
        Util.arrayCopyNonAtomic(info, (short) 0, record, (short) 0, RECORD);
        Util.arrayCopyNonAtomic(info, RECORD, info, (short) 0, RECORD);
        Util.arrayCopyNonAtomic(record, (short) 0, info, RECORD, RECORD); break;
      default: ISOException.throwIt""")
            source.write_text(text, encoding="utf-8")
        run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", work / "scripts/Build-Card.ps1"], env=dict(os.environ, SMARTCARD_HOME=str(TOOLS)))
        run([JAVA.with_name("javac.exe"), "-cp", JARS + os.pathsep + str(work / "bridge/build"),
             "-d", work / "bridge/build", ROOT / "bridge/CardCryptoProbe.java"])
        p, log = start(work, port)
        try:
            aid = "F04147524903AA0001"
            profile = b"APDU_TEST_EMPLOYEE|2000-01-01|000000000001"
            image = bytes(range(256)) * 3
            first = worker(work, port, "PROVISION", aid, profile.hex(), image.hex())
            assert bytes.fromhex(first[1]) == profile and bytes.fromhex(first[2]) == image
            passed(f"{'fixture' if tamper else 'production'} CAP actual provisioning/readback")
            raw = worker(work, port, "INSPECT", aid, public=first[3])
            assert len(bytes.fromhex(raw[3])) == 228
            assert profile not in bytes.fromhex(raw[3]) and image[:32] not in bytes.fromhex(raw[4])
            passed("actual persistent encrypted profile/photo records")
            if not tamper:
                other = worker(work, port, "PROVISION", "F04147524903AA0002", profile.hex(), image.hex())
                assert first[3] != other[3]
                passed("each applet instance has its own RSA key pair")
                for i in range(3, 17):
                    extra = worker(work, port, "PROVISION", f"F04147524903AA{i:04X}", profile.hex(), image.hex())
                    assert extra[3] != first[3]
                check = worker(work, port, "INSPECT", aid, public=first[3])
                assert check[1:3] == first[1:3]
                passed("16 employees provisioned with separate keys; shared crypto engines preserve first card")
                stop(p, log); p, log = start(work, port, restore=True)
                restored = worker(work, port, "INSPECT", aid, public=first[3])
                assert restored[1:3] == first[1:3] and restored[3:5] == raw[3:5]
                passed("EEPROM restart preserves ciphertext, AES key, RSA identity and plaintext readback")
            output = run([JAVA, "--module-path", MODULES, "--add-modules", "ALL-MODULE-PATH",
                          "-cp", work / "bridge/build", "CardCryptoProbe", port, aid] + (["tamper-fixture"] if tamper else []))
            for line in output.splitlines():
                if line.startswith("PASS "): passed(("fixture: " if tamper else "production: ") + line[5:])
        finally:
            stop(p, log)

if __name__ == "__main__":
    (ROOT / "data").mkdir(exist_ok=True)
    suite(False, 19086)
    suite(True, 19087)
    output = ROOT / "test-results/card-crypto-apdu.json"
    output.parent.mkdir(exist_ok=True)
    output.write_text(json.dumps({"checks": RESULTS, "total": len(RESULTS)}, indent=2), encoding="utf-8")
