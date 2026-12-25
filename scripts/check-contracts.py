"""Check the risk export and generate it only with an explicit --write flag."""
import json
import pathlib
import sys

root = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(root / "risk-service"))
from app.main import app  # noqa: E402

target = root / "contracts" / "risk.openapi.json"
rendered = json.dumps(app.openapi(), indent=2, sort_keys=True) + "\n"
if "--write" in sys.argv:
    target.write_text(rendered, encoding="utf-8")
else:
    if target.read_text(encoding="utf-8") != rendered:
        raise SystemExit("Risk OpenAPI drift: run scripts/check-contracts.py --write and review the diff")
    print("Risk OpenAPI export matches the actual service")
