"""One queued PARADISO process with AstrattoCam and EXSTRESS."""
import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import time
import zipfile
from contextlib import contextmanager
import psutil

ROOT = Path(__file__).resolve().parents[2]
GAME = ROOT/"game"
BUILD = GAME/"build"
SOURCES = GAME/"src/main/java"
ENGINE = ROOT/"Astratto/java/src/main/java/astratto"
LOCK = BUILD/"snap/lock"

def snapshot_jar(source, folder, timeout=120):
    """Gradle can be writing the shared jar while we're next in the game queue."""
    target=folder/source.name
    until=time.monotonic()+timeout
    while True:
        try:
            before=source.stat()
            shutil.copyfile(source,target)
            after=source.stat()
            if (before.st_size,before.st_mtime_ns)!=(after.st_size,after.st_mtime_ns):
                raise OSError("archive changed during copy")
            with zipfile.ZipFile(target) as jar:
                if not jar.namelist() or jar.testzip() is not None:
                    raise zipfile.BadZipFile("incomplete archive")
            return str(target)
        except (OSError,zipfile.BadZipFile) as error:
            if time.monotonic()>=until:
                sys.exit(f"Can't read {source}: {error}")
            time.sleep(1)

def queued(name):
    """Use the project's own process queue. MSYS and Windows PIDs differ."""
    ticket=os.getenv("PARADISO_QUEUE")
    if ticket and (LOCK/"pid").read_text().strip()==ticket:
        return
    shell=shutil.which("bash")
    if os.name=="nt":
        git=shutil.which("git")
        if git:
            candidate=Path(git).resolve().parents[1]/"bin/bash.exe"
            if candidate.exists():
                shell=str(candidate)
    if not shell:
        sys.exit("Install Git Bash to join the project game queue")
    tool=Path(__file__).resolve()
    print(f"Joining game queue for {name}",flush=True)
    sys.exit(subprocess.call([shell,str(tool.with_name("queue.sh")),name,sys.executable,str(tool),*sys.argv[1:]],cwd=GAME))


@contextmanager
def compile_lock():
    lock=LOCK.with_name("compile.lock")
    until=time.monotonic()+180
    while True:
        try:
            lock.mkdir()
            break
        except FileExistsError:
            if time.monotonic()>until:
                sys.exit("Compile busy for three minutes")
            time.sleep(1)
    try:
        yield
    finally:
        lock.rmdir()


def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument("name")
    cli.add_argument("views",nargs="?",default="")
    cli.add_argument("--width",type=int,default=1600)
    cli.add_argument("--height",type=int,default=900)
    cli.add_argument("--frames",type=int,default=24)
    cli.add_argument("--compact",action="store_true",help="cap output at 1280x720 and use a 768 MiB heap")
    cli.add_argument("--animate",action="store_true",help="run the weather clock and film every third frame with EXSTRESS")
    cli.add_argument("--readout",action="store_true",help="show the live H-key weather panel on normal views")
    cli.add_argument("--profile",action="store_true",help="record after timing, avoiding readbacks during measurement")
    cli.add_argument("--pace-ms",type=int,default=0,help="idle between profile frames so delayed GPU timers can resolve")
    cli.add_argument("--hour",type=float,help="lock every requested view to the same decimal hour")
    cli.add_argument("--weather",default="auto")
    cli.add_argument("--day",type=int,default=0)
    cli.add_argument("--quality",choices=("low","medium","high","ultra"),default="high")
    cli.add_argument("--native",action="store_true",help="use the isolated PARADISO engine build")
    cli.add_argument("--compile",action="store_true",help="use a local javac overlay for iterating on the map")
    cli.add_argument("--map-only",action="store_true",help="compile the map and camera tools against the already built city launcher")
    cli.add_argument("--check",action="store_true",help="compile and run Phase 1 contact checks without opening a window")
    cli.add_argument("--packaged",action="store_true",help="use the game and engine jars without development overrides")
    args=cli.parse_args()
    if args.pace_ms and (not args.profile or not 0<args.pace_ms<=250):
        cli.error("--pace-ms requires --profile and a delay of 1 to 250 ms")
    if args.check or args.map_only:
        args.compile=True
    if args.compact:
        scale=min(1,1280/args.width,720/args.height) if min(args.width,args.height)>0 else 1
        args.width,args.height=round(scale*args.width),round(scale*args.height)
    if not re.fullmatch(r"[A-Za-z0-9_-]+",args.name) or args.frames<1 or args.packaged and (args.compile or args.native) or args.width<256 or args.height<144:
        cli.error("invalid capture name, frame count or build selection")
    if args.hour is not None and not 0<=args.hour<24:
        cli.error("--hour must be in [0,24)")
    queued(args.name)
    with tempfile.TemporaryDirectory(dir=BUILD,prefix="island-") as folder:
        capture(args,Path(folder))


def capture(args,folder):
    java,_,cp=(line.strip('"') for line in (BUILD/"city-launch.txt").read_text().splitlines())
    cp=os.pathsep.join(snapshot_jar(Path(part),folder) if Path(part).match("theastrattoengine-*.jar")
                       else part for part in cp.split(os.pathsep))
    game_jar=BUILD/"libs/darkproject.jar"
    if args.packaged or game_jar.exists():
        game_jar=snapshot_jar(game_jar,folder)
    env=os.environ.copy()
    env.update(ASTRATTO_JAVA_FALLBACK="0",ASTRATTO_NOVSYNC="1")
    if args.native:
        library=ROOT/"Astratto/native/bin/windows-x64-paradiso/astratto.dll"
        if not library.is_file():
            sys.exit("Run PARADISO/tools/native.bat first")
        env["ASTRATTO_NATIVE"]=str(library)
    if args.packaged:
        jars=cp.split(os.pathsep)
        cp=os.pathsep.join([game_jar]+jars[2:])
        env.pop("ASTRATTO_SHADERS",None)
    else:
        env["ASTRATTO_SHADERS"]=str(ROOT/"Astratto/shaders")
        overlay=BUILD/"paradiso-classes"
        # The quick compiler and Gradle can both be between builds. Keep the
        # packaged game last so it never shadows a freshly compiled class.
        # Prefer the quick compiler when its HUD is newer than the Gradle
        # classes. Main and the inventory screen must agree on the kit API.
        quick=BUILD/"tmp/jc"
        hud=Path("rpg/ui/Hud.class")
        gradle=BUILD/"classes/java/main"
        fresh=(quick/hud).exists() and (not (gradle/hud).exists() or
                                        (quick/hud).stat().st_mtime>(gradle/hud).stat().st_mtime)
        order=[str(quick),cp] if fresh else [cp,str(quick)]
        cp=os.pathsep.join([*order,str(game_jar)])
        if args.compile:
            overlay.mkdir(exist_ok=True)
            files=[*sorted((ENGINE/"cam").glob("*.java")),*sorted((ENGINE/"exstress").glob("*.java")),
                   *sorted((ENGINE/"terrain").glob("*.java")),*sorted((SOURCES/"dark/paradiso").glob("*.java")),
                   ENGINE/"bridge/RenderCommands.java",ENGINE/"bridge/AstrattoNative.java",ENGINE/"render/Shaders.java",
                   SOURCES/"rpg/world/WorldMap.java"]
            if not args.map_only:
                files.append(SOURCES/"rpg/Main.java")
            else:
                print("Map-only compilation using the existing rpg.Main launcher",flush=True)
            if args.check:
                files.extend(Path(__file__).with_name(name+".java") for name in
                             ("IslandChecks","Traverse","Check","FloraChecks","WeatherChecks","ShotChecks"))
            compiler=Path(java).with_name("javac.exe" if os.name=="nt" else "javac")
            with compile_lock():
                subprocess.run([str(compiler),"-J-XX:ActiveProcessorCount=3","-encoding","UTF-8","-d",str(overlay),
                                "-classpath",cp,*[str(f) for f in files]],cwd=GAME,check=True)
        cp=os.pathsep.join([str(overlay),str(GAME/"src/main/resources"),cp])
        if args.check:
            for suite in ("astratto.exstress.ShotChecks","dark.paradiso.Check","dark.paradiso.FloraChecks","dark.paradiso.WeatherChecks"):
                subprocess.run([java,"-Xmx640m","-XX:ActiveProcessorCount=2","-cp",cp,suite],cwd=GAME,check=True)
            return
    dest=ROOT/"PARADISO/Renders"/args.name
    if dest.exists() and any(dest.glob("*.png")):
        cli.error("this pass already has captures, choose a new name")
    def run():
        for p in psutil.process_iter(["name","cmdline"]):
            if (p.info["name"] or "").lower() in ("java","java.exe","javaw.exe") and "rpg.Main" in (p.info["cmdline"] or []):
                sys.exit("DarkProject is already running")
        # Leave room for driver allocations and the desktop, even on the small pass.
        reserve=(3 if args.compact else 5)*1024**3
        ram=psutil.virtual_memory().available
        until=time.monotonic()+30
        while ram<reserve and time.monotonic()<until:
            time.sleep(1)
            ram=psutil.virtual_memory().available
        if ram<reserve:
            sys.exit(f"host check: less than {reserve//1024**3} GiB available")
        print(f"PARADISO {args.name}, {ram/(1024**3):.2f} GiB free",flush=True)
        cmd=[java,"--enable-native-access=ALL-UNNAMED","-XX:ActiveProcessorCount=3","-Xms192m","-Xmx768m" if args.compact else "-Xmx1400m",
             "-XX:ErrorFile=build/paradiso-err-%p.log",f"-Ddark.width={args.width}",f"-Ddark.height={args.height}",
             f"-Dparadiso.frames={args.frames}", f"-Dparadiso.weather={args.weather}", f"-Dparadiso.day={args.day}",
             f"-Dparadiso.quality={args.quality}",f"-Dparadiso.animate={str(args.animate).lower()}",
             f"-Dparadiso.profile={str(args.profile).lower()}",f"-Dparadiso.paceMs={args.pace_ms}",
             "-cp",cp,"rpg.Main","--paradiso","--hidden","--capture",args.name]
        if args.hour is not None: cmd.insert(1,f"-Dparadiso.hour={args.hour}")
        if args.readout: cmd.insert(1,"-Dparadiso.readout=true")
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
        reel=BUILD/"reels"/f"PD-{args.name}.reel"
        if not reel.exists() or not reel.stat().st_size:
            sys.exit(f"EXSTRESS film missing for {args.name}. Use --compile after a source change.")
        with (dest/"EXSTRESS.txt").open("w",encoding="utf-8") as report:
            subprocess.run([java,"-Xmx320m","-XX:ActiveProcessorCount=1","-XX:+UseSerialGC",
                            "-Dfile.encoding=UTF-8","-Dexstress.allFrames=true","-cp",cp,"astratto.exstress.Review",str(reel)],
                           cwd=GAME,check=True,stdout=report)
        print(f"Film {reel}. Review {dest/'EXSTRESS.txt'}")
    run()


if __name__=="__main__":
    main()
