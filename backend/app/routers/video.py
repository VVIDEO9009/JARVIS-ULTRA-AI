import base64
import os
import re

import httpx
from fastapi import APIRouter, File, Form, HTTPException, UploadFile

router = APIRouter(tags=["video"])
MAX_VIDEO_BYTES = 20 * 1024 * 1024
MAX_PROMPT_CHARS = 1200


def detect_video_mime(raw: bytes) -> str:
    # ISO Base Media files (MP4/MOV) contain an ftyp box at byte offset 4.
    if len(raw) >= 12 and raw[4:8] == b"ftyp":
        brand = raw[8:12]
        if brand in (b"qt  ",):
            return "video/quicktime"
        return "video/mp4"
    # WebM is an EBML container.
    if raw.startswith(b"\x1a\x45\xdf\xa3"):
        return "video/webm"
    raise HTTPException(415, "Unsupported or invalid video. Use MP4, MOV, or WebM.")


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


@router.post("/video/inspect")
async def inspect_video(
    file: UploadFile = File(...),
    prompt: str = Form(default=""),
):
    raw = await file.read(MAX_VIDEO_BYTES + 1)
    if len(raw) > MAX_VIDEO_BYTES:
        raise HTTPException(413, "Video too large; maximum is 20 MB")
    if not raw:
        raise HTTPException(400, "Empty video")

    mime_type = detect_video_mime(raw)
    question = prompt.strip()
    if len(question) > MAX_PROMPT_CHARS:
        raise HTTPException(422, "Video question is too long; maximum is 1200 characters")

    # No video is sent to an AI provider unless the owner explicitly configures
    # AI_PROVIDER=gemini and a server-side Gemini key.
    provider = os.getenv("AI_PROVIDER", "disabled").strip().lower()
    if provider == "disabled":
        return {
            "status": "provider_disabled",
            "analysis": "",
            "message": "वीडियो सुरक्षित रूप से प्राप्त हुई, लेकिन वास्तविक AI विश्लेषण के लिए backend में Gemini Video provider को स्पष्ट रूप से configure करना होगा। कोई AI provider call नहीं किया गया।",
            "provider": "disabled",
            "billing": "not_called",
        }
    if provider != "gemini":
        return {
            "status": "provider_unsupported",
            "analysis": "",
            "message": "Video analysis के लिए अभी केवल Gemini provider समर्थित है।",
            "provider": provider,
            "billing": "not_called",
        }

    api_key = os.getenv("GEMINI_API_KEY", "").strip()
    model = os.getenv("GEMINI_VIDEO_MODEL", os.getenv("GEMINI_MODEL", "gemini-3.8-flash")).strip()
    if not api_key:
        return {
            "status": "key_missing",
            "analysis": "",
            "message": "Gemini API key backend में configure नहीं है।",
            "provider": "gemini",
            "billing": "not_called",
        }
    if not re.fullmatch(r"[A-Za-z0-9._-]{1,100}", model):
        raise HTTPException(503, "Configured video model name is invalid")

    task = question or (
        "इस वीडियो का ध्यानपूर्वक विश्लेषण करें। घटनाओं और दृश्यों का क्रमवार सार दें, "
        "मुख्य वस्तुओं/गतिविधियों का वर्णन करें, सुनाई देने वाली स्पष्ट बातचीत या ध्वनि का "
        "सार दें यदि उपलब्ध हो, और समय-संबंधी संदर्भ दें। जो स्पष्ट नहीं है उसे अनुमान न बताएं। "
        "किसी व्यक्ति की पहचान या संवेदनशील गुणों का अनुमान न लगाएं। उत्तर हिंदी में दें।"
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
        "generationConfig": {"temperature": 0.3, "maxOutputTokens": 1800},
    }

    try:
        async with httpx.AsyncClient(timeout=httpx.Timeout(150.0, connect=10.0)) as client:
            response = await client.post(
                url, json=payload, headers={"x-goog-api-key": api_key}
            )
            response.raise_for_status()
            data = response.json()
        analysis = _gemini_text(data)
        if not analysis:
            raise ValueError("empty video response")
        return {
            "status": "analyzed",
            "analysis": analysis,
            "message": "वीडियो का AI विश्लेषण पूरा हुआ।",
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
            message, error = "Gemini Video सेवा से अभी जवाब नहीं मिला।", "provider_http_error"
        return {
            "status": "provider_error", "analysis": "", "message": message,
            "provider": "gemini", "error": error,
            "billing": "provider_account_tier_not_verified",
        }
    except (httpx.HTTPError, ValueError, KeyError, TypeError):
        return {
            "status": "provider_error", "analysis": "",
            "message": "Gemini Video से सुरक्षित रूप से जवाब नहीं मिल पाया। बाद में फिर कोशिश करें।",
            "provider": "gemini", "error": "provider_unavailable",
            "billing": "provider_account_tier_not_verified",
        }
