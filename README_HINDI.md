# JARVIS ULTRA AI

यह Free-First modular starter project है। इसमें Android app, FastAPI backend scaffold और GitHub Actions APK workflow है।

## अभी उपलब्ध
- Android chat screen, Hindi speech-recognition hand-off और Android Text-to-Speech
- फोन में local notes, tasks और chat history
- Backend health, local JSON memory, safe agent-plan draft, PDF/DOCX/XLSX/TXT/MD extraction और DuckDuckGo Instant Answer search endpoint
- Android chat का configurable HTTPS backend connection
- Backend में optional Ollama और Gemini Developer API adapters; default रूप से बंद

## Gemini Free Tier Chat (वैकल्पिक)
Backend में Gemini Developer API का adapter मौजूद है। इसे चालू करने के लिए Google AI Studio के eligible FREE-tier project की API key को hosting provider के private environment secret में रखें:
- `AI_PROVIDER=gemini`
- `GEMINI_API_KEY=<secret>`
- `GEMINI_MODEL=gemini-3.8-flash` (यदि आपके AI Studio project में यह model उपलब्ध हो)

**सुरक्षा और खर्च:** `AI_PROVIDER=disabled` default है। API key कभी Android app, GitHub source या chat में न डालें। Google AI Studio में project को Free tier पर ही रखें और Cloud Billing link / paid tier activate न करें। Free quota सीमित और account/project eligibility पर निर्भर है; quota खत्म होने पर request असफल हो सकती है। यह code provider की billing tier को स्वयं verify या paid usage को तकनीकी रूप से रोक नहीं सकता। इसलिए free-tier eligibility और billing status owner को AI Studio में जाँचना होगा। Google free-tier usage की data handling paid tier से अलग हो सकती है; संवेदनशील निजी जानकारी भेजने से पहले Google की current terms पढ़ें।

Official setup: Google AI Studio docs में API key और billing upgrade का विवरण उपलब्ध है। कोई API key इस repository में commit नहीं की गई है।

## Render Free Preview Deployment (वैकल्पिक)
Repository में `render.yaml` और `backend/Dockerfile` जोड़े गए हैं ताकि Render पर Free web service का preview बनाया जा सके। अभी कोई service deploy नहीं हुई है और कोई account/payment method/API key configure नहीं की गई है।

- Render Dashboard में GitHub repository से **Blueprint** deploy चुनकर `render.yaml` इस्तेमाल किया जा सकता है।
- Blueprint के secret prompts में `JARVIS_DEVICE_TOKENS` का JSON map देना जरूरी है; बिना valid device token के production API access नहीं मिलेगा।
- `GEMINI_API_KEY` खाली छोड़ा जा सकता है; `AI_PROVIDER=disabled` ही रहेगा, जब तक owner स्वयं eligible Free-tier key सेट करके provider बदलने का निर्णय न ले।
- Android app के **सर्वर** बटन में बाद में Render का HTTPS service URL और वही device token डालना होगा।

**Free plan की सीमाएँ:** Render Free web service 15 मिनट बिना traffic के बाद sleep करती है; अगली request पर लगभग एक मिनट का cold start हो सकता है। Free service का local filesystem ephemeral है और sleep/restart/redeploy पर files मिट सकती हैं। इसलिए backend JSON memory/reminders को अभी स्थायी/महत्वपूर्ण data के लिए इस्तेमाल न करें। Free services production workload के लिए नहीं हैं। Included usage limits पार होने पर payment method न होने पर service/build suspend हो सकती है; payment method जोड़ने या paid plan चुनने की जरूरत नहीं है। कोई paid upgrade न करें।

## Free local AI (Ollama)
Paid API key की जरूरत नहीं है। Ollama को उसी private server या backend network पर चलाना होगा जहाँ FastAPI backend पहुँच सके। पर्याप्त RAM/CPU/GPU और hosting की जरूरत होगी। आपके पास अलग computer न होने पर यह विकल्प अभी practical नहीं है।

## सुरक्षा (अभी का baseline और deployment शर्तें)
- Production में हर `/api/` endpoint पर authentication जरूरी है। बेहतर विकल्प `JARVIS_DEVICE_TOKENS` है: हर trusted device के लिए अलग लंबा random token रखें; token हटाकर access revoke किया जा सकता है।
- Android app `X-Jarvis-Key` भेजता है और token को Android Keystore AES-GCM encryption से फोन पर रखता है। Compromised/rooted phone पर runtime data उजागर हो सकता है।
- Backend authenticated identity से Memory/Reminders का owner तय करता है; client द्वारा भेजा गया `user_id` भरोसेमंद नहीं माना जाता।
- API पर request-size limit, per-IP in-process rate limit, security headers और production में docs/OpenAPI बंद करने की व्यवस्था है। Public multi-worker deployment में shared rate-limit store/WAF जरूरी है।
- Production CORS में केवल exact trusted origins रखें। Public deployment से पहले HTTPS/TLS reverse proxy, firewall, secret manager, persistent database, backups, log redaction और monitoring जरूरी हैं।
- अभी JSON file storage production-grade encrypted database नहीं है; इस चरण को full security certification न समझें।
- कोई AI provider अपने-आप enable नहीं होता; paid provider/billing स्वतः सक्रिय नहीं होती।

## अभी उपलब्ध नहीं
यह अभी पूर्ण ChatGPT-जैसा AI नहीं है। Backend hosting, real provider key setup, durable encrypted database, notifications/calendar, full image/video analysis और वास्तविक phone automation अभी बाकी हैं।

## Build APK
GitHub Actions में सफल build के बाद `JARVIS-ULTRA-AI-APK` artifact डाउनलोड करें।

## Backend
Python 3.11+ पर `pip install -r requirements.txt` के बाद `uvicorn app.main:app --reload` चलाएँ। Production deployment से पहले सुरक्षा निर्देश पूरे करें।
