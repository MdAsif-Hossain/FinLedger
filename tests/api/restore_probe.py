import os
import pathlib
import subprocess
import sys

from test_transfers import sql

folder = pathlib.Path(sys.argv[1])
def run(binary, *args):
    subprocess.run([str(pathlib.Path(os.environ["POSTGRES_BIN"]) / (binary + ".exe")), *args], check=True, capture_output=True, timeout=60)

run("pg_dump", "-Fc", "-f", str(folder / "database.dump"), "finledger")
run("createdb", "finledger_restore")
run("pg_restore", "--single-transaction", "-d", "finledger_restore", str(folder / "database.dump"))
original = sql("SELECT count(*),sum(signed_amount) FROM entries").stdout
os.environ["PGDATABASE"] = "finledger_restore"
try:
    assert original == sql("SELECT count(*),sum(signed_amount) FROM entries").stdout
    assert sql("SELECT count(*) FROM accounts a WHERE balance<>(SELECT coalesce(sum(signed_amount),0) FROM entries WHERE account_id=a.id)").stdout.strip() == "0"
    print("PASS restore: separate database has matching journal count/sum and reconstructed balances")
finally:
    os.environ["PGDATABASE"] = "finledger"
