from fastapi import APIRouter, UploadFile, File, HTTPException

router = APIRouter(tags=["vision"])
MAX_IMAGE_BYTES = 12 * 1024 * 1024


@router.post("/vision/analyze")
async def analyze_image(file: UploadFile = File(...)):
    raw = await file.read(MAX_IMAGE_BYTES + 1)
    if len(raw) > MAX_IMAGE_BYTES:
        raise HTTPException(413, "Image too large; maximum is 12 MB")
    if not raw:
        raise HTTPException(400, "Empty image")
    return {
        "accepted": True,
        "filename": "uploaded-image",
        "bytes": len(raw),
        "status": "provider_required",
        "message": "Image received. Connect an approved vision model adapter to analyze it; no paid provider is enabled.",
    }
