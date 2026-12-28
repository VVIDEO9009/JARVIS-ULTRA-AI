from fastapi import APIRouter, HTTPException
from pydantic import BaseModel
import httpx
router = APIRouter(tags=["search"])
class SearchRequest(BaseModel):
    query: str
@router.post("/search")
async def search(req: SearchRequest):
    # Public DuckDuckGo Instant Answer endpoint; results are not a full web index.
    try:
        async with httpx.AsyncClient(timeout=12) as client:
            r = await client.get("https://api.duckduckgo.com/",
                                 params={"q": req.query, "format": "json", "no_html": 1, "skip_disambig": 1})
            r.raise_for_status()
            data = r.json()
        return {"query": req.query, "abstract": data.get("AbstractText", ""),
                "source": data.get("AbstractSource", ""), "url": data.get("AbstractURL", ""),
                "related_topics": data.get("RelatedTopics", [])[:8],
                "note": "Instant Answer only; not exhaustive web search."}
    except Exception as exc:
        raise HTTPException(502, f"Search provider unavailable: {type(exc).__name__}")
