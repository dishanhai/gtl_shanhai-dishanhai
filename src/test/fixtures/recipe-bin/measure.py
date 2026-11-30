"""Report disk layout and extract real Forge reload samples from isolated instance logs."""

import argparse
import csv
import json
import re
import struct
import zipfile
import zlib
from pathlib import Path

ARCHIVE = "data/gt_shanhai/recipe_binary/recipes.bin"


def deflate_size(data):
    compressor = zlib.compressobj(6, zlib.DEFLATED, -15)
    return len(compressor.compress(data) + compressor.flush())


def index_size(value):
    return max(1, (value.bit_length() + 6) // 7)


def inline_string(value):
    size = len(value.encode("utf-8"))
    return index_size(size) + size


def inline_tree(value):
    if isinstance(value, list):
        return 1 + index_size(len(value)) + sum(map(inline_tree, value))
    if isinstance(value, dict):
        return 1 + index_size(len(value)) + sum(inline_string(key) + inline_tree(item) for key, item in value.items())
    if value is None or isinstance(value, bool):
        return 1
    return 1 + inline_string(str(value))


def disk(jar):
    with zipfile.ZipFile(jar) as zipped:
        entries = zipped.infolist()
        recipes = [entry for entry in entries if re.fullmatch(r"data/[^/]+/recipes/.+\.json", entry.filename)]
        archive = zipped.read(ARCHIVE)
        _, version, directory, payload, count, pool_count = struct.unpack_from(">6I", archive)
        assert version == 1
        pool = []
        position = 24
        for _ in range(pool_count):
            size = 0
            for shift in range(0, 21, 7):
                value = archive[position]
                position += 1
                size |= (value & 127) << shift
                if value < 128:
                    break
            pool.append(archive[position:position + size].decode("utf-8"))
            position += size
        assert position == directory
        sources = []
        for i in range(count):
            _, source, _, _, _, _ = struct.unpack_from(">6I", archive, directory + 56 * i)
            namespace, path = pool[source].split(":", 1)
            sources.append(zipped.getinfo(f"data/{namespace}/{path}"))
        aggregate = b"\n".join(zipped.read(source) for source in sources)
        trees = [json.loads(zipped.read(source)) for source in sources]
        compact = b"\n".join(json.dumps(tree, ensure_ascii=False, separators=(",", ":")).encode() for tree in trees)
        archive_entries = [entry for entry in entries if entry.filename.startswith("data/gt_shanhai/recipe_binary/")]
        offsets = {entry.filename: (entries[i + 1].header_offset if i + 1 < len(entries) else zipped.start_dir)
                   for i, entry in enumerate(entries)}
        added = sum(offsets[entry.filename] - entry.header_offset + 46 + len(entry.filename.encode())
                    + len(entry.extra) + len(entry.comment) for entry in archive_entries)
        return dict(jar=jar.name, jar_bytes=jar.stat().st_size, jar_added_bytes=added, recipe_json=len(recipes),
                    all_json_entry_compressed=sum(entry.compress_size for entry in recipes), archived=count,
                    archived_json_entry_compressed=sum(entry.compress_size for entry in sources),
                    aggregate_json_bytes=len(aggregate), aggregate_json_deflated=deflate_size(aggregate),
                    compact_json_bytes=len(compact), compact_json_deflated=deflate_size(compact),
                    archive_raw=len(archive), archive_deflated=zipped.getinfo(ARCHIVE).compress_size,
                    string_pool_bytes=directory - 24, string_count=pool_count, directory_bytes=payload - directory,
                    tree_payload_without_pool_bytes=sum(map(inline_tree, trees)),
                    record_offset_and_length_bytes=count * 8, payload_bytes=len(archive) - 4 - payload)


def timings(targets, output):
    rows = []
    for target in targets:
        for line in target.read_text(encoding="utf-8", errors="replace").splitlines():
            match = re.search(r"\bGTRB (scan|apply|winning recipe resources by pack) |\[GTRB-QA] ", line)
            if not match:
                diagnostic = re.search(r"Cannot read (?:local GT recipe cache|embedded GT recipe archive).*|(Total time to load game and open world was ([\d.]+) seconds)", line)
                if diagnostic:
                    rows.append(dict(log=target.name, time=line[:line.find("]") + 1],
                                     event="startup" if diagnostic[2] else "fallback", raw=diagnostic[0],
                                     endToEndSeconds=diagnostic[2] or ""))
                continue
            message = line[match.end():]
            fields = [] if match[1] == "winning recipe resources by pack" else re.findall(
                r"(\w+)=(-?\d+|true|false|\w[\w:/.-]*)\b", message)
            rows.append(dict(log=target.name, time=line[:line.find("]") + 1],
                             event=match[1] or "qa", raw=message, **dict(fields)))
    fields = list(dict.fromkeys(key for row in rows for key in row))
    with output.open("w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--logs", type=Path, nargs="+")
    parser.add_argument("--csv", type=Path, default=Path("recipe-bin-samples.csv"))
    args = parser.parse_args()
    print(json.dumps(disk(args.jar), indent=2))
    if args.logs:
        timings(args.logs, args.csv)
