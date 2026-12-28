import os
import unittest
from unittest.mock import patch

from fastapi.testclient import TestClient

from app.main import app


class FakeResponse:
    def raise_for_status(self):
        return None

    def json(self):
        return {"candidates": [{"content": {"parts": [{"text": "फोटो में एक पेड़ दिखाई दे रहा है।"}]}}]}


class FakeAsyncClient:
    last_payload = None
    last_headers = None

    def __init__(self, *args, **kwargs):
        pass

    async def __aenter__(self):
        return self

    async def __aexit__(self, exc_type, exc, tb):
        return False

    async def post(self, url, json, headers=None):
        self.__class__.last_payload = json
        self.__class__.last_headers = headers or {}
        return FakeResponse()


class VisionEndpointTests(unittest.TestCase):
    def setUp(self):
        self.client = TestClient(app)
        self.png = b"\x89PNG\r\n\x1a\n" + b"fake-image-data"

    def test_provider_disabled_does_not_call_external_ai(self):
        with patch.dict(os.environ, {"AI_PROVIDER": "disabled"}, clear=True):
            response = self.client.post(
                "/api/vision/analyze",
                files={"file": ("test.png", self.png, "application/octet-stream")},
            )
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "provider_disabled")
        self.assertEqual(response.json()["billing"], "not_called")

    def test_rejects_non_image_file(self):
        with patch.dict(os.environ, {"AI_PROVIDER": "disabled"}, clear=True):
            response = self.client.post(
                "/api/vision/analyze",
                files={"file": ("bad.txt", b"not an image", "text/plain")},
            )
        self.assertEqual(response.status_code, 415)

    def test_gemini_success_sends_image_and_prompt_using_server_key(self):
        env = {
            "AI_PROVIDER": "gemini",
            "GEMINI_API_KEY": "test-secret",
            "GEMINI_MODEL": "gemini-3.8-flash",
        }
        with patch.dict(os.environ, env, clear=True):
            with patch("app.routers.vision.httpx.AsyncClient", FakeAsyncClient):
                response = self.client.post(
                    "/api/vision/analyze",
                    data={"prompt": "इस फोटो में क्या है?"},
                    files={"file": ("test.png", self.png, "application/octet-stream")},
                )
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "analyzed")
        self.assertIn("पेड़", response.json()["analysis"])
        self.assertEqual(FakeAsyncClient.last_headers["x-goog-api-key"], "test-secret")
        parts = FakeAsyncClient.last_payload["contents"][0]["parts"]
        self.assertEqual(parts[0]["text"], "इस फोटो में क्या है?")
        self.assertEqual(parts[1]["inline_data"]["mime_type"], "image/png")
        self.assertNotIn("test-secret", str(FakeAsyncClient.last_payload))

    def test_rejects_oversized_prompt(self):
        with patch.dict(os.environ, {"AI_PROVIDER": "disabled"}, clear=True):
            response = self.client.post(
                "/api/vision/analyze",
                data={"prompt": "x" * 1201},
                files={"file": ("test.png", self.png, "application/octet-stream")},
            )
        self.assertEqual(response.status_code, 422)


if __name__ == "__main__":
    unittest.main()
