"""Stop only the risk process started by the disposable test harness."""
import os
import pathlib
import subprocess
import time
import urllib.request
import uuid

from test_transfers import account, balance, browser, transfer

client = browser()
source, target = account("100.00"), account("1.00")
key = uuid.uuid4()
result = subprocess.run(["taskkill", "/PID", os.environ["TEST_RISK_PID"], "/T", "/F"], capture_output=True, timeout=10)
assert result.returncode == 0
status, held = transfer(client, source, target, "5.00", key)
assert status == 202, held
assert balance(source) == "100.00"
detail = client.call(f"/api/v1/transfers/{held['id']}")[1]
assert detail["risk"][0]["result"] == "UNAVAILABLE"
root = pathlib.Path(__file__).resolve().parents[2]
with subprocess.Popen([os.environ["TEST_RISK_PYTHON"], "-m", "uvicorn", "app.main:app", "--host", "127.0.0.1", "--port", "18001"],
                      cwd=root / "risk-service", stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, creationflags=subprocess.CREATE_NO_WINDOW) as risk:
    try:
        for _ in range(30):
            try:
                urllib.request.urlopen("http://127.0.0.1:18001/health", timeout=1).close()
                break
            except OSError:
                time.sleep(0.1)
        assert transfer(client, source, target, "5.00", key) == (202, held)
        assert balance(source) == "100.00"
        assert transfer(client, source, target, "5.00")[0] == 201
        assert balance(source) == "95.00"
        print("PASS T12 risk outage held funds; recovery did not auto-approve; fresh request posted")
    finally:
        risk.terminate()
        risk.wait(timeout=10)
