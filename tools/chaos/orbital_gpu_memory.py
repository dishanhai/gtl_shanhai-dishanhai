"""Sample Windows per-process dedicated and shared GPU memory for an isolated Forge run."""
import argparse
import csv
import datetime
import socket
import time
from pathlib import Path

import psutil
import win32pdh


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("instance",type=Path)
    args=parser.parse_args()
    pid_file=args.instance/"forge.pid"
    deadline=time.monotonic()+240
    while not pid_file.is_file() and time.monotonic()<deadline:
        time.sleep(.5)
    pid=int(pid_file.read_text().strip())
    game=psutil.Process(pid)
    group="GPU Process Memory"
    prefix=f"pid_{pid}_"
    instances=[]
    while game.is_running() and time.monotonic()<deadline:
        names=win32pdh.EnumObjectItems(None,None,group,win32pdh.PERF_DETAIL_WIZARD)[1]
        instances=sorted({n for n in names if n.lower().startswith(prefix)})
        if instances:
            break
        time.sleep(1)
    if not instances:
        raise RuntimeError(f"No Windows GPU counters for Forge PID {pid}")
    paths=[f"\\{group}({n})\\{kind} Usage" for kind in ("Dedicated","Shared") for n in instances]
    query=win32pdh.OpenQuery()
    try:
        counters=[win32pdh.AddCounter(query,p) for p in paths]
        destination=args.instance/"gpu-memory.csv"
        offset=datetime.datetime.now().astimezone().utcoffset()
        with destination.open("x",newline="",encoding="utf-8") as stream:
            writer=csv.writer(stream)
            writer.writerow([f"Windows PDH ({int(-offset.total_seconds()/60)})",
                             *[f"\\\\{socket.gethostname()}{p}" for p in paths]])
            while game.is_running():
                start=time.monotonic()
                try:
                    win32pdh.CollectQueryData(query)
                    values=[win32pdh.GetFormattedCounterValue(c,win32pdh.PDH_FMT_LARGE)[1] for c in counters]
                except win32pdh.error:
                    if not game.is_running():
                        break
                    time.sleep(.2)
                    continue
                writer.writerow([datetime.datetime.now().strftime("%m/%d/%Y %H:%M:%S.%f")[:-3],*values])
                stream.flush()
                time.sleep(max(0,1-(time.monotonic()-start)))
    finally:
        win32pdh.CloseQuery(query)


if __name__=="__main__":
    main()
