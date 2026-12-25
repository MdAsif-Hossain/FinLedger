import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "api"))
from test_transfers import account, sql  # noqa: E402

if sys.argv[1] == "seed":
    fixture = {"pairs": [[account("1000.00"), account("1000.00")] for _ in range(4)],
               "contention": [account("100.00"), account("1.00")]}
    pathlib.Path(sys.argv[2]).write_text(json.dumps(fixture), encoding="utf-8")
else:
    fixture = json.loads(pathlib.Path(sys.argv[2]).read_text())
    assert sql("SELECT count(*) FROM accounts a WHERE balance<>(SELECT coalesce(sum(signed_amount),0) FROM entries WHERE account_id=a.id)").stdout.strip() == "0"
    assert sql("SELECT coalesce(sum(signed_amount),0) FROM entries").stdout.strip() == "0.00"
    assert sql(f"SELECT balance FROM accounts WHERE id='{fixture['contention'][0]}'").stdout.strip() == "20.00"
    assert sql("SELECT count(*) FROM (SELECT resource_id FROM requests WHERE operation='TRANSFER' GROUP BY resource_id HAVING count(*)>1) d").stdout.strip() == "0"
    print("PASS load invariants: reconstructed balances, zero-sum journal, one contention winner, unique transfer outcomes")
