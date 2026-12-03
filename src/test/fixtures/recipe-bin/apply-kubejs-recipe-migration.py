"""Add the version-aware BIN handoff to a GTSH pack's deconstruction script."""

import argparse
from pathlib import Path


DISCOVER = (
    b"    var migratedGTSHRecipe = null\n"
    b"    try { migratedGTSHRecipe = RecipeModAPI.hasMigratedKubeJsRecipe } catch (ignored) {}\n"
)
GUARD = (
    b"        // A local SD_EXTRA override still wins. Old GTSH JARs keep registering the full table.\n"
    b"        if (!ex && migratedGTSHRecipe && migratedGTSHRecipe(J.id.replace(':', ':' + T + '/'))) continue\n"
)
ORE_GUARD = (
    b"        if (migratedGTSHRecipe && migratedGTSHRecipe(OJ.id.replace(':', ':' + T + '/'))) continue\n"
)
SYMBOL_GUARD = (
    b"        try { if (RecipeModAPI.hasMigratedKubeJsRecipe(rid.replace(':', ':' + T + '/'))) continue } catch (ignored) {}\n"
)
EXTRA = b"    var EXTRA = (typeof SD_EXTRA !== 'undefined' && SD_EXTRA) ? SD_EXTRA : {}"
OVERRIDE = b"        var ex = EXTRA[J.id] || EXTRA[J.id.replace(/_dust$/, '').replace(/_fluid$/, '')]"
ORE_ROW = b"        var OJ = ORE_JOBS[oj]"
SYMBOL_ROW = b"        var rid = 'shanhai:deconstruct/' + J.name"


def migrate(source: bytes) -> bytes:
    if (b"var migratedGTSHRecipe" in source) != (b"if (!ex && migratedGTSHRecipe" in source):
        raise ValueError("An incomplete migration guard already exists")
    newline = b"\r\n" if b"\r\n" in source else b"\n"
    for anchor, insertion in ((EXTRA, DISCOVER), (OVERRIDE, GUARD), (ORE_ROW, ORE_GUARD),
                              (SYMBOL_ROW, SYMBOL_GUARD)):
        insertion = insertion.replace(b"\n", newline)
        if insertion in source:
            continue
        anchor += newline
        if source.count(anchor) != 1:
            raise ValueError(f"Expected one matching section: {anchor.rstrip().decode()}")
        source = source.replace(anchor, anchor + insertion, 1)
    return source


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("script", type=Path)
    args = parser.parse_args()
    original = args.script.read_bytes()
    patched = migrate(original)
    if patched != original:
        args.script.write_bytes(patched)
    print("BIN handoff installed" if patched != original else "BIN handoff already installed")
