package com.dishanhai.gt_shanhai.client.ftbq;

import dev.ftb.mods.ftbquests.quest.Quest;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One source line always yields one component, including empty lines and FTB page boundaries. */
public final class QuestMarkdown {
    private static final long CHAPTER = 0x2230D4429F5433C3L;
    private static final int SKY = 0x9ECFFF;
    private static final int AMBER = 0xFFD693;
    private static final int MINT = 0x9FE8DF;
    private static final Pattern STEP = Pattern.compile("^(\\d{1,3})\\. +");
    private static final Pattern INLINE = Pattern.compile(
            "\\[([^\\]\\[\\n]{1,100})]\\(quest:([0-9a-fA-F]{16})\\)" +
            "|\\*\\*([^*\\n]+)\\*\\*|`([^`\\n]+)`");

    private QuestMarkdown() {}

    public static boolean appliesTo(Quest quest) {
        return quest != null && quest.getChapter() != null && quest.getChapter().getId() == CHAPTER;
    }

    /** Keep the host parser for native JSON, images, translations, FCS effects and ordinary colors. */
    public static Component parse(String raw, Function<String, Component> original) {
        if (raw.isBlank() || raw.indexOf('{') >= 0 || raw.stripLeading().startsWith("[\"") ||
                raw.contains("&$") || raw.contains("&^")) {
            return original.apply(raw);
        }
        String text = raw.replace('\u00a7', '&');
        MutableComponent line = Component.empty();
        if (text.startsWith("## ") || text.startsWith("### ") || text.startsWith("# ")) {
            text = text.substring(text.indexOf(' ') + 1);
            line.setStyle(Style.EMPTY.withColor(SKY).withBold(true));
        } else if (text.startsWith("> ")) {
            line.append(Component.literal("▎ ").withStyle(s -> s.withColor(AMBER)));
            line.setStyle(Style.EMPTY.withColor(AMBER));
            text = text.substring(2);
        } else if (text.startsWith("- ")) {
            line.append(Component.literal("•  ").withStyle(s -> s.withColor(SKY)));
            text = text.substring(2);
        } else {
            Matcher step = STEP.matcher(text);
            if (step.find()) {
                line.append(Component.literal(step.group(1) + ".  ").withStyle(s -> s.withColor(MINT).withBold(true)));
                text = text.substring(step.end());
            }
        }

        Matcher token = INLINE.matcher(text);
        int cursor = 0;
        while (token.find()) {
            if (cursor < token.start()) line.append(original.apply(text.substring(cursor, token.start())));
            if (token.group(1) != null) {
                // Only chapter navigation. External links keep FTB's native confirmation dialog.
                ClickEvent jump = new ClickEvent(ClickEvent.Action.CHANGE_PAGE, token.group(2));
                line.append(Component.literal("› " + token.group(1))
                        .withStyle(s -> s.withColor(SKY).withUnderlined(true).withClickEvent(jump)));
            } else if (token.group(3) != null) {
                line.append(Component.literal(token.group(3)).withStyle(s -> s.withBold(true)));
            } else {
                line.append(Component.literal(token.group(4)).withStyle(s -> s.withColor(MINT)));
            }
            cursor = token.end();
        }
        if (cursor == 0 && text.equals(raw) && line.getSiblings().isEmpty()) return original.apply(raw);
        if (cursor < text.length()) line.append(original.apply(text.substring(cursor)));
        return line;
    }
}
