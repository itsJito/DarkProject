"""Shadow 0.0.2.1. One offscreen PARADISO process with host safety checks."""
import argparse
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import psutil

ROOT = Path(__file__).resolve().parents[2]
GAME = ROOT/"game"
BUILD = GAME/"build"
SOURCES = GAME/"src/main/java"
ENGINE = ROOT/"Astratto/java/src/main/java/astratto"
LOCK = BUILD/"snap/lock"


def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument("name")
    cli.add_argument("views",nargs="?",default="")
    cli.add_argument("--width",type=int,default=1600)
    cli.add_argument("--height",type=int,default=900)
    cli.add_argument("--frames",type=int,default=24)
    cli.add_argument("--compile",action="store_true",help="use a local javac overlay for iterating on the map")
    cli.add_argument("--packaged",action="store_true",help="use the game and engine jars without development overrides")
    args=cli.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9_-]+",args.name) or args.frames<1 or args.packaged and args.compile:
        cli.error("invalid capture name, frame count or build selection")
    java,_,cp=(BUILD/"city-launch.txt").read_text().splitlines()
    env=os.environ.copy()
    env.update(ASTRATTO_JAVA_FALLBACK="0",ASTRATTO_NOVSYNC="1")
    if args.packaged:
        jars=cp.split(os.pathsep)
        cp=os.pathsep.join([str(BUILD/"libs/darkproject.jar")]+jars[2:])
        env.pop("ASTRATTO_SHADERS",None)
    else:
        env["ASTRATTO_SHADERS"]=str(ROOT/"Astratto/shaders")
        overlay=BUILD/"paradiso-classes"
        if args.compile:
            overlay.mkdir(exist_ok=True)
            files=[*sorted((ENGINE/"terrain").glob("*.java")),*sorted((SOURCES/"dark/paradiso").glob("*.java")),
                   SOURCES/"rpg/Main.java",SOURCES/"rpg/world/WorldMap.java"]
            compiler=Path(java).with_name("javac.exe" if os.name=="nt" else "javac")
            subprocess.run([str(compiler),"-J-XX:ActiveProcessorCount=3","-encoding","UTF-8","-d",str(overlay),
                            "-classpath",cp,*[str(f) for f in files]],cwd=GAME,check=True)
        cp=os.pathsep.join([str(overlay),str(GAME/"src/main/resources"),cp])
    dest=ROOT/"PARADISO/Renders"/args.name
    if dest.exists() and any(dest.glob("*.png")):
        cli.error("this pass already has captures, choose a new name")
    LOCK.parent.mkdir(parents=True,exist_ok=True)
    LOCK.mkdir()
    pid=LOCK/"pid"
    pid.write_text(str(os.getpid()))
    try:
        for p in psutil.process_iter(["name","cmdline"]):
            if (p.info["name"] or "").lower() in ("java","java.exe","javaw.exe") and "rpg.Main" in (p.info["cmdline"] or []):
                sys.exit("DarkProject is already running")
        ram=psutil.virtual_memory().available
        if ram<5*1024**3:
            sys.exit("host check: less than 5 GiB available")
        print(f"PARADISO {args.name}, {ram/(1024**3):.2f} GiB free",flush=True)
        cmd=[java,"--enable-native-access=ALL-UNNAMED","-XX:ActiveProcessorCount=3","-Xms192m","-Xmx1400m",
             "-XX:ErrorFile=build/paradiso-err-%p.log",f"-Ddark.width={args.width}",f"-Ddark.height={args.height}",
             f"-Dparadiso.frames={args.frames}","-cp",cp,"rpg.Main","--paradiso","--hidden","--capture",args.name]
        if args.views: cmd+=["--views",args.views]
        options={"creationflags":subprocess.BELOW_NORMAL_PRIORITY_CLASS} if os.name=="nt" else {}
        start=time.monotonic()
        peak=0
        proc=subprocess.Popen(cmd,env=env,cwd=GAME,**options)
        try:
            host=psutil.Process(proc.pid)
            if hasattr(host,"cpu_affinity"):
                available=host.cpu_affinity()
                host.cpu_affinity(available[:max(1,len(available)//2)])
            while proc.poll() is None:
                try:
                    peak=max(peak,host.memory_info().rss)
                except psutil.NoSuchProcess:
                    break
                if time.monotonic()-start>600:
                    raise TimeoutError("capture timeout")
                time.sleep(.25)
            status=proc.wait(timeout=5)
        finally:
            if proc.poll() is None:
                proc.kill()
                proc.wait()
        print(f"process peak RSS {peak/1048576:.2f} MiB, total elapsed {time.monotonic()-start:.3f}s",flush=True)
        if status: sys.exit(status)
    finally:
        pid.unlink()
        LOCK.rmdir()


if __name__=="__main__":
    main()
