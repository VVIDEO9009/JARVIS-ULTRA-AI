import base64
import os
import re

import httpx
from fastapi import APIRouter, File, Form, HTTPException, UploadFile

router = APIRouter(tags=["vision"])
MAX_IMAGE_BYTES = 12 * 1024 * 1024
MAX_PROMPT_CHARS = 1200


def detect_image_mime(raw: bytes) -> str:
    if raw.startswith(b"\xff\xd8\xff"):
        return "image/jpeg"
    if raw.startswith(b"\x89PNG\r\n\x1a\n"):
        return "image/png"
    if len(raw) >= 12 and raw[:4] == b"RIFF" and raw[8:12] == b"WEBP":
        return "image/webp"
    raise HTTPException(415, "Unsupported or invalid image. Use JPEG, PNG, or WebP.")


def _gemini_text(data: dict) -> str:
    candidates = data.get("candidates") or []
    if not candidates:
        return ""
    parts = candidates[0].get("content", {}).get("parts", [])
    return "\n".join(
        part.get("text", "").strip()
        for part in parts
        if isinstance(part, dict) and isinstance(part.get("text"), str)
    ).strip()


@router.post("/vision/analyze")
async def analyze_image(
    file: UploadFile = File(...),
    prompt: str = Form(default=""),
):
    raw = await file.read(MAX_IMAGE_BYTES + 1)
    if len(raw) > MAX_IMAGE_BYTES:
        raise HTTPException(413, "Image too large; maximum is 12 MB")
    if not raw:
        raise HTTPException(400, "Empty image")

    mime_type = detect_image_mime(raw)
    question = prompt.strip()
    if len(question) > MAX_PROMPT_CHARS:
        raise HTTPException(422, "Image question is too long; maximum is 1200 characters")

    # No image is sent to an AI provider unless the owner explicitly configures
    # AI_PROVIDER=gemini and a server-side Gemini key.
    provider = os.getenv("AI_PROVIDER", "disabled").strip().lower()
    if provider == "disabled":
        return {
            "status": "provider_disabled",
            "analysis": "",
            "message": "फोटो सुरक्षित रूप से प्राप्त हुई, लेकिन वास्तविक AI विश्लेषण के लिए backend में Gemini Vision provider को स्पष्ट रूप से configure करना होगा। कोई AI provider call नहीं किया गया।",
            "provider": "disabled",
            "billing": "not_called",
        }
    if provider != "gemini":
        return {
            "status": "provider_unsupported",
            "analysis": "",
            "message": "Image analysis के लिए अभी केवल Gemini Vision provider समर्थित है।",
            "provider": provider,
            "billing": "not_called",
        }

    api_key = os.getenv("GEMINI_API_KEY", "").strip()
    model = os.getenv("GEMINI_VISION_MODEL", os.getenv("GEMINI_MODEL", "gemini-3.8-flash")).strip()
    if not api_key:
        return {
            "status": "key_missing",
            "analysis": "",
            "message": "Gemini API key backend में configure नहीं है।",
            "provider": "gemini",
            "billing": "not_called",
        }
    if not re.fullmatch(r"[A-Za-z0-9._-]{1,100}", model):
        raise HTTPException(503, "Configured vision model name is invalid")

    task = question or (
        "इस तस्वीर का ध्यानपूर्वक विश्लेषण करें। जो साफ दिखाई देता है उसका वर्णन करें, "
        "मुख्य वस्तुओं/दृश्यों की पहचान करें, पढ़ने योग्य टेक्स्ट लिखें और अनिश्चित बातों को "
        "अनुमान के रूप में स्पष्ट करें। किसी व्यक्ति की पहचान या संवेदनशील गुणों का अनुमान न लगाएँ। "
        "उत्तर हिंदी में दें।"
    )
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
    payload = {
        "contents": [{
            "role": "user",
            "parts": [
                {"text": task},
                {"inline_data": {
                    "mime_type": mime_type,
                    "data": base64.b64encode(raw).decode("ascii"),
                }},
            ],
        }],
        "generationConfig": {"temperature": 0.3, "maxOutputTokens": 1400},
    }

    try:
        async with httpx.AsyncClient(timeout=httpx.Timeout(75.0, connect=8.0)) as client:
            response = await client.post(
                url, json=payload, headers={"x-goog-api-key": api_key}
            )
            response.raise_for_status()
            data = response.json()
        analysis = _gemini_text(data)
        if not analysis:
            raise ValueError("empty vision response")
        return {
            "status": "analyzed",
            "analysis": analysis,
            "message": "तस्वीर का AI विश्लेषण पूरा हुआ।",
            "provider": "gemini",
            "model": model,
            "billing": "depends_on_Google_AI_Studio_project_tier_and_quota",
        }
    except httpx.HTTPStatusError as exc:
        status = exc.response.status_code
        if status == 429:
            message, error = "Gemini की quota/rate limit पूरी है। बाद में फिर कोशिश करें।", "quota_or_rate_limit"
        elif status in (401, 403):
            message, error = "Gemini key या project की अनुमति मान्य नहीं है। Free-tier eligibility और billing settings जाँचें।", "key_or_project_not_authorized"
        else:
            message, error = "Gemini Vision सेवा से अभी जवाब नहीं मिला।", "provider_http_error"
        return {
            "status": "provider_error", "analysis": "", "message": message,
            "provider": "gemini", "error": error,
            "billing": "provider_account_tier_not_verified",
        }
    except (httpx.HTTPError, ValueError, KeyError, TypeError):
        return {
            "status": "provider_error", "analysis": "",
            "message": "Gemini Vision से सुरक्षित रूप से जवाब नहीं मिल पाया। बाद में फिर कोशिश करें।",
            "provider": "gemini", "error": "provider_unavailable",
            "billing": "provider_account_tier_not_verified",
        }
