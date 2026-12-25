"""Private deterministic risk service. No database or external API access."""
import os
import secrets
from typing import Annotated, Literal

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, ConfigDict, Field

app = FastAPI(title="FinLedger risk", version="0.1.0", docs_url=None, redoc_url=None)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "UP"}


class ScoreRequest(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    amountCents: Annotated[int, Field(ge=1, le=1_000_000)]
    currency: Literal["EUR"]
    recentOutgoingCount: Annotated[int, Field(ge=0, le=1_000_000)]


class ScoreResponse(BaseModel):
    score: int
    reasonCodes: list[str]
    ruleVersion: Literal["demo-v1"] = "demo-v1"


@app.post("/risk/score", response_model=ScoreResponse)
def score(request: ScoreRequest, authorization: Annotated[str | None, Header()] = None):
    token = os.environ.get("RISK_TOKEN", "")
    if len(token) < 32:
        raise HTTPException(503, "Risk authentication is not configured")
    if not secrets.compare_digest(authorization or "", "Bearer " + token):
        raise HTTPException(401, "Unauthorized")
    points = 0
    reasons = []
    if request.amountCents >= 50_000:
        points += 60
        reasons.append("LARGE_AMOUNT")
    if request.recentOutgoingCount >= 3:
        points += 40
        reasons.append("RECENT_VELOCITY")
    return ScoreResponse(score=min(points, 100), reasonCodes=reasons)
