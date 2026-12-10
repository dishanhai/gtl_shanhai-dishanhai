package com.dishanhai.gt_shanhai.common.easteregg

import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.event.entity.player.PlayerEvent
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import sun.misc.Unsafe

class EasterEggPlayerLifecycleTest {
    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `clone drops the original state without changing other players or the replacement`(death: Boolean) {
        val unsafe = Unsafe::class.java.getDeclaredField("theUnsafe").let {
            it.isAccessible = true
            it.get(null) as Unsafe
        }
        val original = unsafe.allocateInstance(ServerPlayer::class.java) as ServerPlayer
        val replacement = unsafe.allocateInstance(ServerPlayer::class.java) as ServerPlayer
        val unrelated = unsafe.allocateInstance(ServerPlayer::class.java) as ServerPlayer
        val stateType = EasterEggServerEvents::class.java.declaredClasses.first { it.simpleName == "PlayerState" }
        val stateConstructor = stateType.getDeclaredConstructor().apply { isAccessible = true }
        val originalState = stateConstructor.newInstance()
        val replacementState = stateConstructor.newInstance()
        val unrelatedState = stateConstructor.newInstance()
        val playersField = EasterEggServerEvents::class.java.getDeclaredField("players").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val players = playersField.get(null) as MutableMap<ServerPlayer, Any>
        try {
            players[original] = originalState
            players[replacement] = replacementState
            players[unrelated] = unrelatedState
            EasterEggServerEvents.cloned(PlayerEvent.Clone(replacement, original, death))
            assertFalse(players.containsKey(original), "the replaced entity and any queued actions must be unrooted")
            assertSame(replacementState, players[replacement])
            assertSame(unrelatedState, players[unrelated])
        } finally {
            players.remove(original)
            players.remove(replacement)
            players.remove(unrelated)
        }
    }
}
