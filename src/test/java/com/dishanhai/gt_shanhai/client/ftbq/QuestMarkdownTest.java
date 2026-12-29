package com.dishanhai.gt_shanhai.client.ftbq;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QuestMarkdownTest {
    private static Component parse(String line) {
        return QuestMarkdown.parse(line, Component::literal);
    }

    @Test
    void retainsRawNativeLinesAndUnrecognizedMarkup() {
        for (String raw : List.of("", "{@pagebreak}", "{image:icon}", "&$sunset-署名",
                "{\"text\":\"**原文**\"}", "[\"**原文**\"]", "[错误](quest:xyz)",
                "[测试](run_command:/test)", "**未闭合", "1.2.3")) {
            var sentinel = Component.literal(raw);
            assertSame(sentinel, QuestMarkdown.parse(raw, text -> {
                assertEquals(raw, text);
                return sentinel;
            }));
        }
        assertFalse(QuestMarkdown.appliesTo(null));
    }

    @Test
    void keepsBodyStepsAndWarningsDistinct() {
        var header = parse("## 建议流程");
        assertEquals("建议流程", header.getString());
        assertTrue(header.getStyle().isBold());
        assertEquals("1.  打开终端", parse("1. 打开终端").getString());
        assertEquals("•  输入", parse("- 输入").getString());
        assertTrue(parse("> 先备份").getString().endsWith("先备份"));
        var row = parse("按 `P` 查看**计划**");
        assertEquals("按 P 查看计划", row.getString());
        assertTrue(row.getSiblings().get(3).getStyle().isBold());
        assertNull(parse("`/example`").getSiblings().get(0).getStyle().getClickEvent());
    }

    @Test
    void passesCompleteLegacyColorRunsToTheHost() {
        for (String code : List.of("&", "§")) {
            var row = parse("- " + code + "b输入" + code + "r与输出");
            assertEquals("&b输入&r与输出", row.getSiblings().get(1).getString());
        }
    }

    @Test
    void independentLinkTargetsAndNeutralGaps() {
        var row = parse("[蒸汽](quest:46DF4BDA419C56EC)  [初光](quest:40EE58A858334785)");
        assertEquals("› 蒸汽  › 初光", row.getString());
        assertEquals(3, row.getSiblings().size());
        assertNull(row.getSiblings().get(1).getStyle().getClickEvent());
        assertEquals(new ClickEvent(ClickEvent.Action.CHANGE_PAGE, "46DF4BDA419C56EC"),
                row.getSiblings().get(0).getStyle().getClickEvent());
        assertEquals(new ClickEvent(ClickEvent.Action.CHANGE_PAGE, "40EE58A858334785"),
                row.getSiblings().get(2).getStyle().getClickEvent());
        assertTrue(row.getSiblings().get(2).getStyle().isUnderlined());
    }
}
