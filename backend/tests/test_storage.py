import tempfile
import unittest
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch

from fastapi import HTTPException

from app.routers import memory, reminders


def request_for(user_id):
    return SimpleNamespace(state=SimpleNamespace(user_id=user_id))


class MemoryStorageTests(unittest.TestCase):
    def test_memory_is_owner_scoped(self):
        with tempfile.TemporaryDirectory() as temp_dir:
            with patch.object(memory, "DB", Path(temp_dir) / "memory.json"):
                memory.add_memory(
                    memory.MemoryItem(text="Hindi replies", category="preference"),
                    request_for("owner-a"),
                )
                result = memory.get_memory("owner-a", request_for("owner-a"))
                self.assertEqual(result["items"][0]["text"], "Hindi replies")
                with self.assertRaises(HTTPException) as error:
                    memory.get_memory("owner-a", request_for("owner-b"))
                self.assertEqual(error.exception.status_code, 403)

    def test_concurrent_memory_writes_are_not_lost(self):
        with tempfile.TemporaryDirectory() as temp_dir:
            with patch.object(memory, "DB", Path(temp_dir) / "memory.json"):
                def write(index):
                    memory.add_memory(
                        memory.MemoryItem(text=f"note-{index}", category="test"),
                        request_for("owner-a"),
                    )

                with ThreadPoolExecutor(max_workers=8) as executor:
                    list(executor.map(write, range(32)))

                result = memory.get_memory("owner-a", request_for("owner-a"))
                self.assertEqual(len(result["items"]), 32)


class ReminderStorageTests(unittest.TestCase):
    def test_reminders_are_owner_scoped(self):
        with tempfile.TemporaryDirectory() as temp_dir:
            with patch.object(reminders, "DB", Path(temp_dir) / "reminders.json"):
                reminders.add_reminder(
                    reminders.Reminder(title="Test reminder", due_at="2027-01-01T10:00:00"),
                    request_for("owner-a"),
                )
                result = reminders.list_reminders("owner-a", request_for("owner-a"))
                self.assertEqual(len(result["items"]), 1)
                self.assertEqual(result["items"][0]["title"], "Test reminder")
                with self.assertRaises(HTTPException) as error:
                    reminders.list_reminders("owner-a", request_for("owner-b"))
                self.assertEqual(error.exception.status_code, 403)

    def test_concurrent_reminder_writes_are_not_lost(self):
        with tempfile.TemporaryDirectory() as temp_dir:
            with patch.object(reminders, "DB", Path(temp_dir) / "reminders.json"):
                def write(index):
                    reminders.add_reminder(
                        reminders.Reminder(
                            title=f"Reminder {index}",
                            due_at="2027-01-01T10:00:00",
                        ),
                        request_for("owner-a"),
                    )

                with ThreadPoolExecutor(max_workers=8) as executor:
                    list(executor.map(write, range(32)))

                result = reminders.list_reminders("owner-a", request_for("owner-a"))
                self.assertEqual(len(result["items"]), 32)


if __name__ == "__main__":
    unittest.main()
