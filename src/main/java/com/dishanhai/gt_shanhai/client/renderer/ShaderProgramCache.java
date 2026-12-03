package com.dishanhai.gt_shanhai.client.renderer;

import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.zip.CRC32;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static org.lwjgl.opengl.ARBGetProgramBinary.*;
import static org.lwjgl.opengl.GL32C.*;
import static org.lwjgl.opengl.GL43C.GL_COMPUTE_SHADER;

/** Optional local cache of linked driver programs. The GLSL remains the source of truth. */
public final class ShaderProgramCache {
    private static final int MAGIC = 0x47535031; // GSP1
    private static final int MAX_BINARY_BYTES = 8 * 1024 * 1024;

    private ShaderProgramCache() {}

    public static int graphics(String slot, String vertex, String fragment, String output, String... attributes) {
        return link(directory(), slot, vertex, fragment, null, output, attributes);
    }

    public static int compute(String slot, String source) {
        return link(directory(), slot, null, null, source, null);
    }

    static int link(Path directory, String slot, String vertex, String fragment, String compute,
                    String output, String... attributes) {
        var caps = GL.getCapabilities();
        boolean cache = directory != null && (caps.OpenGL41 || caps.GL_ARB_get_program_binary)
                && glGetInteger(GL_NUM_PROGRAM_BINARY_FORMATS) > 0;
        Path file = cache ? directory.resolve(slot + ".bin") : null;
        byte[] key = cache ? key(vertex, fragment, compute, output, attributes) : null;
        int program = glCreateProgram();
        boolean ready = false;
        int vs = 0, fs = 0, cs = 0;
        try {
            if (cache && load(file, key, program)) {
                ready = true;
                return program;
            }
            if (cache) glProgramParameteri(program, GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL_TRUE);
            if (compute != null) {
                cs = compile(slot, GL_COMPUTE_SHADER, compute);
                glAttachShader(program, cs);
            } else {
                vs = compile(slot, GL_VERTEX_SHADER, vertex);
                fs = compile(slot, GL_FRAGMENT_SHADER, fragment);
                glAttachShader(program, vs);
                glAttachShader(program, fs);
                for (int i = 0; i < attributes.length; i++) glBindAttribLocation(program, i, attributes[i]);
                if (output != null) glBindFragDataLocation(program, 0, output);
            }
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
                throw new IllegalStateException(slot + ": " + glGetProgramInfoLog(program));
            }
            if (vs != 0) glDetachShader(program, vs);
            if (fs != 0) glDetachShader(program, fs);
            if (cs != 0) glDetachShader(program, cs);
            if (cache) save(file, key, program);
            ready = true;
            return program;
        } finally {
            if (vs != 0) glDeleteShader(vs);
            if (fs != 0) glDeleteShader(fs);
            if (cs != 0) glDeleteShader(cs);
            if (!ready) glDeleteProgram(program);
        }
    }

    private static Path directory() {
        if (!Boolean.getBoolean("gtsh.glProgramCache")) return null;
        var game = FMLPaths.GAMEDIR.get();
        return game == null ? null : game.resolve("cache/gt_shanhai/gl-programs");
    }

    private static int compile(String slot, int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) != GL_FALSE) return shader;
        String error = glGetShaderInfoLog(shader);
        glDeleteShader(shader);
        throw new IllegalStateException(slot + ": " + error);
    }

    private static byte[] key(String vertex, String fragment, String compute, String output, String[] attributes) {
        try {
            var hash = MessageDigest.getInstance("SHA-256");
            add(hash, glGetString(GL_VENDOR), glGetString(GL_RENDERER), glGetString(GL_VERSION),
                    glGetString(GL_SHADING_LANGUAGE_VERSION), Integer.toString(glGetInteger(GL_CONTEXT_PROFILE_MASK)),
                    vertex, fragment, compute, output);
            add(hash, attributes);
            return hash.digest();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static void add(MessageDigest hash, String... values) {
        for (String value : values) {
            var bytes = value == null ? null : value.getBytes(StandardCharsets.UTF_8);
            hash.update(ByteBuffer.allocate(4).putInt(bytes == null ? -1 : bytes.length).array());
            if (bytes != null) hash.update(bytes);
        }
    }

    private static boolean load(Path file, byte[] key, int program) {
        try (var in = new DataInputStream(Files.newInputStream(file)); var stack = MemoryStack.stackPush()) {
            if (in.readInt() != MAGIC || !Arrays.equals(key, in.readNBytes(key.length))) return false;
            int format = in.readInt();
            int length = in.readInt();
            int checksum = in.readInt();
            if (length <= 0 || length > MAX_BINARY_BYTES) return false;
            byte[] bytes = in.readNBytes(length);
            if (bytes.length != length || in.read() != -1 || crc(bytes) != checksum) return false;
            var formats = stack.mallocInt(glGetInteger(GL_NUM_PROGRAM_BINARY_FORMATS));
            glGetIntegerv(GL_PROGRAM_BINARY_FORMATS, formats);
            for (int i = 0; i < formats.capacity(); i++) {
                if (formats.get(i) != format) continue;
                ByteBuffer binary = org.lwjgl.system.MemoryUtil.memAlloc(length);
                try {
                    glProgramBinary(program, format, binary.put(bytes).flip());
                    return glGetProgrami(program, GL_LINK_STATUS) != GL_FALSE;
                } finally {
                    org.lwjgl.system.MemoryUtil.memFree(binary);
                }
            }
        } catch (IOException ignored) {
            // Missing or unreadable cache: compile from GLSL.
        }
        return false;
    }

    private static void save(Path file, byte[] key, int program) {
        int size = glGetProgrami(program, GL_PROGRAM_BINARY_LENGTH);
        if (size <= 0 || size > MAX_BINARY_BYTES) return;
        ByteBuffer binary = org.lwjgl.system.MemoryUtil.memAlloc(size);
        try (var stack = MemoryStack.stackPush()) {
            var length = stack.mallocInt(1);
            var format = stack.mallocInt(1);
            glGetProgramBinary(program, length, format, binary);
            if (length.get(0) <= 0 || length.get(0) > size) return;
            byte[] bytes = new byte[length.get(0)];
            binary.get(bytes);
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "gl-program-", ".tmp");
            try {
                try (var out = new DataOutputStream(Files.newOutputStream(temp))) {
                    out.writeInt(MAGIC);
                    out.write(key);
                    out.writeInt(format.get(0));
                    out.writeInt(bytes.length);
                    out.writeInt(crc(bytes));
                    out.write(bytes);
                }
                Files.move(temp, file, ATOMIC_MOVE, REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException ignored) {
            // Cache writes are optional even when a shader successfully links.
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(binary);
        }
    }

    private static int crc(byte[] bytes) {
        var crc = new CRC32();
        crc.update(bytes);
        return (int) crc.getValue();
    }
}

