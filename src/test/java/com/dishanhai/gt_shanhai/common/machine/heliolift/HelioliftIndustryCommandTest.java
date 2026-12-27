package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProductionCommands.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftIndustryCommandTest {
    private static final String PREFIX = "gt_shanhai.heliolift.production.";

    private static TranslatableContents message(Component line, String name) {
        var contents = assertInstanceOf(TranslatableContents.class, line.getContents());
        assertEquals(PREFIX + name, contents.getKey());
        return contents;
    }

    private static Plan pair() {
        return new Plan("Two beams", List.of(new Order("dwarf_matter", List.of(new Group(1, 0x05)),
                Policy.BATCHES, 0, 1)));
    }

    private static HelioliftStatus.Sample classicSample() {
        var step = new HelioliftStatus.Step(10, HelioliftStatus.Kind.WORK, 6, 6, 0, 15_728_640, 30, 0);
        return new HelioliftStatus.Sample("READY", 63, 0, List.of(), step, step, null, null, List.of());
    }

    @Test
    void switchingPlansDisablesLegacyStartAndUpgradeWithoutBlockingOtherControls() {
        var f = new HelioliftIndustrialFixture(Tier.STANDARD);
        assertNull(restriction(f.s, Control.RUN));
        assertNull(restriction(f.s, Control.UPGRADE));
        var before = HelioliftStarRegistry.snapshot(f.ledger, f.star, 1, classicSample()).operation().orElseThrow();
        assertEquals("READY", before.condition());
        assertEquals(15_728_640, before.euPerTick());
        f.start(pair());
        assertEquals("industrial.run", restriction(f.s, Control.RUN));
        assertEquals("industrial.upgrade", restriction(f.s, Control.UPGRADE));
        assertEquals("pause", restriction(f.s, Control.RETIRE));
        assertEquals("pause", restriction(f.s, Control.UNBIND));
        for (var action : List.of(Control.PAUSE, Control.DRAIN, Control.CAP, Control.EXPORT,
                Control.REFUND, Control.RELINK)) assertNull(restriction(f.s, action), action.name());

        // A stale observation from the previous classic job must not be published as industrial work.
        var snapshot = HelioliftStarRegistry.snapshot(f.ledger, f.star, 2, classicSample());
        var operation = snapshot.operation().orElseThrow();
        assertEquals("INDUSTRIAL", operation.condition());
        assertEquals("RUN", operation.mode());
        assertEquals(f.s.site.all, operation.unknownMask());
        assertEquals(0, operation.openMask());
        assertEquals(0, operation.parallel());
        assertEquals(0, operation.euPerTick());
        assertEquals(0, operation.waterPerTick());
    }

    @Test
    void retirePreviewCountsBothBeamsAndNeverSpendsOrRestoresQuota() {
        var f = new HelioliftIndustrialFixture(Tier.STANDARD);
        f.start(pair());
        f.tick(f.s.site.all);
        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, Control.PAUSE, 0));
        var before = HelioliftStarRegistry.snapshot(f.ledger, f.star, 3, null);
        assertEquals(2, before.active());
        assertEquals(before.issued(), before.free() + before.active() + before.completed() + before.lost());
        assertEquals("PAUSED", before.operation().orElseThrow().mode());
        assertEquals(58, before.operation().orElseThrow().credit());
        assertNull(restriction(f.s, Control.RETIRE));
        assertEquals("industrial.empty", restriction(f.s, Control.UNBIND));
        var retirement = message(loss(f.s, Control.RETIRE), "industrial.retire");
        assertArrayEquals(new Object[]{2, 2, 2, before.free()}, retirement.getArgs());
        var status = industrialDetails(f.star);
        var station = message(status.get(0), "industrial.station").getArgs();
        assertEquals(1, station[0]);
        message((Component) station[1], "mode.paused");
        assertEquals(2, station[5]);
        assertEquals(58, station[6]);
        assertArrayEquals(new Object[]{2, 2, 1, 0, 0}, message(status.get(1), "industrial.quota").getArgs());
        assertEquals(before, HelioliftStarRegistry.snapshot(f.ledger, f.star, 3, null));

        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, Control.RETIRE, 0));
        var after = HelioliftStarRegistry.snapshot(f.ledger, f.star, 4, null);
        assertEquals(before.free(), after.free());
        assertEquals(0, after.active());
        assertEquals(2, after.lost());
        assertEquals("industrial.idle", restriction(f.s, Control.RETIRE));
        assertNull(restriction(f.s, Control.UNBIND));
        var unbind = loss(f.s, Control.UNBIND);
        message(unbind, "unbind");
        var warning = unbind.getSiblings().get(unbind.getSiblings().size() - 1);
        assertArrayEquals(new Object[]{2, 0, 1, 58}, message(warning, "industrial.unbind").getArgs());
    }

    @Test
    void pendingIndustrialOutputBlocksUnbindAndKeepsAmountsBeyondAnInt() {
        var f = new HelioliftIndustrialFixture(Tier.O);
        f.link.insertLimit = 0;
        f.start(new Plan("Ring", List.of(new Order("cosmic_torrent", List.of(new Group(1, 0xff)),
                Policy.BATCHES, 0, 1))));
        for (int tick = 0; tick < HelioliftTariff.DURATION; tick++) f.tick(f.s.site.all);
        if (f.s.mode() != HelioliftAccount.Mode.PAUSED)
            assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, Control.PAUSE, 0));
        assertEquals(0, f.s.industry.active());
        assertEquals(56_000_000_000L, f.s.industry.pending());
        assertEquals("industrial.empty", restriction(f.s, Control.UNBIND));
        var goods = message(industrialDetails(f.star).get(2), "industrial.goods").getArgs();
        assertEquals(f.s.industry.held(), goods[0]);
        assertEquals(f.s.industry.pending(), goods[1]);
    }

    @Test
    void allCommandMessagesAndIndustrialCouplerRolesHaveTranslations() throws IOException {
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var lang = JsonParser.parseString(Files.readString(Path.of(
                    "src/main/resources/assets/gt_shanhai/lang/" + locale + ".json"))).getAsJsonObject();
            for (String key : List.of("run", "upgrade", "idle", "empty", "order", "retire", "unbind",
                    "station", "quota", "goods", "limit", "ports"))
                assertFalse(lang.get(PREFIX + "industrial." + key).getAsString().isBlank(), locale + " " + key);
            for (var role : HelioliftSite.Port.values()) {
                String key = PREFIX + "industrial.port." + role.name().toLowerCase(Locale.ROOT);
                assertFalse(lang.get(key).getAsString().isBlank(), locale + " " + key);
            }
        }
    }
}
