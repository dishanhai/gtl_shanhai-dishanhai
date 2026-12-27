package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.client.gui.asteria.AsteriaTerminal
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftTerminal
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumTerminal
import net.minecraft.client.Minecraft

/** Skip only the world pass behind an opaque terminal. */
internal object StellarTerminalVisibility {
    @JvmStatic fun coversWorld() = Minecraft.getInstance().screen is HelioliftTerminal ||
        AsteriaTerminal.coversWorld() || MillenniumTerminal.coversWorld()
}
