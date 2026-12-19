"""Individual symbols from the Star Lifter research sheet, including UKN actions."""

from terminal import ICONS as TERMINAL, _bead, _oval


def _star(name):
    return TERMINAL["star_lifter/" + name]


def _terminal(name):
    return TERMINAL["ultimate_terminal/" + name]


# A handwritten numeral sits under the two chevrons. Long runs of tally
# marks in the 64-unit source cannot be resolved at the 16px display size.
_stage = "M3.2 11.9 Q7.8 8.3 11.9 7.8 L20.9 11.7 M6 6.8 L11.9 3 L18.2 6.5"
_numerals = {
    1: "M9.5 15 L12 12.7 L12.2 20.7 M9.6 20.8 L14.4 20.6",
    2: "M9.4 14.3 C11 11.4 16.3 12.5 13.9 16.2 L9.3 20.6 L15.2 20.4",
    3: "M9.8 13.2 C14.3 11.6 16.4 16.2 11.4 16.4 C16.4 16.7 14.7 21.7 9.4 20.4",
    5: "M14.9 12.9 L10.3 13 L9.8 16.4 C16.9 14.9 16.3 21.7 9.3 20.3",
    6: "M14.3 12.4 C9.7 12.9 7.3 20.7 12.1 20.7 C16.7 20.7 15.2 14.1 9.7 16.9",
    7: "M8.8 13.1 L15.2 12.8 Q12.5 16 10.7 20.8",
    9: "M9.9 21 Q14.1 19 14.3 15.8 C14.7 11.3 9.4 11.7 9.4 15.2 Q9.5 18 13.8 16.9",
    10: "M6.8 15 L9 13 L9.1 20.9 " + _oval(15, 16.8, 2.5, 3.9),
    11: "M6.9 15.2 L9.4 13 L9.6 20.8 M12.9 15.1 L15.6 13 L15.4 20.9",
    13: "M6.7 15 L9 13 L9.1 20.9 M12.4 13.1 C17 11.7 18.3 16.2 14.2 16.4 C19 17.2 17.1 21.7 12.5 20.4",
}
_symbols = {"stage_" + str(number): (_stage, pen) for number, pen in _numerals.items()}
_symbols["stage_14"] = (
    "M4.6 18.7 L9.1 18.6 L9 16 C3 13.1 5.4 5.1 12 5.1 C18.2 5.1 21.5 13 15.2 16 L15 18.6 L19.5 18.4",
    "M2.5 11.6 L3.1 11.6 M21 11.6 L21.6 11.6 M12 2.4 L12 3 M12.1 20.6 L12.2 21.4",
)


def _grade(n):
    return " ".join(f"M{x:g} 19.4 L{x+.15:g} 21.3" for x in (12 + 3*i - 1.5*(n-1) for i in range(n)))


_shield = "M4 6.4 L11.9 2.9 L19.9 6.2 Q20.1 14.3 12 17.5 Q4 14 4 6.4Z"
for level in range(1, 5):
    _symbols[f"certification_{level}"] = (_shield + "M8.6 9.7 L11.4 12.2 L15.5 7.9", _grade(level))
    _symbols[f"fabrication_{level}"] = (
        "M4.8 6.9 L11.8 2.8 L19.1 6.6 L19 13.2 L12 17.1 L5.1 13.4Z M5 6.8 L12 10.6 L19 6.7 M12 10.6 L12 17",
        _grade(level),
    )

_sun = "M12 2.6 L12 6.3 M12 17.7 L12 21.4 M2.6 12 L6.3 12 M17.7 12 L21.4 12 "
_rays = "M5.1 5.2 L8.1 8 M16 8.1 L18.9 5.1 M5 18.9 L8.1 15.9 M16 16 L19.1 19"
_matter = "M3.2 4.3 L8.5 4.1 L8.3 9.4 L3.1 9.3Z M15.8 4 L21 4.2 L20.8 9.2 L15.5 9.3Z"
_network = "M3.8 4 L8.8 4.3 L8.7 9.4 L3.7 9.1Z M15.4 4.2 L20.6 4 L20.4 9.3 L15.2 9.1Z "
_power = "M12.9 7.6 L9.6 13 L14.3 12.7 L11.7 16.7"
_gate = "M3.7 5.2 L4 18.7 M20.4 5 L20.1 18.9"
_ring = _oval(12, 12, 9.2, 7.4)
_drop = "M12 2.9 C9.9 6.8 5 9.2 5.1 14.1 C5.2 18.4 8 21 12 21 C16.6 21 19.2 18 19 13.8 Q19 10.5 12 2.9Z"
_panel = "M3 5 L21 4.8 L20.7 19.4 L3.4 19.6Z"
_symbols.update(
    basic_parallel=(_network + "M3.7 14.6 L8.7 14.4 L8.8 20 L3.8 19.8Z M15.3 14.5 L20.6 14.4 L20.5 20 L15.4 19.9Z",
                    "M8.8 6.9 L15.3 6.6 M6 9.4 L6.1 14.4 M18.1 9.3 L18 14.6 M8.8 17.1 L15.3 17"),
    stellar_core_matrix=(_terminal("terminal")[0] + _terminal("terminal")[1], "M16.4 5.6 L7.8 10 L8 18.6"),
    multi_ring_network=("M3.2 8.6 L20.9 8.2 L20.7 15.8 L3.2 16.1Z M5 5.1 L19.1 4.8 M5.1 19.4 L19 19",
                        "M8.7 8.6 L8.9 15.8 M15.1 8.4 L15 15.8"),
    cluster_computing=(_sun + _rays, "M7.8 8.1 L16.1 7.9 L16.3 15.8 L8.1 16.1Z"),
    gravitational_parallel=(_oval(12, 12, 9.2, 3.8) + "M6.9 10 Q12 2.5 17 3.7 M17.5 13.5 Q12 21.7 6.9 20.2",
                            "M7.8 19.8 Q9.3 12.2 17 4.2"),
    spacetime_folding=("M3 6 L9 5.9 L9.1 18.3 L3.2 18.6Z M15 4.7 L20.8 4.5 L21.1 19.4 L15 19.5Z",
                       "M5.8 9 C7 16.1 16.9 8 18 15.5 M5.8 15 C7.3 7.1 16 16.3 18.2 8"),
    hyperdimensional_engine=("M3.2 7.1 L12 2.9 L20.8 7 L19.4 16.5 L12 21.1 L4.3 16.9Z M12 3 L12 21",
                             "M3.4 7.2 L19.4 16.5 L4.3 16.9 L20.8 7Z"),
    causal_parallel=("M3.2 5.2 L9.1 5 L9 10.4 L3 10.3Z M15.1 13.8 L20.8 13.6 L20.7 19 L14.9 19.1Z",
                     "M9.1 7.4 L15.3 7.2 L19 13.5 M14.8 16.5 L8.8 16.7 L5 10.4 M9 10.4 L15.1 13.8"),
    singularity_engineering=(_star("star")[0], "M6.3 6.4 L8 8 M16.1 7.9 L17.7 6.3 M6.4 17.9 L8 16 M16 16 L17.8 17.8"),
    energy_coupling=(_gate + "M4 12 L7.2 12 M17.3 11.8 L20 11.8",
                     "M7.2 12 C8 7.4 9.3 7.4 10.3 12 C11.3 16.9 12.8 16.8 13.8 12 C15 7.3 16.6 7 17.3 11.8"),
    plasma_recovery=(_drop, "M8.9 15.8 Q11.2 14.5 12 10.8 Q12.9 14.5 15.1 15.8"),
    ring_energy_cycle=(_star("reset")[0] + _star("reset")[1], _power),
    dense_energy_transfer=("M3.4 4.4 L7.5 4.3 L7.3 19.8 L3.2 19.8Z M16.8 4.1 L20.8 4.1 L20.6 19.6 L16.6 19.5Z "
                           "M7.5 12.3 L16.7 12 M7.4 15.9 L16.7 15.6", "M7.5 8.4 L15.7 8.3 M12.8 5.7 L15.7 8.3 L13.1 10.5"),
    vacuum_optimization=("M3.3 6.4 L20.9 6.2 M3.2 17.6 L20.7 17.3 M10.1 4.4 L10.3 8.3 M15.3 15.5 L15.4 19.4",
                         "M3.9 15.2 C7.3 3.1 9.6 13.7 12 13.6 C15.1 13.5 16.7 7.7 20.3 10.7"),
    universal_energy_network=(_sun + _rays + "M7.8 8.1 L16.1 7.9 L16.3 15.8 L8.1 16.1Z",
                              "M12.7 10.3 L11 12.2 L13.2 12 L11.4 14.1"),
    stellar_extraction=("M11.7 3.5 C2.3 3.5 2.3 20.8 11.8 20.8 Q20.2 20.8 20.8 11.8 L11.7 12Z M8 13.7 L11 16.6 L15.8 15",
                        "M15.7 7.7 L19.2 4.2 M16.1 9.5 L21.1 8.5"),
    matter_compression=("M8.9 8.9 L15.1 8.8 L15 15 L8.8 15.2Z M11.9 3 L12 8.8 M12 15.1 L12 21",
                        "M2.5 12 L7 12 M4.9 9.9 L7 12 L4.9 14.1 M21.5 12 L17 12 M19.1 9.9 L17 12 L19.1 14.1"),
    plasma_separation=("M2.9 12 L8 12 Q12.2 12 15.7 6 M8 12 Q12.2 12 15.5 18",
                       "M15.7 3.8 L20.9 3.7 L20.8 8.4 L15.6 8.2Z M15.6 15.7 L20.8 15.5 L20.7 20.3 L15.5 20.4Z"),
    core_deconstruction=("M12 3.1 C2.4 3.2 2.3 21 12.1 20.9 Q20.3 20.7 21 12 L12 12Z M9.6 7.6 C5.5 11 8.6 18.9 15.6 15.4",
                         "M14.6 9.3 L20.2 3.9"),
    rare_extraction=("M3 9 L6.4 8.8 L6.5 15.3 L3.1 15.3Z M17.7 8.8 L21 8.7 L20.9 15.1 L17.6 15.3Z",
                     "M9 6.6 L12.1 3.3 L15.2 6.7 L15.1 17 L12.3 20.8 L9 17Z M12.1 3.3 L12.3 20.8"),
    higher_dimensional_mining=("M3.4 7 L13.5 3.2 L20.7 7.9 L12.5 11.4Z M3.8 12 L12.5 16.3 L20.7 12.4 M3.7 16.5 L12.4 20.9 L20.5 17",
                               "M12.4 7.3 L12.4 20.9"),
    spectral_analysis=(_panel, "M5.5 13 L8.2 13 L10.1 8.2 L12.1 16.3 L14.8 11.6 L18.2 11.4"),
    stellar_data=(_star("guide")[0] + _star("guide")[1], "M9 8.7 L15.1 8.6 L15.2 15 L9 15.3Z"),
    advanced_research=_terminal("millennium/resources"),
    research_amplification=("M3.4 20.6 L20.7 20.3 M5 20.4 L5 14.4 L7.6 14.3 L7.7 20.4 M10.7 20.3 L10.6 11.5 L13.3 11.5 L13.3 20.3 "
                            "M16.2 20.3 L16.2 8.4 L18.9 8.4 L19 20.2", "M4 10.3 Q12.5 8.2 18 3"),
    information_sharing=("M3.3 9.9 L8 9.7 L8.2 14.5 L3.5 14.6Z M15.7 3.2 L20.5 3 L20.6 7.9 L15.6 8Z "
                         "M15.5 16.3 L20.4 16.1 L20.6 20.8 L15.6 21Z", "M8.1 12 L12 11.9 L15.7 5.5 M12 11.9 L15.5 18.3"),
    curvature_computing=("M3.3 5 Q12 11 20.7 4.8 M3.3 10.5 Q12 16.5 20.7 10.3 M3.4 16 Q12 21.5 20.7 15.9",
                         "M6.1 4.4 Q9.6 12 6.4 19.4 M11.6 6.9 Q14 13.6 11.7 21 M17.3 4.2 Q20 12 17.5 19.3"),
    folded_transport=("M3.7 5.9 L9.5 5.7 L14 12.2 L9.3 18.5 L3.6 18.7Z",
                      "M14 12.2 L21 12 M18.2 9.1 L21 12 L18 15.1"),
    space_compression=(_panel + "M3 5 L8.5 9.7 M21 4.8 L15.7 9.6 M20.7 19.4 L15.5 14.5 M3.4 19.6 L8.6 14.6",
                       "M8.5 9.7 L15.7 9.6 L15.5 14.5 L8.6 14.6Z"),
    higher_dimensional_matrix=_terminal("millennium/c4"),
    matter_network=(_matter + "M8.5 6.5 L15.8 6.5 M6 9.4 L10 15.6 M18.2 9.1 L14.3 15.4",
                    "M9.4 15.6 L14.9 15.4 L14.8 20.6 L9.6 20.8Z"),
    ring_synchronization=(_ring + "M10.5 10.8 L13.6 10.7 L13.4 13.4 L10.4 13.5Z", _bead(12, 12, 4.6)),
    gravity_balance=("M4.6 8.6 L19.1 8.1 M12 3.2 L12.2 20.5 M8.2 20.5 L15.9 20.5",
                     "M5.7 8.6 L2.6 15.6 Q5.7 17.3 9.2 15.4Z M18.3 8.1 L14.9 15.2 Q18.3 17.1 21.5 15.1Z"),
    load_stability=("M3.3 18.6 C3.4 4.1 20.1 3.7 20.6 18.3 M6.9 18.6 C7.2 8.8 16.7 8.5 17.2 18.3",
                    "M10.2 18.6 Q12 13 13.9 18.6 M12 3 L12 7.2"),
    ring_resonance=("M3 7.5 C6 2.5 9.7 12.5 12.1 7.5 C14.5 2.5 18 12.5 21 7.3 M3 17 C6 12 9.7 21.7 12.1 17 C14.5 12 18 21.7 21 16.7",
                    "M3 12.2 C6 7.2 9.7 17.3 12.1 12.2 C14.5 7.2 18 17.3 21 12"),
    singularity_stability=("M3.9 4 L8.5 8.7 M20.3 3.9 L15.6 8.5 M20 20.2 L15.5 15.6 M3.7 20.2 L8.4 15.5", _oval(12, 12, 4.8)),
    causal_coordination=("M3.4 9.7 L12 3.2 L20.5 9.5 L12 21Z M3.4 9.7 L20.5 9.5 M12 3.2 L12 21",
                         "M6.4 13.7 L17.1 9.6 M17.5 13.6 L6.6 9.6"),
    reserve_prospecting=(_terminal("millennium/observe")[0] + "M12 2.7 L12 6 M12 18 L12 21.4", _bead(12, 12, 3.1)),
    deep_prospecting=("M3 5.4 L21 5.1 M4.3 9.4 L19.6 9.1 M6.4 13.1 L17.8 13 M8 16.7 L16.1 16.6",
                      "M12 2.7 L12.2 21 M9.3 18.7 L12.2 21 L15 18.6"),
    loss_control=("M4.2 6.3 L12 3 L19.9 6.7 Q21.2 16.7 12 21.2 Q3.5 17.2 4.2 6.3Z", "M8.3 12.3 L11 14.9 L16 9.3"),
    stellar_core_extraction=(_oval(12, 12, 8.4) + "M12 2.6 L12 8.8 M12 15.3 L12 21.4", _bead(12, 12, 3.1)),
    deep_space_survey=("M3.9 18.8 Q4.4 4.9 18.8 3.3 M3.9 18.8 Q5 9.7 14.8 7.8 M3.9 18.8 Q6 13.4 11.1 12.5",
                       "M4 18.9 L15.1 13.7 M18.7 10.1 L18.7 15.2 M16.2 12.8 L21.3 12.7"),
    multi_star_network=_terminal("network"),
    stellar_reconstruction=_star("research_materials"),
    artificial_stars=(_sun + _rays, _oval(12, 12, 5.5)),
    research_points=("M3.6 12.2 L12.2 2.8 L20.6 11.9 L12 21Z", "M8.4 12.2 L15.9 11.8 M12 8.3 L12.1 15.7"),
    legacy=("M3 13.5 L6.1 13.4 L8 4.7 L10.8 19.4 L13 10.4", "M13 10.4 L15.3 15 L17.6 12.8 L21.4 12.9"),
    star_live=(_sun + _rays, _star("star")[0]),
)

_loop = ("M3 14.5 C3.2 9.5 8.1 8.2 12.1 14.4 C16 20.5 20.8 19.8 21 14.4 "
         "C21 9.5 16.2 8.4 12.1 14.4 C8 20.5 2.7 20.3 3 14.5Z")
_symbols.update(
    infinite_parallel=(_loop, "M6.3 5.4 L17.8 5.2 M6.6 21.4 L17.5 21.2"),
    infinite_research=(_loop, "M6.6 7.2 L10.3 7 L10.1 3.5 M13 7 L16.9 6.7 L16.8 3.2"),
    infinite_yield=(_loop, "M7.6 3.4 L12 7.8 L16.7 3.2"),
    infinite_energy=(_loop, "M13.9 2.7 L10 7.4 L14.8 7"),
    infinite_transfer=(_loop, "M6 5.9 L17.9 5.7 L15.3 3.1"),
    infinite_folding=(_loop, "M7.9 7.2 L12 3.2 L16.5 6.9"),
    infinite_synergy=(_loop, "M8.9 7.1 C8.9 2.6 15.1 2.6 15.2 7"),
    infinite_network=(_loop, "M6.9 4.8 L17.2 4.6 M12 4.7 L11.9 8"),
)

# Branch selectors deliberately keep the emblems of their root nodes.
for branch, root in {
    "parallel": "basic_parallel", "energy": "energy_coupling", "mining": "stellar_extraction",
    "information": "spectral_analysis", "spacetime": "curvature_computing",
    "gravity": "ring_synchronization", "resources": "multi_star_network",
}.items():
    _symbols["branch_" + branch] = _symbols[root]


_copy = "M7.2 5.7 L7.1 3.1 L20.8 2.8 L20.6 16.3 L18.5 16.3 M3.4 7.7 L16.3 7.3 L16.3 20.8 L3.3 21Z"
_symbols.update(
    ukn_close=_star("close"),
    ukn_settings=_star("render"),
    ukn_favorites=("M12 2.9 L14.8 8.6 L21.3 9.4 L16.5 13.9 L17.9 20.5 L12 17.1 L6.2 20.6 L7.5 14 L2.8 9.3 L9.1 8.5Z",
                   "M10 12.3 L12 11.1 L14 12.1 L12 14.5Z"),
    ukn_history=_terminal("asteria/log"),
    ukn_search=_terminal("search"),
    ukn_top=("M4.6 4.3 Q11.7 3.7 19.6 4", "M12.1 20.7 L12 8 M6.8 13 L12 8 L17.3 12.9"),
    ukn_space=(_panel + "M10.4 5 L10.2 19.4", "M5.8 8.8 L7.6 8.7 M5.9 12.3 L7.7 12.2 M5.9 15.8 L7.5 15.7"),
    ukn_contents=(_panel + "M13.6 5 L13.8 19.3", "M16.5 8.8 L18.4 8.7 M16.4 12.2 L18.3 12.1 M16.5 15.8 L18.2 15.7"),
    ukn_workspace=(_star("fit")[0], "M7.4 8.8 L16.7 8.6 L16.6 15.1 L7.6 15.4Z"),
    ukn_document=_star("recipe"),
    ukn_structure=_terminal("terminal"),
    ukn_mindmap=(_rays + "M3.2 5.2 L5.2 3.1 L7.5 5.2 L5.2 7.4Z M16.7 5.1 L18.8 3 L21 5 L18.9 7.2Z "
                 "M3 19 L5.2 16.7 L7.5 19 L5.1 21.2Z M16.8 19 L19 16.6 L21.3 18.9 L19 21.2Z",
                 _oval(12, 12, 3.1)),
    ukn_process=("M3 15.7 L9.6 15.6 L9.7 20.8 L3.1 21Z M14.4 15.7 L20.9 15.6 L20.7 20.9 L14.4 21Z "
                 "M6.4 15.5 L6.5 12.2 L17.6 12.1 L17.6 15.7 M12 12.1 L12 8.4", "M8.7 3.4 L15.2 3.1 L15.3 8.3 L8.9 8.5Z"),
    ukn_demonstration=(_panel, "M10.1 8.6 L15.7 12.1 L10.3 15.8Z"),
    ukn_layers=_star("batch"),
    ukn_explode=(_star("fit")[0] + "M7.4 7.5 L3.6 3.7 M16.6 7.3 L20.4 3.5 M7.4 16.8 L3.6 20.6 M16.7 16.7 L20.5 20.4",
                 "M9 10.3 L12 8.4 L15.2 10.1 L15.1 14 L12 15.9 L9 14Z"),
    ukn_section=(_terminal("terminal")[0] + "M11.7 3 L12 21", "M14.1 7.3 L18.3 9.8 M14 10.8 L18.3 13.2 M14.1 14.5 L17.1 16.3"),
    ukn_fullscreen=_star("fullscreen"),
    ukn_more=(_bead(5, 12, 1.6) + _bead(19, 11.9, 1.6), _bead(12, 12, 1.6)),
    ukn_reset=_star("reset"),
    ukn_step=("M5 5 L14.7 12 L5.1 19.6Z", "M18.8 4.8 L18.7 19.2"),
    ukn_pause=_star("pause"),
    ukn_copy=(_copy, "M6.6 11.1 L13 10.9 M6.4 14.5 L12.9 14.3 M6.6 17.7 L10.5 17.6"),
    ukn_rich_copy=(_copy, "M6.8 17.4 L9.8 10.5 L13 17.4 M8.3 15 L11.6 14.9"),
    ukn_highlight=("M5.3 14.3 L15.6 3.1 L20.7 8.1 L10.3 18 L5.4 18.2Z M7.6 12 L12.4 16",
                   "M3.7 21.3 Q11 20.8 20.2 21"),
    ukn_note=("M3.1 4.2 L20.9 3.8 L20.6 16.3 L11.8 16.6 L7.2 21 L7.1 16.7 L3.3 16.7Z",
              "M7.1 8.4 L17.1 8.2 M7.3 12.5 L13.2 12.3"),
)

ICONS: dict[str, tuple[str, str]] = {
    "star_lifter/research_icons/" + name: paths for name, paths in _symbols.items()
}
