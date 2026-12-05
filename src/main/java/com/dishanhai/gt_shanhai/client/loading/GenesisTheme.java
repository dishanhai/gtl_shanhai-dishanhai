package com.dishanhai.gt_shanhai.client.loading;

import java.util.Locale;

final class GenesisTheme {
    static final String SHADERS = "/assets/gt_shanhai/shaders/loading/genesis/";
    static final int VOID = 0x000000;
    static final int SPACE = 0x101A2B;
    static final int SILVER = 0xCED8E5;
    static final int ORIGIN = 0xF0F6FF;
    static final int BLUE = 0x78C9F2;
    static final int GOLD = 0xE7BB85;
    static final int VIOLET = 0x7776AC;
    static final int MUTED = 0x91A7BC;

    private GenesisTheme() {}

    static String screenShader(String source, String emblem) {
        String marker = "// @emblem@";
        long nextLine = source.lines().takeWhile(line -> !line.equals(marker)).count() + 2;
        return shader(source.replace(marker, "#line 1 1\n" + emblem + "\n#line " + nextLine + " 0"));
    }

    static String shader(String source) {
        int line = source.indexOf('\n') + 1;
        return source.substring(0, line)
                + color("Void", VOID) + color("Space", SPACE) + color("Silver", SILVER)
                + color("Origin", ORIGIN) + color("Blue", BLUE) + color("Gold", GOLD)
                + color("Violet", VIOLET) + color("Muted", MUTED) + "#line 2\n" + source.substring(line);
    }

    private static String color(String name, int rgb) {
        return String.format(Locale.ROOT, "const vec3 %s = vec3(%.8f, %.8f, %.8f);%n", name,
                (rgb >> 16) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
    }
}
