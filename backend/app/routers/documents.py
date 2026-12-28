from fastapi import APIRouter, UploadFile, File, HTTPException
from pathlib import Path
router = APIRouter(tags=["documents"])
@router.post("/documents/inspect")
async def inspect_document(file: UploadFile = File(...)):
    name = (file.filename or "").lower()
    raw = await file.read()
    if len(raw) > 15 * 1024 * 1024:
        raise HTTPException(413, "File too large; maximum is 15 MB")
    if name.endswith(".txt") or name.endswith(".md"):
        text = raw.decode("utf-8", errors="replace")
    elif name.endswith(".pdf"):
        from pypdf import PdfReader
        import io
        reader = PdfReader(io.BytesIO(raw))
        text = "\n".join(page.extract_text() or "" for page in reader.pages)
    elif name.endswith(".docx"):
        from docx import Document
        import io
        doc = Document(io.BytesIO(raw))
        text = "\n".join(p.text for p in doc.paragraphs)
    elif name.endswith(".xlsx"):
        from openpyxl import load_workbook
        import io
        wb = load_workbook(io.BytesIO(raw), read_only=True, data_only=True)
        text = "\n".join(" | ".join(str(c) if c is not None else "" for c in row)
                          for ws in wb.worksheets for row in ws.iter_rows(values_only=True))
    else:
        raise HTTPException(415, "Supported: PDF, DOCX, XLSX, TXT, MD")
    return {"filename": file.filename, "characters": len(text), "extracted_text": text[:50000]}
