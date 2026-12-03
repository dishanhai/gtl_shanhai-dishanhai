from unittest import TestCase
import resolve_forge_dependencies as resolver

PROPS = "minecraft_version=1.20.1\nsh_better_ui_version=1.0.12\nsh_common_lib_version=0.4.1\n"
MANIFEST = '''
[[dependencies.sh_common_lib]]
modId="sh_better_ui"
versionRange="[${sh_better_ui_version},2.0.0)"
'''


def release(tag, asset, **changes):
    return dict({"tag_name": tag, "assets": [{"name": asset, "state": "uploaded"}],
                 "draft": False, "prerelease": False}, **changes)


def ui(v, target="forge-1.20.1", **changes):
    return release(f"SHBUI-v{v}", f"sh_better_ui-{target}-{v}.jar", **changes)


def common(v):
    return release(f"SHCLIB-v{v}", f"sh-common-lib-forge-1.20.1-{v}.jar")


class FakeGitHub:
    def __init__(self, uis, commons, minimums=None):
        self.available = {resolver.UI: uis, resolver.COMMON: commons}
        self.minimums = minimums or {}

    def releases(self, repo):
        return self.available[repo]

    def commit(self, repo, tag):
        return tag  # Keep the fixture's tag readable when testing selected pairs.

    def file(self, repo, commit, path):
        if path.endswith("gradle.properties"):
            return f"sh_better_ui_version={self.minimums.get(commit, '1.0.14')}"
        return MANIFEST


class ResolveTests(TestCase):
    def test_development_pins_precede_public_release_lookup(self):
        pins = ("a" * 40, "b" * 40)
        selection = resolver.select_for_build(None, PROPS, "development", ("", ""), pins)
        self.assertEqual(pins[0], selection["shbui_ref"])
        replay = ("c" * 40, "d" * 40)
        self.assertEqual(replay[0], resolver.select_for_build(
            None, PROPS, "development", replay, pins)["shbui_ref"])

    def test_public_mode_checks_releases_even_if_development_is_pinned(self):
        api = FakeGitHub([ui("1.0.14")], [common("0.4.1")])
        pair = resolver.select_for_build(api, PROPS, "public", ("", ""), ("a" * 40, "b" * 40))
        self.assertEqual("SHBUI-v1.0.14", pair["shbui_tag"])

    def test_replay_uses_exact_refs_without_consulting_releases(self):
        selection = resolver.select(None, PROPS, "a" * 40, "b" * 40)
        self.assertEqual("a" * 40, selection["shbui_ref"])
        self.assertEqual("b" * 40, selection["shclib_ref"])

    def test_replay_requires_both_full_commit_shas(self):
        for ui_ref, common_ref in (("a" * 40, ""), ("master", "b" * 40)):
            with self.assertRaisesRegex(ValueError, "both full"):
                resolver.select(None, PROPS, ui_ref, common_ref)

    def test_selects_highest_compatible_stable_forge_pair(self):
        api = FakeGitHub([
            ui("1.0.14"), ui("1.9.0"), ui("1.10.0"), ui("2.0.0"),
            ui("1.99.0", prerelease=True), ui("1.98.0", target="neoforge-1.21.1"),
            ui("1.97.0", draft=True), ui("1.20.0-alpha.2"),
        ], [common("0.4.1"), common("0.10.2")])
        pair = resolver.resolve(api, PROPS)
        self.assertEqual("SHCLIB-v0.10.2", pair["shclib_tag"])
        self.assertEqual("SHBUI-v1.10.0", pair["shbui_tag"])

    def test_skips_common_with_unsatisfied_ui_minimum(self):
        api = FakeGitHub([ui("1.0.14")], [common("0.4.2"), common("0.4.1")],
                         {"SHCLIB-v0.4.2": "1.2.0"})
        self.assertEqual("SHCLIB-v0.4.1", resolver.resolve(api, PROPS)["shclib_tag"])

    def test_missing_compatible_release_is_explicit(self):
        api = FakeGitHub([ui("1.0.11"), ui("2.0.0")], [common("0.4.1")])
        with self.assertRaisesRegex(ValueError, "No compatible released Forge"):
            resolver.resolve(api, PROPS)
