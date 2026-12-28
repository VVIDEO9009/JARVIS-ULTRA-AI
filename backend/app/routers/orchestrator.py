from fastapi import APIRouter
from pydantic import BaseModel
router = APIRouter(tags=["orchestration"])
class RunRequest(BaseModel):
    goal: str
    allowed_tools: list[str] = []
    require_confirmation: bool = True
@router.post("/orchestrator/draft")
def draft(req: RunRequest):
    return {
        "goal": req.goal,
        "selected_tools": req.allowed_tools,
        "status": "draft_only",
        "approval_required": req.require_confirmation,
        "safety": "No external action is executed by this endpoint."
    }
