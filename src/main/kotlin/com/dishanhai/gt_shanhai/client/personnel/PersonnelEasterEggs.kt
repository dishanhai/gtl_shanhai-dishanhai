// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Event
import com.dishanhai.gt_shanhai.client.culture.EasterEggClient

/** Local UI observations do not enter the personnel certification protocol. */
internal object PersonnelEasterEggs {
    fun tap(trigger: String) {
        EasterEggClient.dispatch(Event.PERSONNEL_TAP, trigger)
    }
}
