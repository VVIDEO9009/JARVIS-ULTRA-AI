from fastapi import APIRouter
from pydantic import BaseModel
import os
router = APIRouter(tags=["chat"])
class ChatRequest(BaseModel):
    message: str
    user_id: str = "local-user"
@router.post("/chat")
async def chat(req: ChatRequest):
    provider = os.getenv("AI_PROVIDER", "disabled").lower()
    if provider == "disabled" or not os.getenv("AI_API_KEY"):
        return {"reply": "Paid/remote AI provider अभी बंद है। Free-first mode सक्रिय है। आप local memory, search, documents और planning endpoints उपयोग कर सकते हैं।",
                "provider": "disabled", "paid_usage": False}
    # Provider adapters are intentionally not guessed; configure a compatible gateway later.
    return {"reply": "AI provider credentials मिले हैं, लेकिन कोई provider adapter configured नहीं है।",
            "provider": provider, "paid_usage": "not_called"}
