# JARVIS ULTRA AI — सभी मॉड्यूल का मास्टर नक्शा

यह पैकेज सभी लक्षित क्षमताओं के लिए एक ही repository layout देता है। हर मॉड्यूल की वास्तविक क्षमता उसके adapter, Android permission, provider और परीक्षण जुड़ने पर ही सक्रिय मानी जाएगी।

## शामिल मॉड्यूल / API आधार
- Chat / AI provider gate — `/api/chat`
- Long-term memory scaffold — `/api/memory`
- Web search (DuckDuckGo Instant Answer, सीमित) — `/api/search`
- Document extraction — `/api/documents/inspect`
- Safe agent plan — `/api/agents/plan`
- Orchestrator draft — `/api/orchestrator/draft`
- Reminders storage — `/api/reminders`
- Image upload intake — `/api/vision/analyze` (analysis adapter अभी नहीं)
- Video upload intake — `/api/video/inspect` (frame pipeline अभी नहीं)
- Health — `/api/health`

## Android में अभी सक्रिय
- Chat screen
- Hindi speech recognition hand-off (डिवाइस/OS service पर निर्भर)
- Android Text-to-Speech
- Local notes, tasks और chat history

## आगे जोड़कर टेस्ट करना होगा
- Android से backend API integration और login
- वास्तविक model adapters (OpenAI/Anthropic/local model gateway)
- Vision model और video frame extraction
- Android notifications/calendar integration
- Camera/gallery picker तथा सुरक्षित upload
- Accessibility/intent आधारित phone automation, हर संवेदनशील action पर confirmation
- Multi-agent execution engine, queues और observability
- Encryption, authentication, per-user storage, rate limiting और privacy controls

## लागत सुरक्षा
- `AI_PROVIDER=disabled` default है।
- कोई API key इस ZIP में नहीं है।
- कोई cloud resource या subscription अपने-आप नहीं बनता।
- Paid provider केवल उपयोगकर्ता की स्पष्ट अनुमति के बाद configure किया जाएगा।
