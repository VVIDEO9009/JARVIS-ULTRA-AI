from fastapi import APIRouter, HTTPException, Request
from pydantic import BaseModel, Field
from pathlib import Path
from datetime import datetime
import json
import os
import tempfile
import threading

router = APIRouter(tags=["reminders"])
DB_LOCK = threading.RLock()
DB = Path(__file__).resolve().parents[2] / "data" / "reminders.json"
DB.parent.mkdir(parents=True, exist_ok=True)


class Reminder(BaseModel):
    # user_id is accepted only for backward compatibility and is never trusted.
    user_id: str | None = None
    title: str = Field(min_length=1, max_length=300)
    due_at: str = Field(min_length=1, max_length=80)


def load():
    with DB_LOCK:
        if not DB.exists():
            return []
        try:
            rows = json.loads(DB.read_text(encoding="utf-8"))
            return rows if isinstance(rows, list) else []
        except (OSError, json.JSONDecodeError):
            raise HTTPException(status_code=500, detail="Reminder storage is unavailable.")


def save(rows):
    with DB_LOCK:
        DB.parent.mkdir(parents=True, exist_ok=True)
        fd, temp_name = tempfile.mkstemp(prefix="reminders-", suffix=".tmp", dir=str(DB.parent))
        try:
            with os.fdopen(fd, "w", encoding="utf-8") as handle:
                json.dump(rows, handle, ensure_ascii=False, indent=2)
                handle.flush()
                os.fsync(handle.fileno())
            os.replace(temp_name, DB)
        finally:
            if os.path.exists(temp_name):
                os.unlink(temp_name)


@router.post("/reminders")
def add_reminder(item: Reminder, request: Request):
    user_id = getattr(request.state, "user_id", None)
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required.")
    with DB_LOCK:
        rows = load()
        user_rows = [row for row in rows if row.get("user_id") == user_id]
        if len(user_rows) >= 1000:
            raise HTTPException(status_code=409, detail="Reminder limit reached.")
        row = {
            "user_id": user_id,
            "title": item.title,
            "due_at": item.due_at,
            "status": "saved_not_scheduled",
        }
        rows.append(row)
        save(rows)
    return {
        "saved": True,
        "reminder": {"title": row["title"], "due_at": row["due_at"], "status": row["status"]},
        "note": "This backend stores reminders; Android notification scheduling is a separate permissioned integration.",
    }


@router.get("/reminders/{user_id}")
def list_reminders(user_id: str, request: Request):
    authenticated_user = getattr(request.state, "user_id", None)
    if not authenticated_user or user_id != authenticated_user:
        raise HTTPException(status_code=403, detail="You cannot access another user's reminders.")
    items = [
        {"title": row["title"], "due_at": row["due_at"], "status": row["status"]}
        for row in load()
        if row.get("user_id") == authenticated_user
    ]
    return {"items": items}
