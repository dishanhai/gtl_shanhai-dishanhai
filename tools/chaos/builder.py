"""Read and render the exported structures in the running Builder MCP editor."""

import argparse
import base64
import json
from pathlib import Path
from urllib.request import Request, urlopen


class Builder:
    def __init__(self, url):
        self.url = url
        self.headers = {"Accept": "application/json, text/event-stream", "Content-Type": "application/json"}
        self.rpc("initialize", {"protocolVersion": "2025-03-26", "capabilities": {},
                               "clientInfo": {"name": "gtsh-chaos", "version": "1"}})
        self.rpc("notifications/initialized", notification=True)

    def rpc(self, method, params=None, notification=False):
        request = {"jsonrpc": "2.0", "method": method}
        if not notification:
            request["id"] = 1
        if params is not None:
            request["params"] = params
        with urlopen(Request(self.url, json.dumps(request).encode(), self.headers), timeout=150) as response:
            if response.headers.get("Mcp-Session-Id"):
                self.headers["Mcp-Session-Id"] = response.headers["Mcp-Session-Id"]
            response_type = response.headers.get_content_type()
            data = response.read().decode("utf-8")
        if notification:
            return None
        if response_type == "text/event-stream":
            data = "\n".join(line[6:] for line in data.split("\n") if line.startswith("data: {"))
        reply = json.loads(data)
        if "error" in reply:
            raise RuntimeError(reply["error"])
        return reply["result"]

    def call(self, name, **args):
        result = self.rpc("tools/call", {"name": name, "arguments": args})
        if result.get("isError"):
            raise RuntimeError(f"{name}: {result['content']}")
        return result

    def open(self, path, expected):
        self.call("open_project", path=str(path.resolve()))
        scene = self.call("get_scene")["structuredContent"]
        if scene["blockCount"] != expected or Path(scene["path"]) != path.resolve():
            raise RuntimeError(f"incorrect Builder scene: {scene}")
        return scene

    def view(self, folder, name, **camera):
        self.call("set_camera", **camera)
        screen = self.call("capture_screenshot", width=1600, transparent=True)
        image = next(block for block in screen["content"] if block["type"] == "image")
        (folder / f"{name}.png").write_bytes(base64.b64decode(image["data"]))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--url", default="http://127.0.0.1:38741/mcp")
    parser.add_argument("--stages", action="store_true")
    parser.add_argument("--view-stage", type=int, choices=range(1, 9))
    parser.add_argument("--view-quadrant", choices=("00", "01", "10", "11"))
    parser.add_argument("--preset", default="standard", choices=("small", "standard", "full"))
    args = parser.parse_args()
    stats = json.loads((args.folder / f"{args.preset}-statistics.json").read_text(encoding="utf-8"))
    client = Builder(args.url)
    stem = f"chaos-{args.preset}"
    drawing = args.folder / "builder"
    drawing.mkdir(exist_ok=True)
    full = args.folder / f"{stem}.litematic"
    if args.stages:
        for stage, count in stats["stages"].items():
            if stage == "3":
                continue
            name = f"{stem}-s{int(stage):02}"
            current = client.open(args.folder / f"{name}.litematic", count)
            client.view(drawing, name, preset="isometric", projection="orthographic")
            print(name, current["blockCount"], flush=True)
        import nbtlib
        for path in sorted(args.folder.glob(f"{stem}-s03-octant-*.litematic")):
            count = int(nbtlib.load(path)["Metadata"]["TotalBlocks"])
            client.open(path, count)
            client.view(drawing, path.stem, preset="isometric", projection="orthographic")
            print(path.stem, count, flush=True)
    if args.view_quadrant:
        import nbtlib
        stem += f"-assembled-q{args.view_quadrant}"
        path = args.folder / f"{stem}.litematic"
        count = int(nbtlib.load(path)["Metadata"]["TotalBlocks"])
        current = client.open(path, count)
    elif args.view_stage is not None:
        stem += f"-s{args.view_stage:02}"
        current = client.open(args.folder / f"{stem}.litematic", stats["stages"][str(args.view_stage)])
    else:
        current = client.open(full, stats["solid_blocks"])
    print(json.dumps(current, ensure_ascii=True), flush=True)
    for name in ("front", "right", "top", "isometric"):
        client.view(drawing, f"{stem}-{name}", preset=name, projection="orthographic")


if __name__ == "__main__":
    main()
