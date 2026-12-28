from fastapi import APIRouter, HTTPException, Request
from pydantic import BaseModel, Field
from pathlib import Path
import json
import os
import tempfile
import threading

router = APIRouter(tags=["memory"])
DB_LOCK = threading.RLock()
DB = Path(__file__).resolve().parents[2] / "data" / "memory.json"
DB.parent.mkdir(parents=True, exist_ok=True)


class MemoryItem(BaseModel):
    # user_id is accepted only for backward compatibility and is never trusted.
    user_id: str | None = None
    text: str = Field(min_length=1, max_length=10000)
    category: str = Field(default="general", max_length=64)


def load():
    with DB_LOCK:
        if not DB.exists():
            return {}
        try:
            data = json.loads(DB.read_text(encoding="utf-8"))
            return data if isinstance(data, dict) else {}
        except (OSError, json.JSONDecodeError):
            raise HTTPException(status_code=500, detail="Memory storage is unavailable.")


def save(data):
    with DB_LOCK:
        DB.parent.mkdir(parents=True, exist_ok=True)
        fd, temp_name = tempfile.mkstemp(prefix="memory-", suffix=".tmp", dir=str(DB.parent))
        try:
            with os.fdopen(fd, "w", encoding="utf-8") as handle:
                json.dump(data, handle, ensure_ascii=False, indent=2)
                handle.flush()
                os.fsync(handle.fileno())
            os.replace(temp_name, DB)
        finally:
            if os.path.exists(temp_name):
                os.unlink(temp_name)


@router.post("/memory")
def add_memory(item: MemoryItem, request: Request):
    user_id = getattr(request.state, "user_id", None)
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required.")
    with DB_LOCK:
        data = load()
        items = data.setdefault(user_id, [])
        if len(items) >= 5000:
            raise HTTPException(status_code=409, detail="Memory limit reached.")
        items.append({"text": item.text, "category": item.category})
        save(data)
    return {"saved": True}


@router.get("/memory/{user_id}")
def get_memory(user_id: str, request: Request):
    authenticated_user = getattr(request.state, "user_id", None)
    if not authenticated_user or user_id != authenticated_user:
        raise HTTPException(status_code=403, detail="You cannot access another user's memory.")
    with DB_LOCK:
        return {"items": load().get(authenticated_user, [])}
