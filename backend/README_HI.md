# Backend चलाने का तरीका
Python 3.11+ आवश्यक है। इस backend को सार्वजनिक इंटरनेट पर deploy करने से पहले authentication, HTTPS, rate limiting, database isolation और secret management जोड़ना अनिवार्य है।

स्थानीय विकास:
1. `cd backend`
2. `python -m venv .venv`
3. Virtual environment activate करें।
4. `pip install -r requirements.txt`
5. `uvicorn app.main:app --reload`

Paid AI बंद है। `.env.example` में `AI_PROVIDER=disabled` रखें।
