"""Encode the two actual Forge captures with their synchronized server receipts."""
import argparse
import csv
import json
from pathlib import Path
import subprocess

import imageio_ffmpeg
from PIL import Image, ImageDraw, ImageFont


def read_log(log):
    events, frames, server = [], {}, []
    for line in log.read_text(encoding="utf-8", errors="replace").splitlines():
        if "[DYSON] " in line:
            events.append(line.rsplit("[DYSON] ", 1)[1])
        if "[DYSON-SERVER-FRAME] " in line:
            server.append(line.rsplit("[DYSON-SERVER-FRAME] ",1)[1].split(","))
        if "[DYSON-FRAME] " not in line:
            continue
        name,tick,state,active,quanta,speed,deployment,latch = line.rsplit("[DYSON-FRAME] ", 1)[1].split(",")
        frames[name] = dict(frame=name,tick=int(tick),state=state,active=int(active),quanta=int(quanta),
                            speed=float(speed),deployment=float(deployment),latch=float(latch))
    return events, frames, server


def encode(folder, scene, records, output, ffmpeg):
    width, height = 1152, 720
    frames = sorted((row for name,row in records.items() if name.startswith("dyson-"+scene)), key=lambda row: row["frame"])
    if len(frames)<100:
        raise ValueError(f"Missing recorded frames for {scene}: {len(frames)}")
    paths = [(folder/(row["frame"]+".png"),row) for row in frames]
    if any(not p.is_file() for p,_ in paths):
        raise ValueError(f"Forge did not flush every {scene} screenshot")
    with (output/(scene+".csv")).open("w",encoding="utf-8",newline="") as table:
        writer=csv.DictWriter(table,fieldnames=tuple(frames[0]))
        writer.writeheader()
        writer.writerows(frames)
    target=output/(scene+".mp4")
    cmd=[ffmpeg,"-hide_banner","-loglevel","error","-n","-f","rawvideo","-pix_fmt","rgb24","-s",
         f"{width}x{height}","-r","10","-i","pipe:0","-c:v","libx264","-threads","4","-pix_fmt","yuv420p",
         "-crf","18","-movflags","+faststart",str(target)]
    font=ImageFont.load_default(size=17)
    with subprocess.Popen(cmd,stdin=subprocess.PIPE) as child:
        for file,row in paths:
            with Image.open(file) as source:
                image=source.convert("RGB").resize((width,height),Image.Resampling.LANCZOS)
            if scene=="transfer":
                text=f'{row["state"].upper()}    admitted routes {row["active"].bit_count()} / 24    delivered {row["quanta"]} q'
            else:
                text=f'{row["state"].upper()}    speed {row["speed"]:.3f}    wing {row["deployment"]:.3f}    latch open {row["latch"]:.3f}'
            draw=ImageDraw.Draw(image)
            draw.rectangle((0,height-34,width,height),fill=(9,12,19))
            draw.text((12,height-27),text+f'    tick {row["tick"]}',font=font,fill=(237,244,249))
            child.stdin.write(image.tobytes())
        child.stdin.close()
        if child.wait()!=0:
            raise RuntimeError(f"Could not encode {scene}")
    subprocess.run([ffmpeg,"-hide_banner","-loglevel","error","-i",str(target),"-f","null","-"],check=True)
    return frames


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("instance",type=Path)
    parser.add_argument("output",type=Path)
    args=parser.parse_args()
    args.output.mkdir(parents=True,exist_ok=True)
    events,frames,server=read_log(args.instance.with_suffix(".log"))
    assert any(event.startswith("COMPLETE") for event in events)
    with (args.output/"server.csv").open("w",encoding="utf-8",newline="") as table:
        writer=csv.writer(table)
        writer.writerow(("offset","tick","state","active","quanta","phase","innerPhase","speed","deployment","latch"))
        writer.writerows(server)
    assert any(0<float(r[9])<1 and float(r[7])==0 and float(r[8])==0 for r in server)
    exe=imageio_ffmpeg.get_ffmpeg_exe()
    lengths={}
    lock_frames=[]
    for scene in ("transfer","lock"):
        data=encode(args.instance/"screenshots",scene,frames,args.output,exe)
        lengths[scene]={"frames":len(data),"firstTick":data[0]["tick"],"lastTick":data[-1]["tick"]}
        if scene=="transfer":
            assert {0,23,24} <= {r["active"].bit_count() for r in data}
        else:
            lock_frames=data
            assert any(0<r["latch"]<1 and r["deployment"]==0 and r["speed"]==0 for r in data)
            assert any(r["latch"]==1 and r["deployment"]>.5 for r in data)
            assert any(r["latch"]==0 and r["deployment"]==0 and r["quanta"]==0 for r in data)
    sequence=[r for r in lock_frames if r["state"]=="expansion_sync" and r["deployment"]==0 and r["speed"]==0]
    if sequence:
        box=Image.new("RGB",(960,330),(9,12,19))
        labels=ImageDraw.Draw(box)
        for i,opening in enumerate((0,.5,1)):
            row=min(sequence,key=lambda r:abs(r["latch"]-opening))
            with Image.open(args.instance/"screenshots"/(row["frame"]+".png")) as raw:
                w,h=raw.size
                pin=raw.crop((int(.39*w),int(.39*h),int(.61*w),int(.72*h))).resize((320,300),Image.Resampling.LANCZOS)
            box.paste(pin,(320*i,0))
            labels.text((320*i+12,308),f'tick {row["tick"]}  latch {row["latch"]:.2f}  wing 0',fill=(237,244,249))
        box.save(args.output/"latch-stroke.png")
    (args.output/"receipts.json").write_text(json.dumps({"events":events,"clips":lengths,"serverSamples":len(server)},indent=2),encoding="utf-8")
    print(lengths)


if __name__=="__main__":
    main()
