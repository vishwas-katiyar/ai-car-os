import asyncio
from llm_client import interpret_command
from schemas import CommandContext


async def main():
    ctx = CommandContext(device="galaxy_j2", current_speed_kmh=40)
    samples = [
        "Navigate to Indore Junction",
        "Next song",
        "Pause music",
        "Call 9876543210",
        "Turn volume up",
    ]
    for s in samples:
        res = await interpret_command(s, ctx)
        print(f"{s!r} -> {res.model_dump()}")


if __name__ == "__main__":
    asyncio.run(main())
