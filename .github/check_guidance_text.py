"""Check built-in GTSH guidance resources before compilation."""

import json
import re
from collections import Counter, defaultdict
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
ASSETS = Path("src/main/resources/assets/gt_shanhai")
LOCALES = ("en_us", "zh_cn", "zh_tw")
STELLAR = "gt_shanhai.star_lifter."
TRAINING = STELLAR + "terminal.training."
RECOGNITION = "gt_shanhai.engineering.recognition."
HUMANISTIC_TOPICS = (
    "dignity", "knowledge", "labor", "freedom", "responsibility", "resilience", "rest",
    "future", "heritage", "ethics", "farewell",
)
HUMANISTIC_DOCUMENTS = {
    "humanistic_declaration": ("UUG-HUMANISTIC-DECLARATION", (
        "declaration-cover", "preamble", "life", "freedom", "knowledge", "labor", "failure", "technology",
        "civilization", "time", "history", "future", "to-members",
    )),
    "civilization_values": ("UUG-CIVILIZATION-VALUES", (
        "overview", "dignity", "freedom", "knowledge", "exploration", "labor", "responsibility", "equality",
        "failure", "time", "humility", "inheritance", "service",
    )),
}
REQUIRED_PREFIXES = (
    "gt_shanhai.ukn.", "gt_shanhai.civilization.", "gt_shanhai.brand.",
    "gt_shanhai.primordial.engine.", "gt_shanhai.humanistic.", RECOGNITION, TRAINING, STELLAR + "jade.",
    "gt_shanhai.shop.welcome.", "gt_shanhai.shop.toolbar.", "gt_shanhai.shop.hint.",
    "gt_shanhai.shop.operation_guide.", "gt_shanhai.saveedit.close.", "gt_shanhai.saveedit.status.",
    "gt_shanhai.jade.workshop.", "gt_shanhai.jade.ae_network.", "gt_shanhai.jade.self_synthesis.",
    "gt_shanhai.jade.matter_copier.", "gt_shanhai.jade.containment.", "gt_shanhai.jade.hub.",
    "gt_shanhai.jade.primordial.", "gt_shanhai.jade.nine_industrial.", "gt_shanhai.jade.structure.",
    STELLAR + "terminal.evolution.orientation.", STELLAR + "terminal.evolution.cert.",
    STELLAR + "terminal.evolution.tech.",
)
TERMS = {
    "block.gt_shanhai.star_lifter": ("Star Harvester", "摘星者", "摘星者"),
    "block.gt_shanhai.star_lifter_terminal.dossier.english": ("Star Harvester Service Node Casing",) * 3,
    "block.gt_shanhai.aetherophasic_engine_preview": ("Aetherophasic Engine", "以太相引擎", "以太相引擎"),
    "gt_shanhai.brand.group": ("Universe United Group", "寰宇联合集团", "寰宇聯合集團"),
    "gt_shanhai.brand.heavy_industries": ("Universe United Heavy Industries", "寰宇联合重工", "寰宇聯合重工"),
    "gt_shanhai.brand.imagination_technology": ("Imagination Technology Center", "空想技术中心", "空想技術中心"),
    "gt_shanhai.brand.stellar_engineering": ("Stellar Engineering Department", "恒星工程部", "恆星工程部"),
    "gt_shanhai.ukn.nexus.name": ("Universal Knowledge Nexus", "全域知识中枢", "全域知識中樞"),
}
FORMAT = re.compile(r"%%|%(?:(\d+)\$)?([a-zA-Z])")
BROKEN_INDEX = re.compile(r"%\d+\$|%\$")
IMMERSIVE_IDENTITY = r"玩家|用[户戶](?!端)|冒[险險]者|挑[战戰]者"
IDENTITY = re.compile(r"[你妳]|" + IMMERSIVE_IDENTITY)
VOICE = re.compile(IDENTITY.pattern + r"|[！!]")
TERM_VARIANT = re.compile(r"\b(?:Star Lifter|Cosmos Union|Universal United|Imaginary Technology Center)\b", re.I)
LITERAL_COMPONENT_KEY = re.compile(r'\bComponent\.translatable\s*\(\s*"((?:gt_shanhai|gui\.gt_shanhai)\.[\w.]+)"(?!\s*\+)')
SAVEEDIT_CLOSE_KEY = re.compile(r'\bShanhaiSaveEditText\.text\(\s*"(gt_shanhai\.saveedit\.close\.[a-z_]+)"')
RECOGNITION_EVENT = re.compile(
    r'^\s+[A-Z_]+\("([a-z_]+)",\s*"([a-z_]+)",\s*"([a-z-]+)"(?:,\s*"([a-z_.]+)")?\)[,;]', re.M
)
DOC_REFERENCE = re.compile(r"\b(?:doc|knowledge):gt_shanhai:([a-z0-9_./-]+)(?:#([a-z0-9_.-]+))?")
HEADING = re.compile(r"^#{1,6}\s+.+\{#([a-z0-9_.-]+)\}\s*$", re.M)
GUIDE_DIRECTIVE = re.compile(r'^\s*:::uge:(?:include|svg)\s+.*?\bsrc="(/[\w./-]+)"', re.M)
LIVE_BINDING = re.compile(r"\{\{\s*((?:stellar|guixu)\.[a-z0-9_]+)\b")
RELATIVE_GUIDEME_LINK = re.compile(r"\]\(((?:[\w.-]+/)*[\w.-]+\.(?:md|png))(?:#[\w.-]+)?\)")
GUIDEME_PARENT = re.compile(r"^\s+parent:\s*['\"]?([\w./-]+\.md)\b", re.M)
DOCUMENT_EXTENSIONS = {".md", ".ugm", ".json", ".ugb"}


def read(path):
    return path.read_text(encoding="utf-8-sig")


def unique_pairs(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"duplicate JSON key {key}")
        result[key] = value
    return result


def load(path):
    try:
        return json.loads(read(path), object_pairs_hook=unique_pairs)
    except ValueError as error:
        raise ValueError(f"{path}: {error}") from error


def format_signature(value):
    """Return argument bindings. Allow reordered and repeated indexed arguments."""
    unparsed = FORMAT.sub("", value)
    if BROKEN_INDEX.search(unparsed):
        raise ValueError("malformed indexed format argument")
    automatic_index = 0
    result = set()
    for token in FORMAT.finditer(value):
        if token[0] == "%%":
            continue
        index, conversion = token.groups()
        if index is None:
            automatic_index += 1
            index = automatic_index
        elif int(index) < 1:
            raise ValueError("format argument indices start at 1")
        result.add((int(index), conversion))
    if result and "%" in unparsed:
        raise ValueError("escape literal percent signs as %% in templates")
    return result


def referenced_keys(root, assets):
    """Collect explicit keys and the defaults defined by StellarTrainingCourse."""
    result = defaultdict(set)

    def add(key, source):
        result[key].add(source.relative_to(root).as_posix())

    for topic in ("stellar_orientation", "stellar_training"):
        for source in (assets / topic).rglob("*.json"):
            course = load(source)
            for step in course.get("steps", []):
                add(step["title"], source)
                add(step["description"], source)
            for lesson in course.get("lessons", []):
                prefix = TRAINING + "lesson." + lesson["id"]
                add(lesson.get("title") or prefix + ".title", source)
                add(lesson.get("description") or prefix + ".body", source)
                for goal in lesson["goals"]:
                    add(goal.get("title") or TRAINING + "goal." + goal["event"].lower(), source)
                    for hint in goal.get("hints") or [TRAINING + "hints." + type_ for type_ in ("system", "condition", "location", "demo")]:
                        add(hint, source)
    for source in (assets / "engineering/civilization").rglob("*.json"):
        for entry in load(source)["entries"]:
            for suffix in ("", ".body"):
                add("gt_shanhai.civilization.entry." + entry["key"] + suffix, source)
    catalog = assets / "engineering/catalog.json"
    for archive in load(catalog).get("archives", []):
        if key := archive.get("quote"):
            add(key, catalog)
    for source in (root / "src/main/resources/data/gt_shanhai").rglob("star_lifter/evolution.json"):
        for task in load(source).get("research_tasks", {}).values():
            if key := task.get("title"):
                add(key, source)
    recognition = root / "src/main/java/com/dishanhai/gt_shanhai/common/machine/starlifter/EngineeringRecognition.java"
    if recognition.is_file():
        source = read(recognition)
        events = RECOGNITION_EVENT.findall(source)
        if not events:
            raise ValueError(f"{recognition}: cannot find recognition event IDs and issuers")
        chapters = HUMANISTIC_DOCUMENTS["humanistic_declaration"][1]
        for event, issuer, chapter, message in events:
            if chapter not in chapters:
                raise ValueError(f"{recognition}: {event} links to unknown declaration chapter {chapter}")
            add(RECOGNITION + event + ".state", recognition)
            add("gt_shanhai.humanistic.message." + message if message else RECOGNITION + event + ".thanks", recognition)
            add(RECOGNITION + "signature." + issuer, recognition)
        for key in re.findall(r'Component\.translatable\(TEXT\s*\+\s*"([a-z_.]+)"[,)]', source):
            add(RECOGNITION + key, recognition)
    for language in ("java", "kotlin"):
        for source in (root / "src/main" / language).rglob("*." + ("kt" if language == "kotlin" else "java")):
            content = read(source)
            for key in LITERAL_COMPONENT_KEY.findall(content):
                if key.startswith(REQUIRED_PREFIXES):
                    add(key, source)
            if source.name == "ShanhaiSaveEditCloseConfirmOverlay.java":
                for key in SAVEEDIT_CLOSE_KEY.findall(content):
                    add(key, source)
    return result


def check_lang(root, assets, errors, review):
    langs = {loc: load(assets / "lang" / f"{loc}.json") for loc in LOCALES}
    used = referenced_keys(root, assets)
    messages = {
        f"gt_shanhai.humanistic.message.{topic}.{length}"
        for topic in HUMANISTIC_TOPICS for length in ("short", "medium", "long")
    }
    keys = set(used) | set(TERMS) | messages | set.union(*(set(lang) for lang in langs.values()))
    legacy_missing = defaultdict(Counter)
    legacy_format = defaultdict(Counter)
    for key in sorted(keys):
        values = [langs[loc].get(key) for loc in LOCALES]
        strict = key in used or key in TERMS or key.startswith(REQUIRED_PREFIXES)
        namespace = ".".join(key.split(".")[:2])
        signatures = {}
        for index, (loc, value) in enumerate(zip(LOCALES, values)):
            if value is None:
                if strict:
                    source = ", ".join(sorted(used.get(key, ())))
                    errors.append(f"lang/{loc}.json {key}: missing translation" + (f" ({source})" if source else ""))
                else:
                    legacy_missing[loc][namespace] += 1
                continue
            if not isinstance(value, str):
                errors.append(f"lang/{loc}.json {key}: expected a string")
                continue
            if key in TERMS and value.casefold() != TERMS[key][index].casefold():
                errors.append(f"lang/{loc}.json {key}: expected official term {TERMS[key][index]!r}")
            if key == RECOGNITION + "signature.stellar_project" and TERMS["gt_shanhai.brand.stellar_engineering"][index] not in value:
                errors.append(f"lang/{loc}.json {key}: use the official Stellar Engineering Department name")
            try:
                signatures[loc] = format_signature(value)
            except ValueError as error:
                if strict:
                    errors.append(f"lang/{loc}.json {key}: {error}")
                else:
                    legacy_format[loc][namespace] += 1
            if strict and not value.strip():
                errors.append(f"lang/{loc}.json {key}: empty guidance text")
            engineering_text = strict or key.startswith((STELLAR, "block.gt_shanhai.star_lifter"))
            instructional = key.startswith((TRAINING, STELLAR + "terminal.evolution.orientation."))
            if (engineering_text and TERM_VARIANT.search(value)) or (instructional and VOICE.search(value)):
                review.append(f"lang/{loc}.json {key}: review term or voice")
        base = signatures.get("en_us")
        for loc, signature in signatures.items():
            if base is not None and signature != base:
                if strict:
                    errors.append(f"lang/{loc}.json {key}: arguments {sorted(signature)} differ from en_us {sorted(base)}")
                else:
                    legacy_format[loc][namespace] += 1
    for summary, message in ((legacy_missing, "legacy translation fallback"), (legacy_format, "legacy format candidate")):
        for loc, groups in sorted(summary.items()):
            top = ", ".join(f"{group}={count}" for group, count in groups.most_common(6))
            review.append(f"lang/{loc}.json: {sum(groups.values())} {message} ({top})")
    return len(keys)


def collect_documents(assets, errors):
    guide = assets / "guide"
    paths = {}
    sources = {}
    for locale in LOCALES:
        for path in sorted((guide / "documents" / locale).rglob("*")):
            if not path.is_file() or path.suffix not in DOCUMENT_EXTENSIONS or path.stem.endswith(".fragment"):
                continue
            stem = path.relative_to(guide / "documents" / locale).with_suffix("").as_posix()
            if path.suffix == ".ugb":
                # The JVM compiler validates binary guides and anchors.
                paths[locale, stem] = None
                continue
            source = read(path)
            if path.suffix == ".json":
                parsed = load(path)
                declared = parsed.get("id")
                anchors = set(re.findall(r'"anchor"\s*:\s*"([\w.-]+)"', source))
            else:
                metadata = re.search(r"\A---\s*\n([\s\S]*?)\n---", source)
                identifier = re.search(r'^id:\s*[\'\"]?([\w:./-]+)', metadata[1], re.M) if metadata else None
                declared = identifier[1] if identifier else None
                anchors = set(HEADING.findall(source))
                anchors.update(re.findall(r'^\s*:::.*?\bid="([\w.-]+)"', source, re.M))
            if declared and declared != f"gt_shanhai:{stem}":
                errors.append(f"{path}: declared ID {declared!r} differs from resource path")
            paths[locale, stem] = anchors
            sources[path] = (locale, source)
    return paths, sources


def check_references(assets, errors, review):
    paths, sources = collect_documents(assets, errors)
    guide_root = assets / "guide"
    for path in sorted((guide_root / "shared").rglob("*.json")):
        load(path)
        sources[path] = ("en_us", read(path))
    bindings = defaultdict(dict)
    for path, (locale, source) in sources.items():
        local = path.is_relative_to(guide_root / "documents")
        if local:
            stem = path.relative_to(guide_root / "documents" / locale).with_suffix("").as_posix()
            bindings[stem][locale] = set(LIVE_BINDING.findall(source))
        for match in DOC_REFERENCE.finditer(source):
            target, anchor = match.groups()
            languages = (locale,) if local else LOCALES
            for language in languages:
                key = (language, target) if (language, target) in paths else ("en_us", target)
                if key not in paths:
                    errors.append(f"{path}: unresolved document {match[0]}")
                elif anchor and paths[key] is not None and anchor not in paths[key]:
                    errors.append(f"{path}: unresolved built-in anchor {match[0]} ({language})")
        for match in GUIDE_DIRECTIVE.finditer(source):
            target = (guide_root / match[1].lstrip("/")).resolve()
            if not target.is_relative_to(guide_root.resolve()) or not target.is_file():
                errors.append(f"{path}: unresolved built-in guide resource {match[1]}")
        identity = re.compile(IMMERSIVE_IDENTITY) if path.stem in HUMANISTIC_DOCUMENTS else IDENTITY
        for line, wording in enumerate(source.splitlines(), start=1):
            if TERM_VARIANT.search(wording) or (locale != "en_us" and identity.search(wording)):
                review.append(f"{path.relative_to(assets)}:{line}: review term or voice in context")
    for stem, localizations in bindings.items():
        base = localizations.get("en_us")
        for locale, actual in localizations.items():
            if base is not None and actual != base:
                errors.append(f"guide/documents/{locale}/{stem}: dynamic fields {sorted(actual)} differ from en_us {sorted(base)}")
    catalog = assets / "engineering/catalog.json"
    for archive in load(catalog).get("archives", []):
        namespace, _, document = archive["document"].partition(":")
        if namespace == "gt_shanhai" and ("en_us", document) not in paths:
            errors.append(f"{catalog} {archive['id']}: unresolved archive document {archive['document']}")
        namespace, _, vector = archive["vector"].partition(":")
        if namespace == "gt_shanhai" and not (assets / vector).is_file():
            errors.append(f"{catalog} {archive['id']}: unresolved archive vector {archive['vector']}")
    for directory, section, field in (
        ("stellar_orientation", "steps", "knowledgeReference"), ("stellar_training", "lessons", "knowledge"),
    ):
        for course in (assets / directory).rglob("*.json"):
            for row in load(course).get(section, []):
                if (anchor := row.get(field)) and not all(anchor in (paths.get((locale, "star_lifter")) or ()) for locale in LOCALES):
                    errors.append(f"{course} {row['id']}: unknown knowledge anchor {anchor!r}")
    legacy = assets / "guides/gt_shanhai/guide"
    guide_me_pages = list(legacy.rglob("*.md"))
    for path in guide_me_pages:
        source = read(path)
        for reference in RELATIVE_GUIDEME_LINK.findall(source):
            if not (path.parent / reference).is_file():
                errors.append(f"{path}: unresolved GuideME link {reference}")
        for parent in GUIDEME_PARENT.findall(source):
            if not (legacy / parent).is_file():
                errors.append(f"{path}: unresolved GuideME navigation parent {parent}")
    return len(sources), len(guide_me_pages)


def check_humanistic_documents(assets, errors):
    for stem, (archive, chapters) in HUMANISTIC_DOCUMENTS.items():
        releases = set()
        for locale in LOCALES:
            path = assets / "guide/documents" / locale / f"{stem}.md"
            if not path.is_file():
                errors.append(f"{path.relative_to(assets)}: missing localized public archive")
                continue
            source = read(path)
            metadata = re.search(r"\A---\s*\n([\s\S]*?)\n---", source)
            header = metadata[1] if metadata else ""
            fields = dict(re.findall(r"^(\w+):\s*['\"]?([\w-]+)['\"]?\s*$", header, re.M))
            if fields.get("archive") != archive or fields.get("classification") != "public" or not all(
                fields.get(field) for field in ("revision", "status")
            ):
                errors.append(f"{path.relative_to(assets)}: expected public archive {archive}, revision and status")
            else:
                releases.add((fields["revision"], fields["status"]))
            if not re.search(r"^tags:\s*\[\s*[\w'\"]", header, re.M):
                errors.append(f"{path.relative_to(assets)}: expected discoverable archive tags")
            actual = tuple(anchor for anchor in HEADING.findall(source) if anchor in chapters)
            if actual != chapters:
                errors.append(f"{path.relative_to(assets)}: missing or out-of-order humanistic chapter anchors")
        if len(releases) > 1:
            errors.append(f"{stem}: localized revisions or statuses differ ({', '.join('/'.join(release) for release in sorted(releases))})")


def main():
    assets = ROOT / ASSETS
    errors = []
    review = []
    try:
        keys = check_lang(ROOT, assets, errors, review)
        documents, legacy = check_references(assets, errors, review)
        check_humanistic_documents(assets, errors)
    except (OSError, ValueError, KeyError) as error:
        print(f"error: {error}")
        return 1
    for message in sorted(set(review)):
        print(f"review: {message}")
    for message in sorted(set(errors)):
        print(f"error: {message}")
    print(f"Checked {keys} language keys, {documents} UKN resources and {legacy} GuideME pages: {len(set(errors))} errors")
    return int(bool(errors))


if __name__ == "__main__":
    raise SystemExit(main())
