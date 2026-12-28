from fastapi import APIRouter
from pydantic import BaseModel
router = APIRouter(tags=["agents"])
class PlanRequest(BaseModel):
    goal: str
@router.post("/agents/plan")
def plan(req: PlanRequest):
    # Deterministic safe planner scaffold. Execution is intentionally not autonomous yet.
    steps = [
        {"step": 1, "task": "उद्देश्य और सीमाएँ स्पष्ट करें", "requires_confirmation": False},
        {"step": 2, "task": "उपलब्ध जानकारी और संसाधन जाँचें", "requires_confirmation": False},
        {"step": 3, "task": "योजना और जोखिम दिखाएँ", "requires_confirmation": False},
        {"step": 4, "task": "बाहरी कार्रवाई से पहले उपयोगकर्ता की अनुमति लें", "requires_confirmation": True}
    ]
    return {"goal": req.goal, "plan": steps, "execution": "not_started"}
