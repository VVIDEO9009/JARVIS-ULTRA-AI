from fastapi import APIRouter
from pydantic import BaseModel, Field
import httpx
import os

router = APIRouter(tags=["chat"])


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=8000)
    user_id: str = Field(default="local-user", min_length=1, max_length=128)


@router.post("/chat")
async def chat(req: ChatRequest):
    """Free-first chat endpoint. No provider is contacted unless explicitly enabled."""
    provider = os.getenv("AI_PROVIDER", "disabled").strip().lower()

    if provider == "disabled":
        return {
            "reply": "JARVIS का AI अभी बंद है। Free local AI के लिए backend पर Ollama चालू करके AI_PROVIDER=ollama सेट करें। कोई paid API उपयोग नहीं हुई।",
            "provider": "disabled",
            "paid_usage": False,
        }

    if provider != "ollama":
        return {
            "reply": "यह AI provider समर्थित नहीं है। फिलहाल केवल disabled या local Ollama mode उपलब्ध है।",
            "provider": "unsupported",
            "paid_usage": False,
        }

    base_url = os.getenv("OLLAMA_BASE_URL", "http://127.0.0.1:11434").rstrip("/")
    model = os.getenv("OLLAMA_MODEL", "").strip()
    if not model:
        return {
            "reply": "Ollama model सेट नहीं है। Backend में OLLAMA_MODEL भरें।",
            "provider": "ollama",
            "paid_usage": False,
        }

    payload = {
        "model": model,
        "messages": [{"role": "user", "content": req.message}],
        "stream": False,
    }

    try:
        async with httpx.AsyncClient(timeout=httpx.Timeout(90.0, connect=5.0)) as client:
            response = await client.post(f"{base_url}/api/chat", json=payload)
            response.raise_for_status()
            data = response.json()
        reply = data.get("message", {}).get("content", "").strip()
        if not reply:
            raise ValueError("Ollama returned an empty response")
        return {
            "reply": reply,
            "provider": "ollama",
            "model": model,
            "paid_usage": False,
        }
    except (httpx.HTTPError, ValueError, KeyError):
        return {
            "reply": "Local AI server से जवाब नहीं मिला। Backend पर Ollama चालू है और चुना हुआ model डाउनलोड है, यह जाँचें।",
            "provider": "ollama",
            "paid_usage": False,
            "error": "local_model_unavailable",
        }
