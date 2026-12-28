from fastapi import APIRouter, UploadFile, File, HTTPException
from pathlib import Path
import io
import zipfile

router = APIRouter(tags=["documents"])
MAX_FILE_BYTES = 15 * 1024 * 1024
MAX_UNPACKED_BYTES = 60 * 1024 * 1024


def validate_office_archive(raw: bytes):
    try:
        with zipfile.ZipFile(io.BytesIO(raw)) as archive:
            total = 0
            for entry in archive.infolist():
                total += entry.file_size
                if entry.file_size > MAX_UNPACKED_BYTES or total > MAX_UNPACKED_BYTES:
                    raise HTTPException(413, "Office document expands beyond the allowed size")
                if entry.compress_size and entry.file_size / entry.compress_size > 100:
                    raise HTTPException(415, "Suspicious compressed document")
    except zipfile.BadZipFile:
        raise HTTPException(415, "Invalid Office document archive")


@router.post("/documents/inspect")
async def inspect_document(file: UploadFile = File(...)):
    name = (file.filename or "").lower()
    raw = await file.read(MAX_FILE_BYTES + 1)
    if len(raw) > MAX_FILE_BYTES:
        raise HTTPException(413, "File too large; maximum is 15 MB")
    if name.endswith(".txt") or name.endswith(".md"):
        text = raw.decode("utf-8", errors="replace")
    elif name.endswith(".pdf"):
        from pypdf import PdfReader
        try:
            reader = PdfReader(io.BytesIO(raw), strict=True)
            if len(reader.pages) > 500:
                raise HTTPException(413, "PDF page limit exceeded")
            text = "\\n".join(page.extract_text() or "" for page in reader.pages)
        except (ValueError, OSError):
            raise HTTPException(415, "Invalid or unsupported PDF")
    elif name.endswith(".docx"):
        from docx import Document
        validate_office_archive(raw)
        try:
            doc = Document(io.BytesIO(raw))
        except Exception:
            raise HTTPException(415, "Invalid DOCX document")
        text = "\\n".join(p.text for p in doc.paragraphs)
    elif name.endswith(".xlsx"):
        from openpyxl import load_workbook
        validate_office_archive(raw)
        try:
            wb = load_workbook(io.BytesIO(raw), read_only=True, data_only=True)
            text = "\\n".join(
                " | ".join(str(c) if c is not None else "" for c in row)
                for ws in wb.worksheets
                for row in ws.iter_rows(values_only=True)
            )
            wb.close()
        except Exception:
            raise HTTPException(415, "Invalid XLSX workbook")
    else:
        raise HTTPException(415, "Supported: PDF, DOCX, XLSX, TXT, MD")
    return {"filename": Path(file.filename or "document").name, "characters": len(text), "extracted_text": text[:50000]}
