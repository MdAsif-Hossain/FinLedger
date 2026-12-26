"""Real HTTP session/ownership checks against a fresh disposable local database."""
import http.cookiejar
import json
import os
import unittest
import urllib.error
import urllib.parse
import urllib.request

BASE = os.environ.get("TEST_BASE_URL", "http://127.0.0.1:18080")


class Browser:
    def __init__(self):
        self.jar = http.cookiejar.CookieJar()
        self.http = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.csrf = ""

    def call(self, path, method="GET", data=None, csrf=True, key=None, json_body=False):
        headers = {}
        if csrf:
            headers["X-CSRF-TOKEN"] = self.csrf
        if key is not None:
            headers["Idempotency-Key"] = str(key)
        if data is not None:
            data = json.dumps(data).encode() if json_body else urllib.parse.urlencode(data).encode()
            headers["Content-Type"] = "application/json" if json_body else "application/x-www-form-urlencoded"
        request = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
        try:
            response = self.http.open(request, timeout=10)
        except urllib.error.HTTPError as error:
            response = error
        raw = response.read()
        self.last_headers = response.headers
        try:
            body = json.loads(raw) if raw else None
        except json.JSONDecodeError:
            body = None
        return response.status, body

    def bootstrap(self):
        status, body = self.call("/api/v1/session")
        assert status == 200
        self.csrf = body["csrfToken"]
        return body

    def login(self, name):
        self.bootstrap()
        status, _ = self.call("/api/v1/session", "POST", {"username": name, "password": os.environ["DEMO_PASSWORD"]})
        assert status == 204, status
        return self.bootstrap()


class AccountTests(unittest.TestCase):
    def test_T02_session_rotation_csrf_logout(self):
        browser = Browser()
        self.assertIsNone(browser.bootstrap()["user"])
        old = next(cookie.value for cookie in browser.jar if cookie.name == "JSESSIONID")
        status, _ = browser.call("/api/v1/session", "POST", {"username": "mina", "password": os.environ["DEMO_PASSWORD"]}, csrf=False)
        self.assertEqual(status, 403)
        self.assertIsNone(browser.bootstrap()["user"])
        self.assertEqual(browser.login("mina")["user"]["login"], "mina")
        new = next(cookie.value for cookie in browser.jar if cookie.name == "JSESSIONID")
        self.assertNotEqual(old, new)
        self.assertEqual(browser.call("/api/v1/session", "DELETE")[0], 204)
        self.assertEqual(browser.call("/api/v1/accounts")[0], 401)
        self.assertIsNone(browser.bootstrap()["user"])

    def test_T03_exact_balances_hidden_system_and_ownership(self):
        mina, leo, sam = Browser(), Browser(), Browser()
        mina.login("mina")
        leo.login("leo")
        sam.login("sam")
        status, accounts = mina.call("/api/v1/accounts")
        self.assertEqual(status, 200)
        self.assertEqual([a["balance"] for a in accounts], ["1000.00", "250.00"])
        self.assertEqual([a["balance"] for a in leo.call("/api/v1/accounts")[1]], ["400.00"])
        self.assertEqual(sam.call("/api/v1/accounts")[0], 403)
        everyday = accounts[0]["id"]
        self.assertEqual(leo.call(f"/api/v1/accounts/{everyday}/entries")[0], 404)
        self.assertEqual(mina.call("/api/v1/accounts/10000000-0000-4000-8000-000000000000/entries")[0], 404)
        self.assertEqual(mina.call("/api/v1/operations/reviews")[0], 403)
        status, page = mina.call(f"/api/v1/accounts/{everyday}/entries?limit=1")
        self.assertEqual(status, 200)
        self.assertEqual(page["items"][0]["amount"], "1000.00")
        self.assertEqual(page["nextCursor"], "")
        self.assertEqual(mina.call(f"/api/v1/accounts/{everyday}/entries?limit=0")[0], 400)
        self.assertEqual(mina.call(f"/api/v1/accounts/{everyday}/entries?cursor=invalid")[0], 400)
        status, problem = mina.call(f"/api/v1/accounts/{everyday}/entries?limit=0")
        self.assertEqual(problem["traceId"], mina.last_headers["X-Correlation-ID"])


if __name__ == "__main__":
    unittest.main()
