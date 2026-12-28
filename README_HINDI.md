# JARVIS ULTRA AI

यह Free-First modular starter project है। इसमें Android app, FastAPI backend scaffold और GitHub Actions APK workflow है।

## अभी उपलब्ध
- Android chat screen
- Hindi speech-recognition hand-off (फोन पर उपलब्ध speech service पर निर्भर)
- Android Text-to-Speech
- फोन में local notes, tasks और chat history
- Backend health, local JSON memory, safe agent-plan draft, PDF/DOCX/XLSX/TXT/MD extraction और DuckDuckGo Instant Answer search endpoint
- Android chat का configurable HTTPS backend connection
- Backend में optional free local Ollama adapter; default रूप से बंद

## Free local AI (Ollama)
Paid API key की जरूरत नहीं है। Ollama को उसी private server या backend network पर चलाना होगा जहाँ FastAPI backend पहुँच सके।

1. Backend machine पर Ollama install करें और एक compatible model डाउनलोड करें।
2. `.env.example` की copy `.env` बनाएँ।
3. `AI_PROVIDER=ollama` और `OLLAMA_MODEL` में डाउनलोड किए गए model का exact नाम भरें।
4. `OLLAMA_BASE_URL` को Ollama server के address पर रखें।
5. Backend restart करें।

Default `AI_PROVIDER=disabled` ही रखें जब तक local model तैयार न हो। Ollama और model चलाने के लिए पर्याप्त RAM/CPU/GPU चाहिए। यह setup paid API usage नहीं करता, लेकिन hosting/server की लागत हो सकती है।

## सुरक्षा (अभी का baseline और deployment शर्तें)
- Production में हर `/api/` endpoint पर authentication जरूरी है। बेहतर विकल्प `JARVIS_DEVICE_TOKENS` है: JSON map में हर trusted device के लिए अलग लंबा random token और server-side user ID रखें। Token हटाकर उस device का access revoke किया जा सकता है। `JARVIS_API_KEY` केवल legacy single-device fallback है।
- Android app `X-Jarvis-Key` भेजता है और token को Android Keystore AES-GCM encryption से फोन पर रखता है। फिर भी compromised/rooted phone या runtime instrumentation से token चोरी हो सकता है; mobile client में कोई secret 100% सुरक्षित नहीं होता।
- Backend authenticated identity से Memory/Reminders का owner तय करता है; client द्वारा भेजा गया `user_id` भरोसेमंद नहीं माना जाता।
- API पर request-size limit, per-IP in-process rate limit, security headers और production में docs/OpenAPI बंद करने की व्यवस्था है। Rate limit process-local है; multi-worker/public deployment में reverse proxy/WAF या shared rate-limit store जरूरी है।
- Production CORS में केवल exact trusted origins रखें; wildcard निषिद्ध है। Android native requests पर CORS लागू नहीं होता, इसलिए CORS authentication का विकल्प नहीं है।
- Public deployment से पहले HTTPS/TLS reverse proxy, firewall, secret manager/environment secrets, persistent database with backups, log redaction, monitoring, dependency/security scanning और restore test जरूरी हैं। TLS proxy को forwarded headers केवल trusted proxy से स्वीकार करने चाहिए।
- अभी JSON file storage production-grade encrypted database नहीं है; Android notes/history भी app-private storage में हैं, end-to-end encrypted नहीं। इस चरण को full security certification न समझें।
- Paid AI default रूप से disabled है। कोई paid provider या billing अपने-आप enable नहीं होती।

## अभी उपलब्ध नहीं
यह अभी ChatGPT-जैसा पूर्ण AI नहीं है। Production-grade identity lifecycle, encrypted database, robust distributed rate limiting, deployment hardening, Android encrypted local-data migration, device enrollment/revocation UI, Android notifications/calendar, image/video model integration और वास्तविक phone automation अगले milestones हैं। Local Ollama adapter जोड़ने से अपने-आप hosted AI चालू नहीं होता।

## Build APK
GitHub Actions में सफल build के बाद `JARVIS-ULTRA-AI-APK` artifact डाउनलोड करें।

## Backend (optional)
Python 3.11+ पर:
1. `cd backend`
2. `python -m venv .venv`
3. Activate virtual environment
4. `pip install -r requirements.txt`
5. `uvicorn app.main:app --reload`

Paid provider default रूप से disabled है। API keys Android app या GitHub public repository में commit न करें।
