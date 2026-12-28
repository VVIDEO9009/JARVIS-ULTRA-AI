from fastapi import APIRouter, UploadFile, File, HTTPException
router = APIRouter(tags=["vision"])
@router.post("/vision/analyze")
async def analyze_image(file: UploadFile = File(...)):
    raw = await file.read()
    if len(raw) > 12 * 1024 * 1024:
        raise HTTPException(413, "Image too large; maximum is 12 MB")
    return {"accepted": True, "filename": file.filename,
            "status": "provider_required",
            "message": "Image received. Connect an approved vision model adapter to analyze it; no paid provider is enabled."}
