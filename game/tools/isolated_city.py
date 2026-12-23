"""Run one packaged city scenario per JVM, with a fixed census and independent logs."""
import argparse
from datetime import datetime
import os
from pathlib import Path
import re
import shutil
import subprocess

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cases",nargs="+")
    parser.add_argument("--seed",type=int,default=0x50505)
    args=parser.parse_args()
    root=Path(__file__).resolve().parents[1]
    launch=(root/"build/city-launch.txt").read_text().splitlines()
    cp=launch[2].split(os.pathsep)
    dest=root/"build"/datetime.now().strftime("isolated-%Y%m%d-%H%M%S-%f")
    dest.mkdir()
    cp[0]=str(shutil.copy(root/"build/libs/darkproject.jar",dest))
    cp[2]=str(shutil.copy(cp[2],dest/"engine.jar"))
    failures=[]
    print(dest,flush=True)
    for case in args.cases:
        if not re.fullmatch(r"\w+",case):
            parser.error("Invalid scenario name")
        env=dict(os.environ,CITY_DRAW="60",CITY_BUDGET="700",CITY_ONLY=case,ASTRATTO_NOVSYNC="1")
        cmd=[launch[0],"--enable-native-access=ALL-UNNAMED","-Xmx2g",f"-Dcity.visitorSeed={args.seed}",
             "-cp",os.pathsep.join(cp),"rpg.Main","--city","--hidden","--shots",str(dest/case)]
        log=dest/(case+".log")
        try:
            with log.open("wb") as out:
                run=subprocess.run(cmd,env=env,cwd=root,stdout=out,stderr=subprocess.STDOUT,timeout=800)
        except subprocess.TimeoutExpired:
            failures.append(case)
            continue
        report=log.read_text(errors="replace")
        result=re.search(r"city acceptance: (\d+) / (\d+) checks passed",report)
        print(case,result[0] if result else "incomplete",flush=True)
        if run.returncode or not result or result[1]!=result[2] or "\n== " not in report:
            failures.append(case)
    if failures:
        raise SystemExit("Failed scenarios "+", ".join(failures))

if __name__=="__main__":
    main()
