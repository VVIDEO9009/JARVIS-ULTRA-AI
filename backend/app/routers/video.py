from fastapi import APIRouter, UploadFile, File, HTTPException
router = APIRouter(tags=["video"])
@router.post("/video/inspect")
async def inspect_video(file: UploadFile = File(...)):
    raw = await file.read()
    if len(raw) > 30 * 1024 * 1024:
        raise HTTPException(413, "Video too large; maximum is 30 MB")
    return {"accepted": True, "filename": file.filename,
            "status": "pipeline_required",
            "message": "Video upload accepted. Frame extraction and a vision model must be configured before analysis."}
