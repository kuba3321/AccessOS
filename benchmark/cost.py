"""Cost hypotheses, not usage. Standard prices checked 2026-12-23. See docs/koszty.md."""
import argparse
from dataclasses import dataclass
import math


@dataclass(frozen=True)
class Day:
    turns: int = 100
    context: int = 1500
    output: int = 220
    tools: float = .4
    tool_result: int = 300
    screen_share: float = .05
    screen_tokens: int = 800
    mic_sec: float = 6
    reply_sec: float = 10
    wait_sec: float = 2
    chars_sec: float = 15
    mails: float = .02
    delegated: float = .6
    standby_min: float = 0
    extra_live_min: float = 0
    replay_audio_in: int = 0
    separate_webrtc: int = 0
    retry: float = .05
    fixed_pln: float = 20
    tool_usd: float = 0
    usd_pln: float = 4.1542
    vat: float = 0


def estimate(d):
    if any(not math.isfinite(x) or x < 0 for x in vars(d).values()) or not d.turns or not d.usd_pln:
        raise ValueError("use finite, non-negative assumptions and positive turns / exchange rate")
    if d.delegated > 1 or d.screen_share > 1 or d.separate_webrtc not in (0,1):
        raise ValueError("fractions must be in [0,1]")
    if d.context + d.tool_result + d.screen_tokens + d.replay_audio_in + d.output > 16000:
        raise ValueError("short-context estimates only (up to 16000 budgeted tokens)")
    n = 30*d.turns*(1+d.retry)
    img = d.screen_share*d.screen_tokens
    tool = d.tools*(d.context+d.tool_result)
    # A model round for each return, plus one per delegated turn. No discount for cache hits.
    def llm(inp, out, share=1):
        return n*((d.context*share + tool + img)*inp + (d.output*share + 60*d.tools)*out)/1e6
    tools = n*d.tools*d.tool_usd
    speech = n*d.mic_sec/60
    voice = n*d.reply_sec/60
    session_sec = d.mic_sec + d.reply_sec + d.wait_sec
    live = (n*max(15*d.separate_webrtc, session_sec)/60+30*d.extra_live_min)*.05 + 30*d.standby_min*.02
    letters = n*d.reply_sec*d.chars_sec
    documents = n*d.mails*1382
    def rt(text_in,text_out,audio_in,audio_out,image):
        # For RT, retained audio is charged separately. Use measured usage to replace assumptions.
        return (n*((d.context+tool)*text_in + (d.output+60*d.tools)*text_out
                   + img*image)/1e6,
                ((speech*600+n*d.replay_audio_in)*audio_in+voice*1200*audio_out)/1e6)
    rates = {
        "E": (llm(.1,.5),0),
        "B": (llm(2,10),0),
        "P": (llm(2,10),speech*.22/60 + letters*.04/1000),
        "M": (llm(8,40,d.delegated),live),
        "RT-mini": rt(.60,2.4,10,20,.8),
        "RT": rt(4,24,32,64,5),
        "Terra": (llm(1,5),0),
        "Flash-Lite": (llm(.30,2.50),0),
        "Helium": (llm(1.50,7.50),0),
        "Opus": (llm(4,20),0),
        "Mistral": (llm(.70,2.10),0),
    }
    out = {}
    for key,(model,audio) in rates.items():
        usage = (model+audio+tools)*d.usd_pln
        out[key] = dict(text_screen_pln=model*d.usd_pln, voice_pln=audio*d.usd_pln,
                        tools_pln=tools*d.usd_pln, api_pln=usage,
                        total_pln=(usage+d.fixed_pln)*(1+d.vat/100))
    return dict(days=30, attempts=n, mic_min=speech, reply_min=voice, reply_chars=letters,
                reads=n*d.mails, additional_flash_for_docs_pln=documents*.04/1000*d.usd_pln,
                variants=out)


def options(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    ints = {"turns", "context", "output", "tool_result", "screen_tokens", "replay_audio_in", "separate_webrtc"}
    for k,v in vars(Day()).items():
        parser.add_argument("--"+k.replace("_","-"), type=int if k in ints else float, default=v, help="default "+str(v))
    return Day(**vars(parser.parse_args(argv)))


if __name__ == "__main__":
    import json
    day=options()
    print(json.dumps(estimate(day), indent=2))
