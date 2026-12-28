from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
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

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)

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
