package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.client.gui.asteria.AsteriaTerminal
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumTerminal

/** Both installations may be visible behind either terminal. Only skip their world draw calls. */
internal object StellarTerminalVisibility {
    @JvmStatic fun coversWorld() = AsteriaTerminal.coversWorld() || MillenniumTerminal.coversWorld()
}
