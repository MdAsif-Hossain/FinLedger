"""Financial scenarios over real HTTP and PostgreSQL; no mocked repository."""
import concurrent.futures
import os
import subprocess
import threading
import unittest
import uuid

from test_accounts import Browser

MINA = "00000000-0000-4000-8000-000000000001"
FUNDING = "10000000-0000-4000-8000-000000000000"


def sql(statement, app=False, check=True, timeout=60):
    env = os.environ.copy()
    if app:
        env.update(PGUSER="finledger_app", PGPASSWORD=env["DB_PASSWORD"])
    result = subprocess.run([os.path.join(env["POSTGRES_BIN"], "psql.exe"), "-X", "-At", "-v", "ON_ERROR_STOP=1", "-c", statement],
                            capture_output=True, text=True, timeout=timeout, env=env)
    if check and result.returncode:
        raise AssertionError(result.stderr)
    return result


def account(balance):
    aid, batch = str(uuid.uuid4()), str(uuid.uuid4())
    sql(f"""BEGIN;
    INSERT INTO accounts(id,owner_id,alias,kind,currency,balance) VALUES('{aid}','{MINA}','Test account','CUSTOMER','EUR',{balance});
    UPDATE accounts SET balance=balance-{balance} WHERE id='{FUNDING}';
    INSERT INTO journal_batches(id,reference,type,booked_at) VALUES('{batch}','TEST-{batch}','OPENING',now());
    INSERT INTO entries VALUES('{uuid.uuid4()}','{batch}','{aid}',{balance},'EUR',now()),('{uuid.uuid4()}','{batch}','{FUNDING}',-{balance},'EUR',now());
    UPDATE journal_batches SET closed=true WHERE id='{batch}'; COMMIT;""")
    return aid


def browser(name="mina"):
    result = Browser()
    result.login(name)
    return result


def transfer(client, source, target, amount="75.00", key=None):
    return client.call("/api/v1/transfers", "POST", {"fromAccountId": source, "toAccountId": target, "amount": amount, "currency": "EUR"},
                       key=key or uuid.uuid4(), json_body=True)


def balance(aid):
    return sql(f"SELECT balance FROM accounts WHERE id='{aid}'").stdout.strip()


def race(actions):
    barrier = threading.Barrier(len(actions))
    def run(action):
        barrier.wait(timeout=20)
        return action()
    with concurrent.futures.ThreadPoolExecutor(max_workers=len(actions)) as pool:
        futures = [pool.submit(run, action) for action in actions]
        return [future.result(timeout=30) for future in futures]


class TransferTests(unittest.TestCase):
    def setUp(self):
        self.mina = browser()
        self.sam = browser("sam")
        self.a, self.b = account("1000.00"), account("250.00")

    def tearDown(self):
        mismatches = sql("SELECT count(*) FROM accounts a WHERE balance<>(SELECT coalesce(sum(signed_amount),0) FROM entries WHERE account_id=a.id)").stdout.strip()
        self.assertEqual(mismatches, "0", "Stored projections differ from journal reconstruction")
        self.assertEqual(sql("SELECT coalesce(sum(signed_amount),0) FROM entries").stdout.strip(), "0.00")

    def test_T04_T05_T07_exact_money_and_replay(self):
        key = uuid.uuid4()
        status, receipt = transfer(self.mina, self.a, self.b, key=key)
        self.assertEqual(status, 201, receipt)
        self.assertEqual((balance(self.a), balance(self.b)), ("925.00", "325.00"))
        detail = self.mina.call(f"/api/v1/transfers/{receipt['id']}")[1]
        self.assertEqual([entry['amount'] for entry in detail['entries']], ['-75.00', '75.00'])
        self.assertEqual(detail['timeline'][0]['actor'], 'mina')
        self.assertEqual(transfer(self.mina, self.a, self.b, key=key), (201, receipt))
        self.assertEqual(transfer(self.mina, self.a, self.b, "76.00", key)[0], 409)
        for amount in ["0.00", "-1.00", "1.001", "1e2", " 1.00"]:
            self.assertIn(transfer(self.mina, self.a, self.b, amount)[0], [400, 422])
        self.assertEqual(transfer(self.mina, self.a, self.a)[0], 422)
        self.assertEqual(browser("leo").call("/api/v1/transfer-requests/current", key=key)[0], 404)
        self.assertEqual(browser("leo").call(f"/api/v1/transfers/{receipt['id']}")[0], 404)
        self.assertEqual(self.sam.call("/api/v1/transfers", "POST", {"fromAccountId": self.a, "toAccountId": self.b, "amount": "1.00", "currency": "EUR"}, key=uuid.uuid4(), json_body=True)[0], 403)

    def test_T06_twenty_identical_submissions(self):
        clients = [browser() for _ in range(20)]
        key = uuid.uuid4()
        results = race([lambda client=client: transfer(client, self.a, self.b, key=key) for client in clients])
        self.assertEqual([r[0] for r in results], [201] * 20, results)
        self.assertEqual(len({r[1]["id"] for r in results}), 1)
        self.assertEqual(balance(self.a), "925.00")

    def test_T08_rollback_and_same_key_recovery(self):
        key = uuid.uuid4()
        sql("""CREATE FUNCTION inject_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
        IF NEW.signed_amount=17.23 THEN RAISE EXCEPTION 'test fault after debit'; END IF; RETURN NEW; END $$;
        CREATE TRIGGER injected_failure BEFORE INSERT ON entries FOR EACH ROW EXECUTE FUNCTION inject_test_failure();""")
        try:
            self.assertEqual(transfer(self.mina, self.a, self.b, "17.23", key)[0], 503)
            self.assertEqual(balance(self.a), "1000.00")
            self.assertEqual(self.mina.call("/api/v1/transfer-requests/current", key=key)[0], 404)
        finally:
            sql("DROP TRIGGER injected_failure ON entries; DROP FUNCTION inject_test_failure();")
        self.assertEqual(transfer(self.mina, self.a, self.b, "17.23", key)[0], 201)

    def test_T09_competing_withdrawals_and_T10_opposite_directions(self):
        source = account("100.00")
        second = browser()
        results = race([lambda: transfer(self.mina, source, self.b, "80.00"), lambda: transfer(second, source, self.b, "80.00")])
        self.assertEqual(sorted(r[0] for r in results), [201, 409], results)
        self.assertEqual(balance(source), "20.00")
        results = race([lambda: transfer(self.mina, self.a, self.b, "10.00"), lambda: transfer(second, self.b, self.a, "10.00")])
        self.assertEqual([r[0] for r in results], [201, 201], results)
        self.assertEqual(balance(self.a), "1000.00")

    def test_T11_reversal_unique_link_and_insufficient_return_funds(self):
        _, original = transfer(self.mina, self.a, self.b)
        path = f"/api/v1/transfers/{original['id']}/reversals"
        key = uuid.uuid4()
        status, correction = self.sam.call(path, "POST", {"reasonCode": "CUSTOMER_REQUEST"}, key=key, json_body=True)
        self.assertEqual(status, 201, correction)
        self.assertEqual(self.sam.call(path, "POST", {"reasonCode": "CUSTOMER_REQUEST"}, key=key, json_body=True), (201, correction))
        self.assertEqual(self.sam.call(path, "POST", {"reasonCode": "CUSTOMER_REQUEST"}, key=uuid.uuid4(), json_body=True)[0], 409)
        self.assertEqual(self.sam.call(f"/api/v1/transfers/{correction['id']}/reversals", "POST", {"reasonCode": "CUSTOMER_REQUEST"}, key=uuid.uuid4(), json_body=True)[0], 409)
        self.assertEqual((balance(self.a), balance(self.b)), ("1000.00", "250.00"))
        target = account("1.00")
        _, original = transfer(self.mina, self.a, target, "75.00")
        self.assertEqual(transfer(self.mina, target, self.a, "76.00")[0], 201)
        self.assertEqual(self.sam.call(f"/api/v1/transfers/{original['id']}/reversals", "POST", {"reasonCode": "CUSTOMER_REQUEST"}, key=uuid.uuid4(), json_body=True)[0], 409)

    def test_T12_T13_T14_review_races_and_balance_recheck(self):
        status, held = transfer(self.mina, self.a, self.b, "500.00")
        self.assertEqual(status, 202, held)
        self.assertEqual(balance(self.a), "1000.00")
        alex = browser("alex")
        path = f"/api/v1/transfers/{held['id']}/decisions"
        results = race([lambda: self.sam.call(path, "POST", {"decision": "APPROVE", "reasonCode": "REVIEW_ACCEPTED", "confirmedAmount": "500.00"}, key=uuid.uuid4(), json_body=True),
                        lambda: alex.call(path, "POST", {"decision": "REJECT", "reasonCode": "REVIEW_DECLINED", "confirmedAmount": "500.00"}, key=uuid.uuid4(), json_body=True)])
        self.assertEqual(sorted(r[0] for r in results), [200, 409], results)
        source = account("600.00")
        _, held = transfer(self.mina, source, self.b, "500.00")
        self.assertEqual(transfer(self.mina, source, self.b, "200.00")[0], 201)
        self.assertEqual(self.sam.call(f"/api/v1/transfers/{held['id']}/decisions", "POST", {"decision": "APPROVE", "reasonCode": "REVIEW_ACCEPTED", "confirmedAmount": "500.00"}, key=uuid.uuid4(), json_body=True)[0], 409)
        self.assertEqual(self.sam.call(f"/api/v1/transfers/{held['id']}")[1]["status"], "PENDING_REVIEW")

    def test_T17_application_role_rejects_invalid_history(self):
        for statement in ["UPDATE entries SET signed_amount=1", "DELETE FROM journal_batches", "UPDATE audit_events SET action='CHANGED'",
                          f"UPDATE accounts SET balance=9999 WHERE id='{self.a}'",
                          f"INSERT INTO journal_batches(id,reference,type,booked_at) VALUES('{uuid.uuid4()}','EMPTY','OPENING',now())"]:
            self.assertNotEqual(sql(statement, app=True, check=False).returncode, 0, statement)
        batch = uuid.uuid4()
        self.assertNotEqual(sql(f"""BEGIN; INSERT INTO journal_batches(id,reference,type,booked_at) VALUES('{batch}','BAD-{batch}','OPENING',now());
            INSERT INTO entries VALUES('{uuid.uuid4()}','{batch}','{self.a}',1,'EUR',now()),('{uuid.uuid4()}','{batch}','{self.b}',2,'EUR',now());
            UPDATE journal_batches SET closed=true WHERE id='{batch}'; COMMIT;""", app=True, check=False).returncode, 0)


    def test_review_terminal_orderings_and_repeat_races(self):
        alex = browser("alex")
        for winning in ["APPROVE", "REJECT"]:
            source = account("600.00")
            _, held = transfer(self.mina, source, self.b, "500.00")
            path = f"/api/v1/transfers/{held['id']}/decisions"
            body = {"decision": winning, "reasonCode": "CUSTOMER_REQUEST", "confirmedAmount": "500.00"}
            self.assertEqual(self.sam.call(path, "POST", body, key=uuid.uuid4(), json_body=True)[0], 200)
            body["decision"] = "REJECT" if winning == "APPROVE" else "APPROVE"
            self.assertEqual(alex.call(path, "POST", body, key=uuid.uuid4(), json_body=True)[0], 409)
            self.assertEqual(balance(source), "100.00" if winning == "APPROVE" else "600.00")
        for _ in range(3):
            source = account("600.00")
            _, held = transfer(self.mina, source, self.b, "500.00")
            path = f"/api/v1/transfers/{held['id']}/decisions"
            results = race([lambda: self.sam.call(path, "POST", {"decision": "APPROVE", "reasonCode": "REVIEW_ACCEPTED", "confirmedAmount": "500.00"}, key=uuid.uuid4(), json_body=True),
                            lambda: alex.call(path, "POST", {"decision": "REJECT", "reasonCode": "REVIEW_DECLINED", "confirmedAmount": "500.00"}, key=uuid.uuid4(), json_body=True)])
            self.assertEqual(sorted(result[0] for result in results), [200, 409], results)

    def test_locked_account_times_out_then_same_key_recovers(self):
        import time
        env = os.environ.copy()
        name = 'finledger_lock_' + uuid.uuid4().hex
        env['PGAPPNAME'] = name
        statement = f"BEGIN; SELECT id FROM accounts WHERE id='{self.a}' FOR UPDATE; SELECT pg_sleep(20); ROLLBACK;"
        process = subprocess.Popen([os.path.join(env['POSTGRES_BIN'], 'psql.exe'), '-X', '-v', 'ON_ERROR_STOP=1', '-c', statement],
                                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env)
        key = uuid.uuid4()
        try:
            deadline = time.monotonic() + 10
            while sql(f"SELECT count(*) FROM pg_stat_activity WHERE application_name='{name}' AND wait_event='PgSleep'").stdout.strip() != '1':
                if time.monotonic() > deadline:
                    self.fail('Lock holder did not become ready')
                time.sleep(.05)
            started = time.monotonic()
            status, result = transfer(self.mina, self.a, self.b, key=key)
            self.assertEqual(status, 503, result)
            self.assertLess(time.monotonic() - started, 10)
            self.assertEqual(balance(self.a), '1000.00')
        finally:
            sql(f"SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE application_name='{name}'")
            process.wait(timeout=5)
        self.assertEqual(transfer(self.mina, self.a, self.b, key=key)[0], 201)
        self.assertEqual(balance(self.a), '925.00')

    def test_transfer_history_filters_cursor_and_ownership(self):
        from datetime import datetime, timezone
        from urllib.parse import quote
        ids = []
        for _ in range(5):
            status, item = transfer(self.mina, self.a, self.b, '1.00')
            self.assertEqual(status, 201)
            ids.append(item['id'])
        status, held = transfer(self.mina, self.a, self.b, '500.00')
        self.assertEqual(status, 202)
        today = datetime.now(timezone.utc).date()
        route = f'/api/v1/transfers?status=PENDING_REVIEW&from={today}&to={today}'
        status, items = self.mina.call(route)
        self.assertEqual(status, 200)
        self.assertIn(held['id'], [item['id'] for item in items])
        self.assertTrue(all(item['status'] == 'PENDING_REVIEW' for item in items))
        self.assertNotIn(held['id'], [item['id'] for item in browser('leo').call(route)[1]])
        seen, cursor = [], ''
        for _ in range(100):
            query = '&cursor=' + quote(cursor) if cursor else ''
            status, items = self.mina.call('/api/v1/transfers?status=POSTED&limit=3' + query)
            self.assertEqual(status, 200)
            seen.extend(item['id'] for item in items)
            if len(items) < 3:
                break
            cursor = items[-1]['createdAt'] + '~' + items[-1]['id']
        self.assertEqual(len(seen), len(set(seen)))
        self.assertTrue(set(ids).issubset(seen))
        for query in ['status=INVALID', 'cursor=bad', 'from=bad', 'from=2026-12-02&to=2026-12-01']:
            self.assertEqual(self.mina.call('/api/v1/transfers?' + query)[0], 400)

    def test_activity_dates_receipts_and_access(self):
        from datetime import datetime, timezone, timedelta
        status, receipt = transfer(self.mina, self.a, self.b, "1.00")
        self.assertEqual(status, 201)
        today = datetime.now(timezone.utc).date()
        route = f"/api/v1/accounts/{self.a}/entries"
        status, page = self.mina.call(f"{route}?from={today}&to={today}")
        self.assertEqual(status, 200)
        self.assertIn(receipt['id'], [row['transferId'] for row in page['items']])
        tomorrow = today + timedelta(days=1)
        self.assertEqual(self.mina.call(f"{route}?from={tomorrow}&to={tomorrow}")[1]['items'], [])
        for query in ['from=invalid', 'to=2026-02-30', 'from=2026-02-02&to=2026-02-01']:
            self.assertEqual(self.mina.call(f"{route}?{query}")[0], 400)
        self.assertEqual(browser('leo').call(f"{route}?from={today}")[0], 404)

    def test_activity_cursor_has_no_duplicates_or_gaps(self):
        import urllib.parse
        for _ in range(7):
            self.assertEqual(transfer(self.mina, self.a, self.b, "1.00")[0], 201)
        ids = []
        cursor = ""
        for _ in range(5):
            query = "&cursor=" + urllib.parse.quote(cursor) if cursor else ""
            status, page = self.mina.call(f"/api/v1/accounts/{self.a}/entries?limit=3{query}")
            self.assertEqual(status, 200)
            ids.extend(row["id"] for row in page["items"])
            cursor = page["nextCursor"]
            if not cursor:
                break
        self.assertEqual(len(ids), 8)
        self.assertEqual(len(set(ids)), 8)


if __name__ == "__main__":
    unittest.main(verbosity=2)
