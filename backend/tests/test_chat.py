import os
import unittest
from unittest.mock import patch

from fastapi.testclient import TestClient

from app.main import app, RATE_LIMITS, allow_request, RequestBodyLimitMiddleware
from app.routers.chat import ChatRequest, chat


class FakeResponse:
    def raise_for_status(self):
        return None

    def json(self):
        return {"message": {"content": "Namaste, JARVIS ready hai."}}


class FakeAsyncClient:
    def __init__(self, *args, **kwargs):
        self.request_url = None
        self.request_payload = None

    async def __aenter__(self):
        return self

    async def __aexit__(self, exc_type, exc, tb):
        return False

    async def post(self, url, json):
        self.request_url = url
        self.request_payload = json
        return FakeResponse()


class ChatEndpointTests(unittest.IsolatedAsyncioTestCase):
    async def test_provider_disabled_by_default(self):
        with patch.dict("os.environ", {}, clear=True):
            result = await chat(ChatRequest(message="Hello"))
        self.assertEqual(result["provider"], "disabled")
        self.assertIs(result["paid_usage"], False)

    async def test_unknown_provider_is_rejected(self):
        with patch.dict("os.environ", {"AI_PROVIDER": "unknown"}, clear=True):
            result = await chat(ChatRequest(message="Hello"))
        self.assertEqual(result["provider"], "unsupported")
        self.assertIs(result["paid_usage"], False)

    async def test_ollama_requires_model_name(self):
        env = {"AI_PROVIDER": "ollama", "OLLAMA_MODEL": ""}
        with patch.dict("os.environ", env, clear=True):
            result = await chat(ChatRequest(message="Hello"))
        self.assertEqual(result["provider"], "ollama")
        self.assertIn("model", result["reply"].lower())

    async def test_ollama_success_uses_local_chat_endpoint(self):
        env = {
            "AI_PROVIDER": "ollama",
            "OLLAMA_BASE_URL": "http://127.0.0.1:11434",
            "OLLAMA_MODEL": "test-model",
        }
        with patch.dict("os.environ", env, clear=True):
            with patch("app.routers.chat.httpx.AsyncClient", FakeAsyncClient):
                result = await chat(ChatRequest(message="Namaste"))
        self.assertEqual(result["reply"], "Namaste, JARVIS ready hai.")
        self.assertEqual(result["provider"], "ollama")
        self.assertIs(result["paid_usage"], False)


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
            allowed = self.client.get(
                "/api/health",
                headers={"X-Jarvis-Key": "test-secret-key"},
            )
        self.assertEqual(denied.status_code, 401)
        self.assertEqual(allowed.status_code, 200)
        self.assertEqual(allowed.headers.get("X-Content-Type-Options"), "nosniff")
        self.assertEqual(allowed.headers.get("Cache-Control"), "no-store")

    def test_per_device_token_maps_to_server_side_identity(self):
        env = {
            "APP_ENV": "production",
            "JARVIS_DEVICE_TOKENS": '{"device-secret-1":"owner-device-1"}',
        }
        with patch.dict(os.environ, env, clear=True):
            denied = self.client.get("/api/memory/owner-device-1")
            allowed = self.client.get(
                "/api/memory/owner-device-1",
                headers={"X-Jarvis-Key": "device-secret-1"},
            )
            spoofed = self.client.get(
                "/api/memory/another-user",
                headers={"X-Jarvis-Key": "device-secret-1"},
            )
        self.assertEqual(denied.status_code, 401)
        self.assertEqual(allowed.status_code, 200)
        self.assertEqual(spoofed.status_code, 403)

    def test_client_cannot_read_another_users_reminders(self):
        env = {
            "APP_ENV": "production",
            "JARVIS_DEVICE_TOKENS": '{"device-secret-1":"owner-device-1"}',
        }
        with patch.dict(os.environ, env, clear=True):
            response = self.client.get(
                "/api/reminders/victim",
                headers={"X-Jarvis-Key": "device-secret-1"},
            )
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
            response = self.client.post(
                "/api/chat",
                headers={
                    "X-Jarvis-Key": "test-secret-key",
                    "Content-Length": str(33 * 1024 * 1024),
                },
            )
        self.assertEqual(response.status_code, 413)


class StreamedRequestBodyLimitTests(unittest.IsolatedAsyncioTestCase):
    async def test_chunked_body_without_content_length_is_rejected(self):
        async def downstream(scope, receive, send):
            await receive()
            await receive()
            await send({
                "type": "http.response.start",
                "status": 200,
                "headers": [],
            })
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

        await middleware(
            {"type": "http", "method": "POST", "path": "/api/chat"},
            receive,
            send,
        )
        self.assertEqual(sent[0]["status"], 413)
        self.assertIn(b"Request body too large", sent[1]["body"])


if __name__ == "__main__":
    unittest.main()
