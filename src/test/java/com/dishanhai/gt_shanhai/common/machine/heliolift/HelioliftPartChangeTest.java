package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import net.minecraft.core.BlockPos;
import org.gtlcore.gtlcore.api.pattern.PatternRetryController;
import org.gtlcore.gtlcore.api.pattern.PatternRetryState;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftPartChangeTest {
    private static final BlockPos CORE = new BlockPos(888, 174, 800);
    private static final BlockPos SOCKET = CORE.offset(0, 2, -2);
    private final MultiblockControllerMachine machine = new MultiblockControllerMachine(holder(CORE));
    private final MultiblockState structure = machine.getMultiblockState();
    private final Retry retry = new Retry();

    private static IMachineBlockEntity holder(BlockPos position) {
        return (IMachineBlockEntity) Proxy.newProxyInstance(IMachineBlockEntity.class.getClassLoader(),
                new Class<?>[]{IMachineBlockEntity.class},
                (obj, method, args) -> method.getName().equals("pos") ? position : null);
    }

    private static final class Retry implements PatternRetryController {
        int checks;

        @Override public PatternRetryState gtlcore$getPatternRetryState() {
            throw new AssertionError("Formed controllers need not have an active retry listener");
        }

        @Override public void gtlcore$queueFormationCheck(long period, boolean first, boolean force) {
            fail("Do not start a parallel formation pass");
        }

        @Override public void gtlcore$onStructureBlockChanged(boolean removed) {
            assertFalse(removed, "The controller is still present");
            checks++;
        }
    }

    @Test void aNewBusMustJoinTheMatchBeforeRoutineStateNotificationsCanBeSkipped() {
        var bus = new ItemBusPartMachine(holder(SOCKET), 1, IO.IN);
        HelioliftPartChange.recheck(structure, retry, bus, true);
        assertEquals(1, retry.checks);
        bus.addedToController(machine);
        structure.getMatchContext().set("parts", Set.of(bus));
        for (int i = 0; i < 20; i++) HelioliftPartChange.recheck(structure, retry, bus, true);
        assertEquals(1, retry.checks);
        bus.removedFromController(machine);
        HelioliftPartChange.recheck(structure, retry, bus, true);
        assertEquals(2, retry.checks);
    }

    @Test void aReplacementAtTheSameCoordinatesCannotReuseTheOldMatch() {
        var old = new FluidHatchPartMachine(holder(SOCKET), 1, IO.OUT, 1_000, 1);
        var replacement = new FluidHatchPartMachine(holder(SOCKET), 1, IO.OUT, 1_000, 1);
        old.addedToController(machine);
        replacement.addedToController(machine);
        structure.getMatchContext().set("parts", Set.of(old));
        HelioliftPartChange.recheck(structure, retry, replacement, true);
        assertEquals(1, retry.checks);
        structure.getMatchContext().set("parts", Set.of(replacement));
        HelioliftPartChange.recheck(structure, retry, replacement, true);
        assertEquals(1, retry.checks);
    }

    @Test void forbiddenCellsAndMissingEntitiesCannotBeTreatedAsRoutineUpdates() {
        var bus = new ItemBusPartMachine(holder(SOCKET), 1, IO.OUT);
        bus.addedToController(machine);
        structure.getMatchContext().set("parts", Set.of(bus));
        HelioliftPartChange.recheck(structure, retry, bus, false);
        HelioliftPartChange.recheck(structure, retry, null, false);
        assertEquals(2, retry.checks);
    }
}
