"""Actual idle session expiry; credentials are confined to the private test folder."""
import json
import pathlib
import sys
import time
import urllib.error
import urllib.request

from test_accounts import BASE
from test_transfers import browser

path = pathlib.Path(sys.argv[2])
if sys.argv[1] == "start":
    client = browser()
    cookie = next(cookie.value for cookie in client.jar if cookie.name == "JSESSIONID")
    path.write_text(json.dumps({"cookie": cookie, "at": time.time()}), encoding="utf-8")
else:
    state = json.loads(path.read_text())
    while time.time() - state["at"] < 62:
        time.sleep(min(20, 62 - (time.time() - state["at"])))
    request = urllib.request.Request(BASE + "/api/v1/accounts", headers={"Cookie": "JSESSIONID=" + state["cookie"]})
    try:
        response = urllib.request.urlopen(request, timeout=10)
    except urllib.error.HTTPError as error:
        response = error
    assert response.status == 401, response.status
    path.unlink()
    print("PASS T02 actual idle session expiry returns 401 without exposing accounts")
