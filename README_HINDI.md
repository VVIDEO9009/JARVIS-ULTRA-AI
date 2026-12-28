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

## Backend सुरक्षा (public deployment से पहले)
- `APP_ENV=production` में `JARVIS_API_KEY` खाली होने पर सभी `/api/` requests बंद रहेंगी (503)।
- `JARVIS_API_KEY` सेट होने पर हर `/api/` request में `X-Jarvis-Key` header अनिवार्य है। Secret को लंबा, random रखें; GitHub में commit न करें।
- `CORS_ALLOWED_ORIGINS` में केवल भरोसेमंद origins दें; `*` इस्तेमाल न करें। CORS, API-key authentication का विकल्प नहीं है।
- Android app के सर्वर सेटिंग में निजी API key भरने पर हर `/api/chat` request के साथ `X-Jarvis-Key` header भेजा जाता है। Key Android Keystore की AES-GCM encryption से फोन पर सुरक्षित रखी जाती है। फिर भी rooted/compromised device या चलती app से key निकाली जा सकती है; इसलिए इसे केवल अपने भरोसेमंद निजी backend के लिए उपयोग करें और जरूरत पड़ने पर rotate करें।

## अभी उपलब्ध नहीं
यह अभी ChatGPT-जैसा पूर्ण AI नहीं है। Ollama server deploy/configure करना, secure login, persistent user-specific memory, Android notifications/calendar, image/video model integration और वास्तविक phone automation अगले milestones हैं। Local Ollama adapter जोड़ने से अपने-आप hosted AI चालू नहीं होता।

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
