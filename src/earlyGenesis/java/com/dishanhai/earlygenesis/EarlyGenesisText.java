// Author: dishanhai
package com.dishanhai.earlygenesis;

import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.BufferUtils;

import javax.imageio.ImageIO;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.file.Files;

import static org.lwjgl.opengl.GL32C.*;

/** Draws the shared glyph atlas after scene shading, using aligned physical pixels. */
final class EarlyGenesisText implements AutoCloseable {
    private static final String VERTEX = """
            #version 150
            uniform vec2 Frame;
            in vec2 Position;
            in vec2 UV;
            in vec2 Ink;
            out vec2 glyph;
            out vec2 tint;
            void main() {
                gl_Position = vec4(Position / Frame * vec2(2,-2) + vec2(-1,1), 0, 1);
                glyph = UV;
                tint = Ink;
            }
            """;
    private static final String FRAGMENT = """
            #version 150
            uniform sampler2D Atlas;
            in vec2 glyph;
            in vec2 tint;
            out vec4 color;
            void main() {
                float alpha = texture(Atlas, glyph).r * tint.y;
                color = vec4(mix(Blue, Origin, tint.x) * alpha, alpha);
            }
            """;
    private final String characters;
    final String title;
    private final String[] labels = new String[4];
    private final float[] advances;
    private final int cell, columns, fontSize, atlasWidth, atlasHeight;
    private final int texture, vao, buffer, program, frame;
    private final FloatBuffer vertices = BufferUtils.createFloatBuffer(512 * 6 * 6);

    EarlyGenesisText() throws IOException {
        try (var data = new DataInputStream(EarlyGenesisPass.resource("font.bin"))) {
            cell = data.readInt();
            columns = data.readInt();
            fontSize = data.readInt();
            characters = data.readUTF();
            advances = new float[characters.length()];
            for (int i = 0; i < advances.length; i++) advances[i] = data.readFloat();
        }
        try (var data = new DataInputStream(EarlyGenesisPass.resource(locale() + ".bin"))) {
            for (int i = 0; i < labels.length; i++) labels[i] = data.readUTF();
            title = data.readUTF();
        }
        try (var image = EarlyGenesisPass.resource("font.png")) {
            var atlas = ImageIO.read(image);
            atlasWidth = atlas.getWidth();
            atlasHeight = atlas.getHeight();
            var pixels = BufferUtils.createByteBuffer(atlasWidth * atlasHeight);
            for (int y = 0; y < atlasHeight; y++) {
                for (int x = 0; x < atlasWidth; x++) pixels.put((byte) (atlas.getRGB(x, y) >>> 24));
            }
            pixels.flip();
            texture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, atlasWidth, atlasHeight, 0, GL_RED, GL_UNSIGNED_BYTE, pixels);
            glGenerateMipmap(GL_TEXTURE_2D);
        }
        String palette = EarlyGenesisPass.palette();
        int newline = FRAGMENT.indexOf('\n') + 1;
        program = EarlyGenesisPass.program(VERTEX, FRAGMENT.substring(0, newline) + palette + FRAGMENT.substring(newline),
                "Position", "UV", "Ink");
        frame = glGetUniformLocation(program, "Frame");
        vao = glGenVertexArrays();
        buffer = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, buffer);
        glBufferData(GL_ARRAY_BUFFER, (long) vertices.capacity() * Float.BYTES, GL_STREAM_DRAW);
        for (int i = 0; i < 3; i++) EarlyGenesisPass.attribute(i, 2, 6, i * 2);
    }

    private static String locale() throws IOException {
        var options = FMLPaths.GAMEDIR.get().resolve("options.txt");
        if (Files.isRegularFile(options)) {
            try (var lines = Files.lines(options)) {
                return lines.filter(line -> line.equals("lang:zh_cn") || line.equals("lang:zh_tw"))
                        .map(line -> line.substring(5)).findFirst().orElse("en_us");
            }
        }
        return "en_us";
    }

    void draw(int width, int height, int left, int columnWidth, float construction, String stage) {
        vertices.clear();
        float unit = Math.clamp(Math.min(width, height) / 480f, .5f, 4f);
        float[] rows = {.59f, .66f, .714f, .764f};
        for (int i = 0; i < labels.length; i++) {
            float alpha = Math.clamp((construction - .53f - i * .085f) / .16f, 0, 1);
            if (alpha > 0) line(labels[i], left, columnWidth, height * rows[i], unit * (i == 0 ? 26 : 14), i < 2 ? 1 : .65f, alpha);
        }
        line(stage, left, columnWidth, height * .918f, unit * 13, .82f, 1);
        vertices.flip();
        glUseProgram(program);
        glUniform2f(frame, width, height);
        glBindTexture(GL_TEXTURE_2D, texture);
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, buffer);
        glBufferSubData(GL_ARRAY_BUFFER, 0, vertices);
        glDrawArrays(GL_TRIANGLES, 0, vertices.remaining() / 6);
    }

    private void line(String text, int columnLeft, int width, float y, float size, float ink, float alpha) {
        int count = Math.min(192, text.length());
        float units = 0;
        for (int i = 0; i < count; i++) units += advances[glyph(text.charAt(i))];
        float factor = Math.max(8, Math.min(Math.round(size), width * .88f * fontSize / Math.max(1, units))) / fontSize;
        float measured = 0;
        for (int i = 0; i < count; i++) {
            float advance = advances[glyph(text.charAt(i))] * factor;
            if (measured + advance > width * .88f) { count = i; break; }
            measured += advance;
        }
        float x = columnLeft + (width - measured) * .5f;
        float sizePx = cell * factor;
        for (int i = 0; i < count; i++) {
            int glyph = glyph(text.charAt(i));
            if (text.charAt(i) != ' ') {
                float left = Math.round(x);
                float top = Math.round(y);
                float u = (float) (glyph % columns * cell) / atlasWidth;
                float v = (float) (glyph / columns * cell) / atlasHeight;
                float u2 = u + (float) cell / atlasWidth;
                float v2 = v + (float) cell / atlasHeight;
                vertex(left, top, u, v, ink, alpha);
                vertex(left, top + sizePx, u, v2, ink, alpha);
                vertex(left + sizePx, top, u2, v, ink, alpha);
                vertex(left + sizePx, top, u2, v, ink, alpha);
                vertex(left, top + sizePx, u, v2, ink, alpha);
                vertex(left + sizePx, top + sizePx, u2, v2, ink, alpha);
            }
            x += advances[glyph] * factor;
        }
    }

    private int glyph(char character) {
        int index = characters.indexOf(character);
        return index >= 0 ? index : characters.indexOf('?');
    }

    private void vertex(float x, float y, float u, float v, float ink, float alpha) {
        vertices.put(x).put(y).put(u).put(v).put(ink).put(alpha);
    }

    @Override public void close() {
        glDeleteProgram(program);
        glDeleteBuffers(buffer);
        glDeleteVertexArrays(vao);
        glDeleteTextures(texture);
    }
}
