// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch
import com.dishanhai.sh_better_ui.kernel.api.search.FacetedSearch.Facet

internal data class AppliedFilterState(val conditions: Set<Facet>)

internal data class DraftFilterState(val conditions: Set<Facet>) {
    fun toggle(condition: Facet) = DraftFilterState(
        if (condition in conditions) conditions - condition else conditions + condition
    )
}

internal class PreviewFilterState<T>(private val search: FacetedSearch<T>, draft: DraftFilterState) {
    var matches: List<T> = search.results(draft.conditions)
        private set
    var counts: Map<Facet, Int> = search.counts(draft.conditions)
        private set

    fun update(draft: DraftFilterState) {
        matches = search.results(draft.conditions)
        counts = search.counts(draft.conditions)
    }
}
