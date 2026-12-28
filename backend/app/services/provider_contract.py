"""Provider contract placeholder.

Implement adapters only after the user chooses a provider and explicitly approves
any costs. Keep secrets in server environment variables, never in the Android app.
"""
class ModelProvider:
    name = "disabled"
    async def generate(self, messages: list[dict]) -> str:
        raise RuntimeError("No AI provider configured. Free-first safe mode is active.")
