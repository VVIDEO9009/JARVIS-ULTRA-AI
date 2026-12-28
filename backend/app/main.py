import hmac
import os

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

app = FastAPI(
    title="JARVIS ULTRA AI Backend",
    version="0.1.0",
    description="Modular, free-first personal AI backend. Paid providers are disabled by default.",
)


def configured_origins():
    raw = os.getenv("CORS_ALLOWED_ORIGINS", "http://localhost,http://127.0.0.1")
    return [origin.strip() for origin in raw.split(",") if origin.strip()]


app.add_middleware(
    CORSMiddleware,
    allow_origins=configured_origins(),
    allow_methods=["GET", "POST", "OPTIONS"],
    allow_headers=["Content-Type", "X-Jarvis-Key"],
)


@app.middleware("http")
async def protect_api(request: Request, call_next):
    if request.url.path.startswith("/api/"):
        api_key = os.getenv("JARVIS_API_KEY", "").strip()
        environment = os.getenv("APP_ENV", "development").strip().lower()

        if not api_key and environment == "production":
            return JSONResponse(
                status_code=503,
                content={"detail": "Backend security is not configured."},
            )

        if api_key:
            supplied_key = request.headers.get("X-Jarvis-Key", "")
            if not hmac.compare_digest(supplied_key, api_key):
                return JSONResponse(
                    status_code=401,
                    content={"detail": "Invalid or missing JARVIS API key."},
                )

    return await call_next(request)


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


@app.get("/")
def root():
    return {
        "name": "JARVIS ULTRA AI",
        "status": "backend-ready",
        "paid_ai": "disabled_by_default",
    }
