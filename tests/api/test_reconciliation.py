import json
import pathlib
import unittest
import urllib.error
import urllib.request
import uuid

from test_accounts import BASE
from test_transfers import browser, sql

FIXTURES = pathlib.Path(__file__).resolve().parents[2] / "fixtures" / "statements"


def upload(client, content):
    boundary = str(uuid.uuid4())
    body = bytearray()
    for key, value in {"start": "2026-01-02T00:00:00Z", "end": "2026-01-03T00:00:00Z"}.items():
        body.extend(f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'.encode())
    body.extend(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="statement.csv"\r\nContent-Type: text/csv\r\n\r\n'.encode())
    body.extend(content)
    body.extend(f'\r\n--{boundary}--\r\n'.encode())
    request = urllib.request.Request(BASE + "/api/v1/operations/reconciliations", data=bytes(body), method="POST",
                                     headers={"Content-Type": "multipart/form-data; boundary=" + boundary, "X-CSRF-TOKEN": client.csrf})
    try:
        response = client.http.open(request, timeout=15)
    except urllib.error.HTTPError as error:
        response = error
    raw = response.read()
    return response.status, json.loads(raw) if raw else None


class ReconciliationTests(unittest.TestCase):
    def test_T15_independent_fixture_and_digest_deduplication(self):
        sam = browser("sam")
        before = sql("SELECT count(*),sum(signed_amount) FROM entries").stdout
        status, first = upload(sam, (FIXTURES / "mismatched.csv").read_bytes())
        self.assertEqual(status, 200, first)
        self.assertEqual(upload(sam, (FIXTURES / "mismatched.csv").read_bytes()), (200, first))
        report = sam.call(f"/api/v1/operations/reconciliations/{first['id']}")[1]
        self.assertEqual((report["reference_count"], report["matched_count"], report["exception_count"]), (5, 1, 4))
        self.assertEqual({row["reference"]: row["category"] for row in report["exceptions"]},
                         {"FL-102": "AMOUNT_MISMATCH", "FL-103": "MISSING_EXTERNAL", "FL-104": "UNKNOWN_EXTERNAL", "FL-105": "DUPLICATE_EXTERNAL"})
        self.assertEqual(report["exceptions"][0]["expectedAmount"], "20.00")
        self.assertEqual(report["exceptions"][0]["receivedAmount"], "19.00")
        self.assertEqual(before, sql("SELECT count(*),sum(signed_amount) FROM entries").stdout)
        status, matching = upload(sam, (FIXTURES / "matching.csv").read_bytes())
        self.assertEqual(status, 200, matching)
        report = sam.call(f"/api/v1/operations/reconciliations/{matching['id']}")[1]
        self.assertEqual((report["matched_count"], report["exception_count"]), (4, 0))

    def test_T16_malformed_oversized_and_unauthorized(self):
        sam = browser("sam")
        self.assertEqual(upload(sam, (FIXTURES / "malformed.csv").read_bytes())[0], 400)
        self.assertEqual(upload(sam, b"x" * (1048576 + 1))[0], 413)
        self.assertEqual(upload(browser(), (FIXTURES / "matching.csv").read_bytes())[0], 403)
        self.assertEqual(upload(sam, b"reference,currency,amount,booked_at\n=CMD,EUR,1.00,2026-01-02T12:00:00Z\n")[0], 400)


if __name__ == "__main__":
    unittest.main(verbosity=2)
