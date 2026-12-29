"""Check the Shanhai chapter, optionally comparing it to an original FTB export."""

import argparse
import json
import re
from collections import Counter
from pathlib import Path

DEFAULT = Path(__file__).resolve().parents[1] / "overrides/config/ftbquests/quests/chapters/dishanhai_ftb.snbt"
STAGES = "ULV LV MV HV EV IV LuV ZPM UV UHV UEV UIV UXV OpV MAX MAX+".split()
LINK = re.compile(r"\[([^\[\]\n]{1,100})\]\(quest:([A-F0-9]{16})\)")
# Only match quest-level copy in the tab-indented FTB export, never reward or task data.
COPY = re.compile(r'^\t{3}(subtitle|description): (\[\n(?:\t{4}"[^\n]*"\n)*\t{3}\]|[^\n]+)\n', re.M)
BLOCK = re.compile(r"^\t\t\{\n(.*?)^\t\t\}\n", re.M | re.S)

SPONSORS = "4A499BD498AD812E"
THANKS = "4F88B2ED2F50E12D"
AFDIAN = ("open_url", "https://afdian.com/a/dishanhai?utm_source=copylink&utm_medium=link")
SPONSOR_EVENTS = {
    THANKS: [("change_page", SPONSORS), AFDIAN],
    SPONSORS: [
        AFDIAN,
        ("change_page", "5542998A1BAF5C30"),
        ("change_page", "336D2B793DC59A00"),
        ("change_page", "27471053CA8403CB"),
        ("change_page", "481D14698A70B7C1"),
        ("change_page", THANKS),
    ],
}
ICON = (
    '\t\t\ticon: {\n'
    '\t\t\t\tCount: 1\n'
    '\t\t\t\tid: "ftbquests:custom_icon"\n'
    '\t\t\t\ttag: {\n'
    '\t\t\t\t\tIcon: "gt_shanhai:textures/gui/ftbq/sponsor_star.png"\n'
    '\t\t\t\t}\n'
    '\t\t\t}\n'
)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def quests(text):
    header, body = text.split("\n\tquests: [\n")
    body, footer = re.split(r"^\t\]\n", body, maxsplit=1, flags=re.M)
    blocks = list(BLOCK.finditer(body))
    require(len(blocks) == 397 and "".join(m[0] for m in blocks) == body, "expected 397 FTB quest blocks")
    rows = {}
    for match in blocks:
        block = match[1]
        (uid,) = re.findall(r'^\t{3}id: "([A-F0-9]{16})"$', block, re.M)
        require(uid not in rows, f"{uid}: duplicate quest ID")
        fields = COPY.findall(block)
        data = dict(fields)
        require(len(data) == len(fields), f"{uid}: duplicate text field")
        raw = data.get("description", "[]")
        require(raw.startswith("[") and raw.endswith("]"), f"{uid}: expected a description list")
        lines = [json.loads(line) for line in raw[1:-1].strip().splitlines()]
        subtitle = json.loads(data.get("subtitle", '""'))
        require(all(isinstance(s, str) for s in [subtitle, *lines]), f"{uid}: expected strings")
        rows[uid] = block, subtitle, lines
    # Preserve all other fields, including chapter artwork, quest order and nested titles.
    return rows, (header, COPY.sub("", body), footer)


def pre_sponsor_layout(rows, fixed):
    """Undo only the three approved layout edits for comparison with R3/R4."""
    header, body, footer = fixed
    banner = '\t\t\timage: "gt_shanhai:textures/gui/ftbq/sponsor_banner.png"\n'
    title = '\t\t\ttitle: "赞助者专区"\n'
    require(header.count(banner) == 1, "expected one sponsor banner")
    require(SPONSORS in rows, "missing sponsor quest")
    block = COPY.sub("", rows[SPONSORS][0])
    require(block.count(title) == 1, "wrong sponsor title")
    require(ICON + f'\t\t\tid: "{SPONSORS}"\n' in block, "wrong sponsor icon")
    header = header.replace(banner, '\t\t\timage: "dishanhai:textures/gui/ftbq_r2/credits.png"\n')
    previous = block.replace(ICON, "", 1).replace(title, '\t\t\ttitle: "赞助与贡献"\n')
    return header, body.replace(block, previous, 1), footer


def check_text(uid, line):
    # FCS palette prefixes and literal examples are not Minecraft colour spans.
    text = re.sub(r"^&\+?\$[\^?]*\w+-", "", line)
    text = re.sub(r"\x60[^\x60]+\x60", "", text)
    require("\x60" not in text and text.count("**") % 2 == 0, f"{uid}: unmatched markup in {line}")
    text = re.sub(r"(?:&[0-9a-fk-o])+[^&]+&r", "", text)
    require("&" not in text and "§" not in line, f"{uid}: invalid or unclosed colour in {line}")


def navigation(uid, lines, original=False):
    """Keep actions and macro positions in reading order, even across merged lines."""
    events = []
    for line in lines:
        if line == "{@pagebreak}" or re.fullmatch(r"\{image:[^{}]+\}", line):
            events.append(("macro", line))
        elif line.startswith("{"):
            click = json.loads(line)["clickEvent"]
            action, value = click["action"], click["value"]
            if action == "open_url":
                require(isinstance(value, str) and value.startswith(("http://", "https://")), f"{uid}: bad URL")
            else:
                require(original and action == "change_page", f"{uid}: bad action {action}")
            events.append((action, value))
        else:
            if not original:
                check_text(uid, line)
            for label, target in LINK.findall(line):
                require(label.strip(), f"{uid}: empty link label")
                events.append(("change_page", target))
            require("quest:" not in LINK.sub("", line), f"{uid}: malformed quest link in {line}")
    return events


def check(text, baseline=None):
    rows, fixed = quests(text)
    previous = pre_sponsor_layout(rows, fixed)
    if baseline is not None:
        old, old_fixed = quests(baseline)
        legacy = old_fixed == previous
        require(legacy or fixed == old_fixed, "unexpected changes outside quest subtitle/description")

    routes, links = {}, {}
    totals = Counter()
    for uid, (block, subtitle, lines) in rows.items():
        require(any(s.strip() and s != "{@pagebreak}" for s in lines), f"{uid}: empty description")
        check_text(uid, subtitle)
        events = navigation(uid, lines)
        if uid in SPONSOR_EVENTS:
            require(events == SPONSOR_EVENTS[uid], f"{uid}: changed sponsor navigation")
        if baseline is not None:
            preserved = events
            if legacy and uid in SPONSOR_EVENTS:
                preserved = events[1:] if uid == THANKS else []
            require(preserved == navigation(uid, old[uid][2], original=True), f"{uid}: changed links, images or pages")
        totals.update(action for action, _ in events)
        links[uid] = [value for action, value in events if action == "change_page"]
        for target in links[uid]:
            require(target in rows, f"{uid}: missing quest {target}")

        stage = re.search(r'^\t{4}title: "确认 ([A-Za-z+]+) 路线"$', block, re.M)
        if stage:
            require(stage[1] not in routes, f"{uid}: duplicate stage {stage[1]}")
            require(any(s.startswith("1. ") for s in lines), f"{uid}: no route steps")
            routes[stage[1]] = uid
        if re.search(r'^\t{3}title: "星门 · 四项前置"$', block, re.M):
            require("星门" not in routes, f"{uid}: duplicate star gate")
            routes["星门"] = uid

    for target in re.findall(r'^\t+(?:autofocus_id|linked_quest): "([^"]+)"$', fixed[0], re.M):
        require(target in rows, f"missing chapter destination {target}")
    require(set(routes) == {*STAGES, "星门"}, "expected all 16 voltage stages and the star gate")
    for stage, dest in zip(STAGES, STAGES[1:] + ["星门"]):
        require(routes[dest] in links[routes[stage]], f"{stage}: missing route to {dest}")
    require(totals["change_page"] == 284 and totals["open_url"] == 18, f"unexpected link totals: {totals}")
    return (f"{len(rows)} quests, {len(routes) - 1} stages, "
            f"{totals['change_page']} internal links, {totals['open_url']} external links")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("chapter", nargs="?", type=Path, default=DEFAULT)
    parser.add_argument("--baseline", type=Path, help="original chapter before editing text")
    args = parser.parse_args()
    try:
        baseline = args.baseline.read_text(encoding="utf-8") if args.baseline else None
        result = check(args.chapter.read_text(encoding="utf-8"), baseline)
    except (OSError, ValueError, KeyError, TypeError) as exc:
        parser.error(str(exc))
    print(f"OK: {result}" + (", baseline matched" if baseline is not None else ""))


if __name__ == "__main__":
    main()
