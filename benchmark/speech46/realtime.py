"""Reference implementation from the completed synthetic test. No live entry point."""
import asyncio
import base64
import json
import time

import websockets
from compare import report, stream

URL = "wss://ap-southeast-1.maas.qwencloudapi.com/api-ws/v1/realtime?model=qwen3-asr-flash-realtime"


async def recognize(token, key, expected, raw):
    seq = 0
    opened = time.perf_counter()
    async with websockets.connect(URL, additional_headers={"Authorization": "Bearer " + token},
                                  open_timeout=10, close_timeout=2, proxy=None, compression=None,
                                  max_size=65536) as ws:
        async def send(kind, **fields):
            nonlocal seq
            seq += 1
            await ws.send(json.dumps(dict(type=kind, event_id=f"e{seq}", **fields)))

        async def read():
            event = json.loads(await ws.recv())
            if event["type"] == "error" or event["type"].endswith(".failed"):
                raise RuntimeError("API error")
            return event

        if (await read())["type"] != "session.created":
            raise ValueError("open")
        await send("session.update", session=dict(input_audio_format="pcm", sample_rate=16000,
                   input_audio_transcription=dict(language="pl"), turn_detection=None))
        if (await read())["type"] != "session.updated":
            raise ValueError("config")

        async def receive():
            first = None
            while True:
                e = await read()
                elapsed = (time.perf_counter()-start)*1000
                if e["type"].endswith("transcription.text") and first is None and (e.get("text") or e.get("stash")):
                    first = round(elapsed)
                if e["type"].endswith("transcription.completed"):
                    return e["transcript"], round(elapsed-len(raw)/32), first

        start = time.perf_counter()
        receiver = asyncio.create_task(receive())
        try:
            sent = 0
            for data in stream(raw):
                sent += len(data)
                await asyncio.sleep(max(0, start+sent/32000-time.perf_counter()))
                await send("input_audio_buffer.append", audio=base64.b64encode(data).decode())
            await send("input_audio_buffer.commit")
            text, final, first = await receiver
            report(key, expected, raw, text, final, first, round((start-opened)*1000))
            await send("session.finish")
            while (await read())["type"] != "session.finished":
                pass
        finally:
            receiver.cancel()
