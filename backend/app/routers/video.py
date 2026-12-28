from fastapi import APIRouter, UploadFile, File, HTTPException

router = APIRouter(tags=["video"])
MAX_VIDEO_BYTES = 30 * 1024 * 1024


@router.post("/video/inspect")
async def inspect_video(file: UploadFile = File(...)):
    raw = await file.read(MAX_VIDEO_BYTES + 1)
    if len(raw) > MAX_VIDEO_BYTES:
        raise HTTPException(413, "Video too large; maximum is 30 MB")
    if not raw:
        raise HTTPException(400, "Empty video")
    return {
        "accepted": True,
        "filename": "uploaded-video",
        "bytes": len(raw),
        "status": "pipeline_required",
        "message": "Video upload accepted. Frame extraction and a vision model must be configured before analysis.",
    }
