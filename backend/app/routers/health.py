from fastapi import APIRouter
router = APIRouter(tags=["system"])
@router.get("/health")
def health():
    return {"ok": True, "service": "jarvis-backend", "paid_provider_enabled": False}
