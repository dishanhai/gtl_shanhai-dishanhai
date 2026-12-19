"""Opt-in engineering marks and miniature schematics, in a 24-unit square.

The two open inks are the permanent apparatus and its identifying gesture.
The six symbols on the engineering sheet have separate addressable drawings.
"""


def _orbit(w, h):
    """A flattened ring, with slightly different curvature on either side."""
    return (f"M{12-w} 12C{12-w} {12-h*.6:g} {12-w*.48:g} {12-h} 12 {12-h}"
            f"C{12+w*.63:g} {12-h} {12+w} {12-h*.5:g} {12+w} 12"
            f"C{12+w} {12+h*.58:g} {12+w*.5:g} {12+h} 12 {12+h}"
            f"C{12-w*.6:g} {12+h} {12-w} {12+h*.47:g} {12-w} 12Z")


_HEX = "M3.6 7.3L12 3L20.6 7.6L20.4 16.5L12 21L3.5 16.4Z"
_PLATE = "M3 10L12 5L21 10L12 15ZM3 10L3 14L12 19L21 14L21 10M12 15L12 19"
_STAR = "M12 6Q12.5 11 18 12Q13 13 12 18Q11 13 6 12Q11.4 11 12 6Z"
_PORT = "M12 8L16 12L12 16L8 12Z"
_HORIZON = "M3 12Q7 12.8 10 12M14 12L21 12"
_GATE = "M6 4C2.3 4 2.3 20 6 20C10 20 10 4 6 4Z"
_FRAME = "M9 4L4 8L3 13L7 19M15 4L20 8L21 13L17 19"

ICONS: dict[str, tuple[str, str]] = {
    "engineering/omega_alloy": (
        "M3 8Q12 7.4 21 8L15 16L9 16ZM9 19L15 19",
        "M9 3L10 6M15 3L14 6M10 12L14 12"),
    "engineering/omega_archive": (
        "M3 19L3.3 6L9 6L11 9L21 9L20.7 19Q13 20 3 19ZM12 5L19 5",
        "M8 13L16 13M8 16L12 16"),
    "engineering/omega_assembly": (
        "M6 3L18 3.3L18 13L6 13ZM3 16L21 16M6 16L6 20M18 16L18 20",
        "M12 8L16 12L12 16L8 12Z"),
    "engineering/omega_blueprint": (
        _HEX + "M4 7.5L12 12L20 7.5M12 12L12 21",
        "M8 5L16 10L16 16M16 5L8 10"),
    "engineering/omega_hammer": (
        "M4 7L14 4L16 10L6 13ZM15 7L21 5M3 20Q12 19.5 21 20",
        "M10 14L10.4 17M6 15L7 17M15 14L13.5 17"),
    "engineering/omega_heat": (
        "M3.4 19.5L3 5Q11 4.5 21 5L20.5 19Z",
        "M6.5 15L9 11L11.3 15L14.4 8L17.5 15"),
    "engineering/omega_maceration": (
        "M3 5Q12 4.5 21 5L14 14L14 20L10 20L10 14Z",
        "M8.5 8.5L12 11L15.5 8.5M12 15L12 16"),
    "engineering/omega_project": (
        "M10 3L14 3L15 5L19 5L19 9L21 10L21 14L19 15L19 19L15 19L14 21L10 21L9 19L5 19L5 15L3 14L3 10L5 9L5 5L9 5Z",
        "M7.5 16L10.5 16C4 6 20 6 13.5 16L16.5 16"),
    "engineering/omega_theory": (
        "M3 4Q9 3.8 12 7Q15 4 21 4L20.7 17Q15 17 12 20Q8 17 3 17ZM12 7L12 20",
        "M6 13L7.6 8L9 13M15 12L17 10L19 12L17 14Z"),
    "engineering/omega_transfer": (
        "M3 10L13 10L13 5L21 12L13 19L13 14L3 14Z",
        "M6 12Q10 11.6 16 12"),
    "engineering/symbols/manufacturer": (
        "M3 6Q12 5.4 21 6L20.7 18L3 18ZM13 10L18 10M13 14L16 14",
        "M5.5 10L8 14L10.5 10"),
    "engineering/symbols/certification": (_HEX, "M7 12L10.4 15.3Q14 11 17 8.5"),
    "engineering/symbols/license": (
        "M12 20L4 20L4.5 4L16 4L20 8L20 12M8 9L15 9M8 13L11 13",
        "M17 13L20 16L17 19L14 16ZM15.5 18L15.5 21M18.5 18L18.5 21"),
    "engineering/symbols/warning": (
        "M12 3.4Q17 11 21.5 20L2.5 20Z",
        "M12 9L12.2 13.5M12 16.7L12 16.9"),
    "engineering/symbols/network": (
        "M12 3L12 8M12 16L12 21M3 12L8 12M16 12L21 12M10 3L14 3M10 21L14 21M3 10L3 14M21 10L21 14",
        _orbit(4, 4)),
    "engineering/symbols/maintenance": (
        "M3 7L3 3L7 3M17 3L21 3L21 7M3 17L3 21L7 21M21 17L21 21L17 21M6 6L18 6L18 18L6 18Z",
        "M9 12L15 12M12 9L12 15"),

    "tooltip/aetherphase/fold": (_HEX + "M4 8L9 11M20 8L15 11M12 16L12 21", _PORT),
    "tooltip/aetherphase/series": (
        _HEX + "M4 7.3L12 12L20 7.6M12 12L12 21",
        "M8 5L12 8L16 5M7 12L9 13L9 16M17 12L15 13L15 16"),
    "tooltip/aetherphase/structure": (
        "M3 13L12 4L21 8L21 12L12 20L3 17ZM3 13L12 16L21 8M12 16L12 20",
        "M7 12L13 7M11 13L16 9"),
    "tooltip/aetherphase/transfer": (
        "M3 10L8 5L21 5L21 14L16 19L3 19ZM3 10L16 10L21 5M16 10L16 19",
        "M6 14.5L12 14.5M10 12.5L12 14.5L10 16.5"),

    "tooltip/chaos_computation/alloy": (_PLATE, "M8 10L12 8L16 10L12 12Z"),
    "tooltip/chaos_computation/armor": (
        "M3.5 4Q12 5 20.5 4L19.5 15L16 20L8 20L4.5 15Z",
        "M7 9L12 12L17 9M8 13L12 16L16 13"),
    "tooltip/chaos_computation/beam": (
        "M3 6L21 6.3L21 18L3 18ZM3 18L9 6L15 18L21 6",
        "M9 18L15 6"),
    "tooltip/chaos_computation/capture": (
        _GATE + "M11 7C14 7 14 17 11 17M16 9Q18 12 16 15",
        "M21 12L6 12M9 9L6 12L9 15"),
    "tooltip/chaos_computation/ceramic": (
        "M3 8L12 4L21 8L12 12ZM3 12L12 16L21 12",
        "M3 16Q8 18 12 20L21 16"),
    "tooltip/chaos_computation/confinement": (
        _orbit(9, 5) + "M5 12C6 4 18 4 19 12C18 20 6 20 5 12Z",
        _orbit(3, 3)),
    "tooltip/chaos_computation/controller": (_orbit(9, 7) + _HORIZON, _PORT),
    "tooltip/chaos_computation/converter": (
        _orbit(4, 4) + "M3 12L8 12M16 12L21 12",
        "M12 3L12 8M12 16L12 21M9 18L12 21L15 18"),
    "tooltip/chaos_computation/data_bus": (
        "M3 7L7 7L11 11L18 11L21 8M3 11L6 11L10 15L19 15L21 13",
        "M3 15L5 15L9 19L17 19"),
    "tooltip/chaos_computation/deck": (
        _PLATE, "M8 8L16 12M12 6L19 10"),
    "tooltip/chaos_computation/decomposer": (
        "M4 5L8 7L8 20L4 18ZM16 4L20 6L20 19L16 17Z",
        "M12 5L12 10M12 14L12 19"),
    "tooltip/chaos_computation/exchange": (
        "M3 7L16 4L21 10L8 13ZM3 14L8 20L21 17",
        "M13 15L21 13L18 10M21 13L19 16"),
    "tooltip/chaos_computation/extractor": (
        _GATE + "M11 5L14 8L14 16L11 19M18 7L18 17",
        "M5 12L21 12M18 9L21 12L18 15"),
    "tooltip/chaos_computation/heat_sink": (
        "M3 19L21 19M4 19L4 8L6 5M9 19L9 8L11 5M14 19L14 8L16 5M19 19L19 8L21 5",
        "M4 15Q10 14 19 15"),
    "tooltip/chaos_computation/logic": (
        "M7 5L17 5L17 19L7 19ZM3 7L7 7M3 12L7 12M3 17L7 17M17 9L21 9M17 15L21 15",
        "M10 15L14 12L10 9"),
    "tooltip/chaos_computation/matrix": (
        "M3 5L7 5L7 19L3 19ZM17 5L21 5L21 19L17 19Z",
        "M10 5L14 5L14 19L10 19Z"),
    "tooltip/chaos_computation/matter_duct": (
        "M3 7L9 9L15 6L21 8M3 16L9 18L15 15L21 17M5 8L5 17M19 7L19 16",
        "M8 13L9 13.3L15 10.6L16 11"),
    "tooltip/chaos_computation/node_hull": (_orbit(9, 6.5), _orbit(4, 6.5) + _HORIZON),
    "tooltip/chaos_computation/parallel": (
        "M5 5L7 9L7 15L5 19L3 15L3 9ZM19 5L21 9L21 15L19 19L17 15L17 9Z",
        "M12 4L14 9L14 15L12 20L10 15L10 9Z"),
    "tooltip/chaos_computation/phase_crystal": (
        "M12 3L18 8L20 14L11 21L4 15L6 8Z",
        "M12 3L14 11L11 21M5 15L14 11L19 14"),
    "tooltip/chaos_computation/ring_joint": (
        "M15 5C21.6 7 21.6 17 15 19M9 5C2.4 7 2.4 17 9 19",
        "M9 3L15 3L15 7L9 7ZM9 17L15 17L15 21L9 21Z"),
    "tooltip/chaos_computation/series": (
        "M6 7C12 2.5 18 6 19 10M18 17C12 21.5 6 18 5 14M3 12L6 12M18 12L21 12",
        _orbit(4, 4)),
    "tooltip/chaos_computation/shell_frame": (_FRAME, "M8 4L16 4M7 19L17 19M4 8L12 12L20 8"),
    "tooltip/chaos_computation/shell_joint": (
        "M3 9C7 3 17 3 21 9M3 15C7 21 17 21 21 15",
        "M3 9L7 9L7 15L3 15ZM17 9L21 9L21 15L17 15Z"),
    "tooltip/chaos_computation/stabilizer": (
        _orbit(6.5, 6.5) + "M3 8L6 10M18 14L21 16M8 21L10 18M14 6L16 3",
        "M8 14L12 10L16 14"),
    "tooltip/chaos_computation/storage": (
        "M4 4L20 4L20 8L4 8ZM4 10L20 10L20 14L4 14ZM4 16L20 16L20 20L4 20Z",
        "M7 6L8 6M7 12L8 12M7 18L8 18"),
    "tooltip/chaos_computation/switch": (
        "M3 6L7 6L17 18L21 18M3 18L7 18L17 6L21 6", _PORT),
    "tooltip/chaos_computation/sync": (
        "M4 10C5 4 13 2.5 17 7L18 4M17 7L13 8M20 14C19 20 11 21.5 7 17L6 20M7 17L11 16",
        _orbit(2, 2)),
    "tooltip/chaos_computation/vacuum_duct": (
        "M3 7Q11 6.4 21 7L21 17L3 17Z",
        "M6 10L8 12L6 14M11 10L13 12L11 14M16 10L18 12L16 14"),

    "tooltip/guixu/black": (
        _orbit(5.5, 5.5) + "M9 13L13 9M11 15L15 11",
        "M3 12C3 17 21 17 21 12"),
    "tooltip/guixu/kerr": (
        _orbit(5.5, 5.5),
        "M5 13C2.4 15 2.4 18 7 17C13 16 21 11 21 8Q21 6 18 7"),
    "tooltip/guixu/series": (
        "M3 12C8 3 16 3 21 12C16 21 8 21 3 12Z", _orbit(3.5, 3.5)),
    "tooltip/guixu/white": (
        _orbit(4, 4) + "M5 5L7 7M17 17L19 19M5 19L7 17M17 7L19 5",
        "M3 12L6 12M18 12L21 12M12 3L12 6M12 18L12 21"),
    "tooltip/star_harvester/capture": (
        "M3 7L9 4L21 10L21 14L9 20L3 17ZM9 4L9 20",
        "M12 8L15 12L12 16M5.5 10L5.5 14"),
    "tooltip/star_harvester/series": (
        "M7 7C10 4 16 4 18 8M6 16C9 20 15 20 18 16M3 16L7 14M17 10L21 8", _STAR),
}
