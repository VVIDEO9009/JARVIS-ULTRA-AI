from fastapi import APIRouter
from pydantic import BaseModel
from pathlib import Path
import json
router = APIRouter(tags=["reminders"])
DB = Path(__file__).resolve().parents[2] / "data" / "reminders.json"
DB.parent.mkdir(parents=True, exist_ok=True)
class Reminder(BaseModel):
    user_id: str
    title: str
    due_at: str
def load():
    return json.loads(DB.read_text()) if DB.exists() else []
@router.post("/reminders")
def add_reminder(item: Reminder):
    rows = load()
    row = item.model_dump()
    row["status"] = "saved_not_scheduled"
    rows.append(row)
    DB.write_text(json.dumps(rows, ensure_ascii=False, indent=2))
    return {"saved": True, "reminder": row,
            "note": "This backend stores reminders; Android notification scheduling is a separate permissioned integration."}
@router.get("/reminders/{user_id}")
def list_reminders(user_id: str):
    return {"items": [r for r in load() if r["user_id"] == user_id]}
