# JARVIS ULTRA AI

यह Free-First modular starter project है। इसमें Android app, FastAPI backend scaffold और GitHub Actions APK workflow है।

## अभी उपलब्ध
- Android chat screen
- Hindi speech-recognition hand-off (फोन पर उपलब्ध speech service पर निर्भर)
- Android Text-to-Speech
- फोन में local notes, tasks और chat history
- Backend health, local JSON memory, safe agent-plan draft, PDF/DOCX/XLSX/TXT/MD extraction और DuckDuckGo Instant Answer search endpoint
- Paid AI provider default रूप से disabled

## अतिरिक्त मॉड्यूल के API आधार\nImage intake, video intake, reminder storage और orchestrator draft endpoints भी शामिल हैं। ये अभी पूर्ण AI analysis या Android notifications/automation नहीं करते। विवरण `docs/ALL_MODULES_HI.md` में है।\n\n## अभी उपलब्ध नहीं
यह अभी ChatGPT-जैसा पूर्ण AI नहीं है। Android से backend connection, real model adapter, vision/video, full web search, secure login, calendar integration और actual phone automation अगले milestones हैं।

## Build APK
GitHub पर repository के root में इस ZIP के अंदर की सभी files/folders upload करें। `.github` hidden folder भी शामिल होना चाहिए। Push के बाद Actions tab में `JARVIS ULTRA AI Android Build` workflow चलेगा। सफल build के बाद artifact `JARVIS-ULTRA-AI-debug` डाउनलोड करें।

## Backend (optional)
Python 3.11+ पर:
1. `cd backend`
2. `python -m venv .venv`
3. Activate virtual environment
4. `pip install -r requirements.txt`
5. `uvicorn app.main:app --reload`

Paid provider disabled है। `.env.example` में खाली keys हैं। API key कभी Android app या GitHub public repository में commit न करें।
