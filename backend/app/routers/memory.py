from fastapi import APIRouter
from pydantic import BaseModel
from pathlib import Path
import json
router = APIRouter(tags=["memory"])
DB = Path(__file__).resolve().parents[2] / "data" / "memory.json"
DB.parent.mkdir(parents=True, exist_ok=True)
class MemoryItem(BaseModel):
    user_id: str
    text: str
    category: str = "general"
def load():
    return json.loads(DB.read_text()) if DB.exists() else {}
@router.post("/memory")
def add_memory(item: MemoryItem):
    data = load()
    data.setdefault(item.user_id, []).append({"text": item.text, "category": item.category})
    DB.write_text(json.dumps(data, ensure_ascii=False, indent=2))
    return {"saved": True}
@router.get("/memory/{user_id}")
def get_memory(user_id: str):
    return {"items": load().get(user_id, [])}
