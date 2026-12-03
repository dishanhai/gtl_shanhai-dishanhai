# Author: dishanhai
"""Generate the default Star Lifter research and task maps."""

import argparse
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[3]
CONFIG = ROOT / "src/main/resources/data/gt_shanhai/star_lifter/evolution.json"
REPORT = ROOT / "technical-docs/stellar-research-relationships.md"


def stage_name(index):
    return "Ω" if index == 14 else f"T{index}"


def task_references(condition):
    if isinstance(condition, dict):
        for key, value in condition.items():
            if key == "task":
                yield value
            else:
                yield from task_references(value)
    elif isinstance(condition, list):
        for value in condition:
            yield from task_references(value)


def generate(data):
    technologies = data["technologies"]
    stages = data["stages"]
    tasks = data.get("research_tasks", {})
    repeatable = sum(tech.get("growth", 0) > 0 for tech in technologies.values())
    fixed_cost = sum(int(tech["cost"]) for tech in technologies.values() if not tech.get("growth", 0))
    promotion_cost = sum(int(stage["cost"]) for stage in stages[1:])
    lines = [
        "# 摘星者预设科研与任务关系",
        "",
        "由 `src/build/python/gen_stellar_research_report.py` 从默认演化配置生成。",
        "",
        f"- {len(technologies)} 项科技，含 {repeatable} 项可重复研究。",
        f"- 一次性科研合计 {fixed_cost:,} SRP，{len(stages) - 1} 次晋升合计 {promotion_cost:,} SRP。",
        "",
        "## 科研依赖图",
        "",
        "箭头从前置条件指向受它控制的科技或晋升阶段。",
        "",
        "```mermaid",
        "flowchart LR",
    ]
    for index, stage in enumerate(stages):
        lines.append(f'    S{index}["{stage_name(index)}"]')
        if index:
            lines.append(f'    S{index - 1} --> S{index}')
            lines.append(f'    R_{stage["prerequisite"]} --> S{index}')
    for ident, tech in technologies.items():
        lines.extend((f'    R_{ident}["{ident}"]', f'    S{tech["stage"]} --> R_{ident}'))
        lines.extend(f'    R_{parent} --> R_{ident}' for parent in tech["prerequisites"])
    lines.extend((
        "```", "", "## 科研与默认里程碑", "",
        "| 科技 ID | 阶段 | 基础 SRP | 费用增长因子 | 里程碑 |",
        "| --- | --- | ---: | ---: | --- |",
    ))
    for ident, tech in technologies.items():
        lines.append(f'| `{ident}` | {stage_name(tech["stage"])} | {int(tech["cost"]):,} | '
                     f'{tech.get("growth", 0) or "—"} | `gt_shanhai:research/{ident}` |')
    lines.extend((
        "", "## 晋升任务", "",
        "| 目标 | 关联科技 | 晋升里程碑（MILESTONE） | 结构认证（PARALLEL） |",
        "| --- | --- | --- | --- |",
    ))
    for index, stage in enumerate(stages[1:], 1):
        lines.append(f'| {stage_name(index)} | `{stage["prerequisite"]}` | '
                     f'`gt_shanhai:promotion/{index}` | `gt_shanhai:certification/{index}` |')
    lines.extend((
        "", "## 任务关联图", "",
        "科研里程碑和晋升任务按上表应用相同的关联规则。以下展开数据配置中的任务。",
        "", "```mermaid", "flowchart LR",
        '    research["每项科研"] -->|MILESTONE| milestone["对应科研里程碑"]',
        '    promotion["每项晋升前置科研"] -->|MILESTONE| promotion_task["对应晋升里程碑"]',
        '    promotion -->|PARALLEL| certification["对应结构认证"]',
    ))
    task_nodes = {ident: f'T{index}' for index, ident in enumerate(tasks)}
    for ident, definition in tasks.items():
        node = task_nodes[ident]
        lines.append(f'    {node}["{ident}"]')
        for research, relation in definition["bindings"].items():
            lines.append(f'    R_{research}["{research}"] -->|{relation}| {node}')
        for dependency in task_references(definition["condition"]):
            if dependency not in task_nodes:
                task_nodes[dependency] = f'T{len(task_nodes)}'
                lines.append(f'    {task_nodes[dependency]}["{dependency}"]')
            lines.append(f'    {task_nodes[dependency]} -->|条件| {node}')
    lines.extend(("```", "", "| 配置任务 | 条件 |", "| --- | --- |"))
    for ident, definition in tasks.items():
        lines.append(f'| `{ident}` | `{json.dumps(definition["condition"], ensure_ascii=False)}` |')
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="fail if the checked-in report is stale")
    options = parser.parse_args()
    rendered = generate(json.loads(CONFIG.read_text(encoding="utf-8")))
    if options.check:
        if not REPORT.exists() or REPORT.read_text(encoding="utf-8") != rendered:
            parser.exit(1, "Stellar research report is stale. Run this script without --check.\n")
    else:
        REPORT.write_text(rendered, encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
