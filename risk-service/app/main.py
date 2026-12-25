"""Private deterministic risk service. No database or external API access."""
from fastapi import FastAPI

app = FastAPI(title="FinLedger risk", version="0.1.0", docs_url=None, redoc_url=None)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "UP"}
