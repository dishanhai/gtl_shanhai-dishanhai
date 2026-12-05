"""Export the orbital construction predicates as a GTBSS symbol grid."""

import json
import string


def write_structure(model, bounds, path):
    origin = [-low for low, _ in bounds]
    width, height, depth = (high - low + 1 for low, high in bounds)
    rows = [[" " * width] * height for _ in range(depth)]
    changed = {}

    symbols = iter(string.ascii_letters + string.digits)
    next_extended = 0xE000
    entries = {}
    predicates = {" ": {"type": "any"}}
    palette = {}

    def assign(position, state, stage, module):
        nonlocal next_extended
        key = state, stage, module
        symbol = entries.get(key)
        if symbol is None:
            symbol = next(symbols, None)
            if symbol is None:
                symbol = chr(next_extended)
                next_extended += 1
            entries[key] = symbol
            name, _, properties = state.partition("[")
            block = {"Name": name}
            if properties:
                block["Properties"] = dict(pair.split("=") for pair in properties[:-1].split(","))
            palette[symbol] = block
            predicates[symbol] = {"type": "air" if stage == 9 else "block", "stage": stage, "module": module}

        x, y, z = (value + offset for value, offset in zip(position, origin))
        if (z, y) not in changed:
            changed[z, y] = list(rows[z][y])
        changed[z, y][x] = symbol

    for position, (_, material, module, _) in sorted(model.cells.items()):
        assign(position, model.palette[material][0], model.parts[module], module)
    for position, module in sorted(model.air.items()):
        assign(position, "minecraft:air", 9, module)
    for (z, y), row in changed.items():
        rows[z][y] = "".join(row)

    controller = [value + offset for value, offset in zip(model.anchors["controller"][0], origin)]
    path.parent.mkdir(parents=True, exist_ok=True)
    metadata = {"format_version": 1, "id": "gt_shanhai:chaos_orbital",
                "DataVersion": model.assembly["data_version"], "size": [width, height, depth],
                "origin": origin, "controller": controller, "palette": palette, "predicates": predicates}
    with path.open("w", encoding="utf-8", newline="\n") as output:
        output.write(json.dumps(metadata, ensure_ascii=False, indent=2)[:-2] + ',\n  "aisles": [\n')
        for z, layer in enumerate(rows):
            if z:
                output.write(",\n")
            output.write("    [\n")
            output.write(",\n".join("      " + json.dumps(row, ensure_ascii=False) for row in layer))
            output.write("\n    ]")
        output.write("\n  ]\n}\n")
