"""Only an account-free 5574, six fixed text questions. Default rehearsal never accesses the provider."""
import argparse, base64, json, re, subprocess as sp, threading, time, uuid
from contextlib import ExitStack
import imageio_ffmpeg
import AudioCheck as qa
from Mobile042 import adb, root, serial
from WalkRecord import save_audio


def capture(folder, stub, headers, run):
    if not any("pl.accessos.qa/" in line and "topResumedActivity=" in line for line in
               adb("shell","dumpsys","activity","activities").decode().splitlines()):
        raise RuntimeError("QA was not in foreground")
    remote = "/data/local/tmp/mila-" + uuid.uuid4().hex + ".mp4"
    raw = folder / "screen.mp4"
    sound = folder / "reply.wav"
    packets = []
    worker = threading.Thread(target=qa.capture, args=(stub,headers,packets,160),daemon=True)
    worker.start()
    command = f"echo $$; exec /system/bin/screenrecord --size 720x1600 --bit-rate 4500000 --time-limit 145 {remote}"
    try:
        start,end = record(command,remote,run)
    finally:
        try:
            adb("pull",remote,str(raw))
            assert raw.stat().st_size==int(adb("shell","stat","-c","%s",remote))
        finally:
            adb("shell","rm","-f",remote)
    save_audio(sound,list(packets),start,end)
    sp.run([imageio_ffmpeg.get_ffmpeg_exe(),"-nostdin","-v","error","-n","-i",str(raw),"-i",str(sound),
            "-map","0:v:0","-map","1:a:0","-c:v","copy","-c:a","aac","-b:a","64k","-movflags",
            "+faststart",str(folder / "Mila.mp4")],check=True,timeout=60)


def record(command,remote,run):
    with sp.Popen(serial + ["shell","-T",command],stdout=sp.PIPE,stdin=sp.DEVNULL) as proc:
        pid = int(proc.stdout.readline().strip())
        proof = (f'test "$(cat /proc/{pid}/comm)" = screenrecord && '
                 f'test "$(tr \'\\000\' \'\\n\' </proc/{pid}/cmdline | tail -n 1)" = {remote}')
        start = time.monotonic()
        try:
            time.sleep(.8)
            assert adb("shell",proof+" && echo yes").strip()==b"yes"
            run()
        finally:
            end = time.monotonic()
            if proc.poll() is None:
                adb("shell",proof+f" && kill -INT {pid}")
            proc.wait(timeout=12)
    return start,end


def main(online, repeat):
    if online: raise RuntimeError("Paid 045 series completed. No further calls authorized.")
    if not __debug__: raise RuntimeError("QA needs verification enabled")
    stub,headers = qa.check_device(None)
    assert re.search(rb"Accounts: 0\b",adb("shell","dumpsys","account"))
    assert not adb("reverse","--list").strip()
    port = "tcp:18795"
    targets = root / "app/build/outputs/apk"
    for apk in ("mobileQa/app-mobileQa.apk","androidTest/mobileQa/app-mobileQa-androidTest.apk"):
        assert b"Success" in adb("install","-r",str(targets/apk))
    name = ("repeat" if repeat else "device") if online else "rehearsal"
    ready = root / ".local" / ("probe045-"+name+".started") / "qa.json"
    assert not ready.exists()
    folder = root / ".local" / ("cloud045-"+name+"-"+str(time.time_ns()))
    folder.mkdir()
    print(folder,flush=True)
    cmd = ["powershell.exe","-NoProfile","-File","tools/Qwen045.ps1","-ApprovedOnce","-Batch",name] if online else [
        "node.exe","benchmark/qwen045.mjs","device","--rehearse"]
    # Show only this synthetic QA app during screen capture.
    adb("shell","am","start","-S","-W","-n","pl.accessos.qa/pl.accessos.MainActivity")
    time.sleep(7)
    with sp.Popen(cmd,cwd=root,creationflags=sp.CREATE_NO_WINDOW) as node:
        bound = False
        try:
            for _ in range(120):
                if node.poll() is not None: raise RuntimeError("Test server failed")
                if ready.exists(): break
                time.sleep(.1)
            token_file = ready.read_bytes()
            assert len(json.loads(token_file)["texts"])==6
            adb("reverse",port,port)
            bound = True
            adb("shell","-T","run-as pl.accessos.qa sh -c 'mkdir -p files && base64 -d > files/test045.json'",
                input=base64.b64encode(token_file))
            def run():
                result = adb("shell","am","instrument","-w","-e","cloud045","yes",
                             "pl.accessos.qa.test/pl.accessos.PilotChecks").decode()
                (folder/"result.txt").write_text(result.replace("\r",""),"utf8")
                print(result,flush=True)
            capture(folder,stub,headers,run)
            assert "conversation045=PASS" in (folder/"result.txt").read_text("utf8")
            assert node.wait(timeout=12)==0
        finally:
            with ExitStack() as cleanup:
                cleanup.callback(adb,"shell","am","force-stop","pl.accessos.qa")
                cleanup.callback(ready.unlink, missing_ok=True)
                if node.poll() is None and not online:
                    cleanup.callback(node.terminate)
                if bound:
                    cleanup.callback(adb,"shell","run-as pl.accessos.qa rm -f files/test045.json")
                    cleanup.callback(adb,"reverse","--remove",port)


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--approved-once",action="store_true")
    parser.add_argument("--repeat", action="store_true")
    args = parser.parse_args()
    main(args.approved_once, args.repeat)
