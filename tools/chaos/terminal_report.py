"""Summarize actual terminal screenshot windows, SHDT measurements and device-wide sensors."""
import argparse, csv, hashlib, json, re
from pathlib import Path
from statistics import median
from math import ceil
from datetime import datetime

def stats(ns):
    if not ns: return None
    ms=sorted(float(x)/1e6 for x in ns)
    return {"samples":len(ms),"p50_ms":round(median(ms),4),"p95_ms":round(ms[ceil(.95*len(ms))-1],4),
            "max_ms":round(ms[-1],4)}
def report(folder):
    log=(folder/"terminal-console.log").read_text(encoding="utf8",errors="replace")
    windows={}
    for page,bound,ms in re.findall(r"\[CHAOS-TERMINAL\] WINDOW ([a-z]+) (start|end) (\d+)",log):
        windows.setdefault(page,{})[bound]=int(ms)
    data=list(csv.DictReader((folder/"shdt.csv.stages.csv").read_text(encoding="utf8").splitlines()))
    sensors=[]
    if (folder/"gpu-device.csv").is_file():
        for row in csv.DictReader((folder/"gpu-device.csv").read_text(encoding="utf-8-sig").splitlines(),skipinitialspace=True):
            try:
                ms=datetime.strptime(row["timestamp"],"%Y/%m/%d %H:%M:%S.%f").timestamp()*1000
                sensors.append((ms,int(next(v for k,v in row.items() if "memory.used" in k))))
            except (KeyError,ValueError,StopIteration,TypeError):pass
    live=folder/"gpu-device-live.csv"
    if live.is_file():
        with live.open(encoding="utf8",newline="") as f:
            for row in csv.DictReader(f):
                sensors.append((int(row["epoch_ms"]),int(row["used_MiB"])))
    result={}
    for page,w in windows.items():
        if not {"start","end"}<=w.keys():continue
        frames=[r for r in data if w["start"]*1000000<=int(r["epoch_ns"])<w["end"]*1000000]
        interval=stats([r["cpu_ns"] for r in frames if r["stage"]=="FrameStartInterval"])
        vram=[m for ms,m in sensors if w["start"]<=ms<=w["end"]]
        result[page]={"duration_ms":w["end"]-w["start"],"app_frame_interval":interval,
                      "app_frame_cadence_fps":round(1000/interval["p50_ms"],2) if interval and interval["p50_ms"] else None,
                      "terminal_client_tick_cpu":stats([r["cpu_ns"] for r in frames if r["stage"].endswith("Chaos.Terminal.ClientTick")]),
                      "render_tick_cpu":stats([r["cpu_ns"] for r in frames if r["stage"]=="RenderTick"]),
                      "terminal_shell_cpu":stats([r["cpu_ns"] for r in frames if r["stage"].endswith("Chaos.Terminal.Shell")]),
                      "terminal_shell_gpu":stats([r["gpu_ns"] for r in frames if r["stage"].endswith("Chaos.Terminal.Shell") and int(r["gpu_ns"])>=0]),
                      "archive_gpu":stats([r["gpu_ns"] for r in frames if r["stage"].endswith("Chaos.Terminal.ArchiveTarget") and int(r["gpu_ns"])>=0]),
                      "mesh_gpu":stats([r["gpu_ns"] for r in frames if r["stage"].endswith("Chaos.Terminal.Structure") and int(r["gpu_ns"])>=0]),
                      "terminal_preview_gpu":stats([r["gpu_ns"] for r in frames if r["stage"].endswith("Chaos.Terminal.Observation") and int(r["gpu_ns"])>=0]),
                      "device_total_vram_peak_MiB":max(vram,default=None)}
    uploads={}
    for label in ("MeshUpload","SliceUpload"):
        rows=[r for r in data if r["stage"].endswith("Chaos.Terminal."+label)]
        uploads[label]={"cpu":stats([r["cpu_ns"] for r in rows]),"gpu":stats([r["gpu_ns"] for r in rows if int(r["gpu_ns"])>=0])}
    shots={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in (folder/"screenshots").glob("chaos-terminal-*.png")}
    return {"inputs":json.loads((folder/"terminal-inputs.json").read_text(encoding="utf8")),"windows":result,"buffer_uploads":uploads,"screenshots":shots,
            "frame_state":dict(re.findall(r"\[CHAOS-TERMINAL\] FRAME ([a-z0-9x-]+) ([^\r\n]+)",log)),
            "notes":"ArchiveTarget includes Structure GPU work; never add the nested timers. FrameStartInterval is application cadence, not display FPS. RenderTick is client render tick, not integrated-server tick. VRAM is device-wide."}
if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("folder",type=Path);a=p.parse_args()
    print(json.dumps(report(a.folder),indent=2,ensure_ascii=False))
