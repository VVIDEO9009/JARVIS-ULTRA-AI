import hashlib
import hmac
import json
import os
import threading
import time

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from app.routers import (
    health,
    memory,
    agents,
    documents,
    search,
    chat,
    vision,
    video,
    reminders,
    orchestrator,
)

IS_PRODUCTION = os.getenv("APP_ENV", "development").strip().lower() == "production"
app = FastAPI(
    title="JARVIS ULTRA AI Backend",
    version="0.1.0",
    description="Free-first personal AI backend. Paid providers are disabled by default.",
    docs_url=None if IS_PRODUCTION else "/docs",
    redoc_url=None if IS_PRODUCTION else "/redoc",
    openapi_url=None if IS_PRODUCTION else "/openapi.json",
)

RATE_LIMITS = {}
RATE_LIMIT_LOCK = threading.Lock()
RATE_WINDOW_SECONDS = 60
GENERAL_REQUEST_LIMIT = 120
CHAT_REQUEST_LIMIT = 20
MAX_REQUEST_BYTES = 32 * 1024 * 1024


class RequestBodyTooLarge(Exception):
    pass


class RequestBodyLimitMiddleware:
    """Enforce a hard body limit even when Content-Length is absent or misleading."""

    def __init__(self, app, max_body_bytes: int):
        self.app = app
        self.max_body_bytes = max_body_bytes

    async def __call__(self, scope, receive, send):
        if scope.get("type") != "http":
            await self.app(scope, receive, send)
            return

        received_bytes = 0
        response_started = False

        async def limited_receive():
            nonlocal received_bytes
            message = await receive()
            if message.get("type") == "http.request":
                received_bytes += len(message.get("body", b""))
                if received_bytes > self.max_body_bytes:
                    raise RequestBodyTooLarge()
            return message

        async def tracked_send(message):
            nonlocal response_started
            if message.get("type") == "http.response.start":
                response_started = True
            await send(message)

        try:
            await self.app(scope, limited_receive, tracked_send)
        except RequestBodyTooLarge:
            if not response_started:
                body = b'{"detail":"Request body too large."}'
                await send({
                    "type": "http.response.start",
                    "status": 413,
                    "headers": [
                        (b"content-type", b"application/json"),
                        (b"content-length", str(len(body)).encode("ascii")),
                        (b"cache-control", b"no-store"),
                        (b"x-content-type-options", b"nosniff"),
                    ],
                })
                await send({"type": "http.response.body", "body": body})


def configured_origins():
    raw = os.getenv("CORS_ALLOWED_ORIGINS", "http://localhost,http://127.0.0.1")
    origins = [origin.strip() for origin in raw.split(",") if origin.strip()]
    if IS_PRODUCTION and ("*" in origins or not origins):
        raise RuntimeError("Production CORS must list explicit trusted origins; wildcard is forbidden.")
    return origins


app.add_middleware(
    CORSMiddleware,
    allow_origins=configured_origins(),
    allow_methods=["GET", "POST", "OPTIONS"],
    allow_headers=["Content-Type", "X-Jarvis-Key"],
    allow_credentials=False,
)


app.add_middleware(RequestBodyLimitMiddleware, max_body_bytes=MAX_REQUEST_BYTES)


def authenticate_device(supplied_key: str):
    """Return the configured device identity; never trust a client-supplied user_id."""
    raw_tokens = os.getenv("JARVIS_DEVICE_TOKENS", "").strip()
    if raw_tokens:
        try:
            token_map = json.loads(raw_tokens)
            if not isinstance(token_map, dict) or not token_map:
                return None
            supplied_digest = hashlib.sha256(supplied_key.encode("utf-8")).digest()
            for token, user_id in token_map.items():
                if not isinstance(token, str) or not isinstance(user_id, str):
                    continue
                expected_digest = hashlib.sha256(token.encode("utf-8")).digest()
                if hmac.compare_digest(supplied_digest, expected_digest):
                    return user_id
            return None
        except (json.JSONDecodeError, TypeError):
            return None

    # Compatibility mode for a single trusted owner/device.
    api_key = os.getenv("JARVIS_API_KEY", "").strip()
    if api_key and hmac.compare_digest(supplied_key, api_key):
        return "owner"
    return None


def allow_request(client_ip: str, path: str, now: float):
    limit = CHAT_REQUEST_LIMIT if path == "/api/chat" else GENERAL_REQUEST_LIMIT
    key = (client_ip, path if path == "/api/chat" else "general")
    with RATE_LIMIT_LOCK:
        timestamps = [stamp for stamp in RATE_LIMITS.get(key, []) if now - stamp < RATE_WINDOW_SECONDS]
        if len(timestamps) >= limit:
            RATE_LIMITS[key] = timestamps
            return False
        timestamps.append(now)
        RATE_LIMITS[key] = timestamps
        # Opportunistic cleanup prevents unbounded growth from old client IPs.
        if len(RATE_LIMITS) > 5000:
            for old_key, old_values in list(RATE_LIMITS.items()):
                if not old_values or now - old_values[-1] >= RATE_WINDOW_SECONDS:
                    RATE_LIMITS.pop(old_key, None)
        return True


@app.middleware("http")
async def security_middleware(request: Request, call_next):
    path = request.url.path
    if path.startswith("/api/"):
        if request.method not in {"GET", "POST", "OPTIONS"}:
            return JSONResponse(status_code=405, content={"detail": "Method not allowed."})

        content_length = request.headers.get("content-length")
        if content_length:
            try:
                if int(content_length) > MAX_REQUEST_BYTES:
                    return JSONResponse(status_code=413, content={"detail": "Request body too large."})
            except ValueError:
                return JSONResponse(status_code=400, content={"detail": "Invalid Content-Length."})

        api_key = os.getenv("JARVIS_API_KEY", "").strip()
        raw_device_tokens = os.getenv("JARVIS_DEVICE_TOKENS", "").strip()
        environment = os.getenv("APP_ENV", "development").strip().lower()
        supplied_key = request.headers.get("X-Jarvis-Key", "")
        user_id = authenticate_device(supplied_key) if supplied_key else None

        if environment == "production" and not api_key and not raw_device_tokens:
            response = JSONResponse(
                status_code=503,
                content={"detail": "Backend security is not configured."},
            )
            return add_security_headers(response, request, environment)

        if api_key or raw_device_tokens or environment == "production":
            if user_id is None:
                response = JSONResponse(
                    status_code=401,
                    content={"detail": "Invalid or missing JARVIS device token."},
                )
                return add_security_headers(response, request, environment)
            request.state.user_id = user_id
        else:
            request.state.user_id = "local-user"

        client_ip = request.client.host if request.client else "unknown"
        if not allow_request(client_ip, path, time.monotonic()):
            response = JSONResponse(
                status_code=429,
                content={"detail": "Too many requests. Please wait and try again."},
            )
            return add_security_headers(response, request, environment)

    response = await call_next(request)
    return add_security_headers(response, request, os.getenv("APP_ENV", "development").strip().lower())


def add_security_headers(response, request, environment):
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "no-referrer"
    response.headers["Permissions-Policy"] = "camera=(), microphone=(), geolocation=()"
    if request.url.path.startswith("/api/"):
        response.headers["Cache-Control"] = "no-store"
    if environment == "production":
        response.headers["Strict-Transport-Security"] = "max-age=31536000; includeSubDomains"
    return response


app.include_router(health.router, prefix="/api")
app.include_router(memory.router, prefix="/api")
app.include_router(agents.router, prefix="/api")
app.include_router(documents.router, prefix="/api")
app.include_router(search.router, prefix="/api")
app.include_router(chat.router, prefix="/api")
app.include_router(vision.router, prefix="/api")
app.include_router(video.router, prefix="/api")
app.include_router(reminders.router, prefix="/api")
app.include_router(orchestrator.router, prefix="/api")


@app.get("/healthz")
def deployment_health():
    # Public, minimal platform probe; no application data is exposed.
    return {"ok": True}


@app.get("/")
def root():
    return {
        "name": "JARVIS ULTRA AI",
        "status": "backend-ready",
        "paid_ai": "disabled_by_default",
    }
