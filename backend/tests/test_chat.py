import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch

from fastapi.testclient import TestClient

from app.main import app, RATE_LIMITS, allow_request, RequestBodyLimitMiddleware
from app.routers.chat import ChatRequest, chat


class FakeResponse:
    def __init__(self, data):
        self.data = data

    def raise_for_status(self):
        return None

    def json(self):
        return self.data


class FakeAsyncClient:
    response_data = {"message": {"content": "Namaste, JARVIS ready hai."}}
    last_url = None
    last_payload = None
    last_headers = None

    def __init__(self, *args, **kwargs):
        pass

    async def __aenter__(self):
        return self

    async def __aexit__(self, exc_type, exc, tb):
        return False

    async def post(self, url, json, headers=None):
        self.__class__.last_url = url
        self.__class__.last_payload = json
        self.__class__.last_headers = headers or {}
        return FakeResponse(self.__class__.response_data)


class ChatEndpointTests(unittest.IsolatedAsyncioTestCase):
    @staticmethod
    def fake_request():
        return SimpleNamespace(state=SimpleNamespace(user_id="test-user"))
    async def test_provider_disabled_by_default(self):
        with patch.dict("os.environ", {}, clear=True):
            result = await chat(ChatRequest(message="Hello"), self.fake_request())
        self.assertEqual(result["provider"], "disabled")
        self.assertIs(result["paid_usage"], False)

    async def test_unknown_provider_is_rejected(self):
        with patch.dict("os.environ", {"AI_PROVIDER": "unknown"}, clear=True):
            result = await chat(ChatRequest(message="Hello"), self.fake_request())
        self.assertEqual(result["provider"], "unsupported")

    async def test_ollama_requires_model_name(self):
        with patch.dict("os.environ", {"AI_PROVIDER": "ollama", "OLLAMA_MODEL": ""}, clear=True):
            result = await chat(ChatRequest(message="Hello"), self.fake_request())
        self.assertEqual(result["provider"], "ollama")
        self.assertIn("model", result["reply"].lower())

    async def test_ollama_success(self):
        FakeAsyncClient.response_data = {"message": {"content": "Namaste, JARVIS ready hai."}}
        env = {"AI_PROVIDER": "ollama", "OLLAMA_BASE_URL": "http://127.0.0.1:11434",
               "OLLAMA_MODEL": "test-model"}
        with patch.dict("os.environ", env, clear=True):
            with patch("app.routers.chat.httpx.AsyncClient", FakeAsyncClient):
                result = await chat(ChatRequest(message="Namaste"), self.fake_request())
        self.assertEqual(result["reply"], "Namaste, JARVIS ready hai.")
        self.assertEqual(result["provider"], "ollama")

    async def test_gemini_requires_key_and_does_not_call_provider(self):
        with patch.dict("os.environ", {"AI_PROVIDER": "gemini", "GEMINI_API_KEY": ""}, clear=True):
            result = await chat(ChatRequest(message="Hello"), self.fake_request())
        self.assertEqual(result["billing"], "not_called")

    async def test_gemini_success_uses_server_side_key_header(self):
        FakeAsyncClient.response_data = {
            "candidates": [{"content": {"parts": [{"text": "Namaste from Gemini"}]}}]
        }
        env = {"AI_PROVIDER": "gemini", "GEMINI_API_KEY": "test-secret",
               "GEMINI_MODEL": "gemini-3.8-flash"}
        with patch.dict("os.environ", env, clear=True):
            with patch("app.routers.chat.httpx.AsyncClient", FakeAsyncClient):
                result = await chat(ChatRequest(message="Namaste"), self.fake_request())
        self.assertEqual(result["reply"], "Namaste from Gemini")
        self.assertEqual(result["provider"], "gemini")
        self.assertNotIn("test-secret", FakeAsyncClient.last_url)
        self.assertEqual(FakeAsyncClient.last_headers["x-goog-api-key"], "test-secret")

    async def test_gemini_invalid_model_is_rejected(self):
        env = {"AI_PROVIDER": "gemini", "GEMINI_API_KEY": "test-secret",
               "GEMINI_MODEL": "../unexpected"}
        with patch.dict("os.environ", env, clear=True):
            result = await chat(ChatRequest(message="Hello"), self.fake_request())
        self.assertEqual(result["billing"], "not_called")

    async def test_ollama_receives_only_authenticated_users_saved_memory(self):
        FakeAsyncClient.response_data = {"message": {"content": "Memory context used"}}
        env = {"AI_PROVIDER": "ollama", "OLLAMA_BASE_URL": "http://127.0.0.1:11434",
               "OLLAMA_MODEL": "test-model"}
        saved = {"test-user": [{"text": "My saved preference", "category": "preference"}],
                 "another-user": [{"text": "Private other user note", "category": "private"}]}
        with patch.dict("os.environ", env, clear=True):
            with patch("app.routers.chat.load_saved_memory", return_value=saved):
                with patch("app.routers.chat.httpx.AsyncClient", FakeAsyncClient):
                    await chat(ChatRequest(message="What do you remember?"), self.fake_request())
        system_message = FakeAsyncClient.last_payload["messages"][0]
        self.assertEqual(system_message["role"], "system")
        self.assertIn("My saved preference", system_message["content"])
        self.assertNotIn("Private other user note", system_message["content"])


class ApiSecurityTests(unittest.TestCase):
    def setUp(self):
        self.client = TestClient(app)

    def test_production_without_api_key_fails_closed(self):
        with patch.dict(os.environ, {"APP_ENV": "production"}, clear=True):
            response = self.client.get("/api/health")
        self.assertEqual(response.status_code, 503)

    def test_configured_api_key_is_required(self):
        env = {"APP_ENV": "production", "JARVIS_API_KEY": "test-secret-key"}
        with patch.dict(os.environ, env, clear=True):
            denied = self.client.get("/api/health")
            allowed = self.client.get("/api/health", headers={"X-Jarvis-Key": "test-secret-key"})
        self.assertEqual(denied.status_code, 401)
        self.assertEqual(allowed.status_code, 200)
        self.assertEqual(allowed.headers.get("X-Content-Type-Options"), "nosniff")
        self.assertEqual(allowed.headers.get("Cache-Control"), "no-store")

    def test_per_device_token_maps_to_server_side_identity(self):
        env = {"APP_ENV": "production",
               "JARVIS_DEVICE_TOKENS": '{"device-secret-1":"owner-device-1"}'}
        with patch.dict(os.environ, env, clear=True):
            denied = self.client.get("/api/memory/owner-device-1")
            allowed = self.client.get("/api/memory/owner-device-1",
                                      headers={"X-Jarvis-Key": "device-secret-1"})
            spoofed = self.client.get("/api/memory/another-user",
                                      headers={"X-Jarvis-Key": "device-secret-1"})
        self.assertEqual(denied.status_code, 401)
        self.assertEqual(allowed.status_code, 200)
        self.assertEqual(spoofed.status_code, 403)

    def test_client_cannot_read_another_users_reminders(self):
        env = {"APP_ENV": "production",
               "JARVIS_DEVICE_TOKENS": '{"device-secret-1":"owner-device-1"}'}
        with patch.dict(os.environ, env, clear=True):
            response = self.client.get("/api/reminders/victim",
                                       headers={"X-Jarvis-Key": "device-secret-1"})
        self.assertEqual(response.status_code, 403)

    def test_rate_limits_chat_more_strictly_than_general_api(self):
        RATE_LIMITS.clear()
        now = 1000.0
        for _ in range(20):
            self.assertTrue(allow_request("192.0.2.10", "/api/chat", now))
        self.assertFalse(allow_request("192.0.2.10", "/api/chat", now))
        for _ in range(120):
            self.assertTrue(allow_request("192.0.2.11", "/api/memory", now))
        self.assertFalse(allow_request("192.0.2.11", "/api/memory", now))

    def test_api_rejects_oversized_content_length(self):
        env = {"APP_ENV": "production", "JARVIS_API_KEY": "test-secret-key"}
        with patch.dict(os.environ, env, clear=True):
            response = self.client.post("/api/chat",
                headers={"X-Jarvis-Key": "test-secret-key",
                         "Content-Length": str(33 * 1024 * 1024)})
        self.assertEqual(response.status_code, 413)


class StreamedRequestBodyLimitTests(unittest.IsolatedAsyncioTestCase):
    async def test_chunked_body_without_content_length_is_rejected(self):
        async def downstream(scope, receive, send):
            await receive()
            await receive()
            await send({"type": "http.response.start", "status": 200, "headers": []})
            await send({"type": "http.response.body", "body": b"ok"})

        middleware = RequestBodyLimitMiddleware(downstream, max_body_bytes=4)
        chunks = [
            {"type": "http.request", "body": b"123", "more_body": True},
            {"type": "http.request", "body": b"456", "more_body": False},
        ]
        sent = []

        async def receive():
            return chunks.pop(0)

        async def send(message):
            sent.append(message)

        await middleware({"type": "http", "method": "POST", "path": "/api/chat"}, receive, send)
        self.assertEqual(sent[0]["status"], 413)
        self.assertIn(b"Request body too large", sent[1]["body"])


if __name__ == "__main__":
    unittest.main()
