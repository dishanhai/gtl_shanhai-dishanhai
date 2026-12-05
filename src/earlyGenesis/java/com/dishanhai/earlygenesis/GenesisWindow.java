// Author: dishanhai
package com.dishanhai.earlygenesis;

import net.minecraftforge.fml.loading.FMLConfig;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.ImmediateWindowProvider;
import net.minecraftforge.fml.earlydisplay.DisplayWindow;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.glfw.Callbacks;

import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Files;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static net.minecraftforge.fml.loading.FMLConfig.ConfigValue.*;
import static org.lwjgl.glfw.GLFW.*;

/** Forge's SERVICE-layer provider. Only the GLFW window is handed to Minecraft. */
public final class GenesisWindow implements ImmediateWindowProvider {
    private final Object contextLock = new Object();
    private long window;
    private volatile long framebufferSize;
    private String version;
    private ScheduledExecutorService frames;
    private EarlyGenesisPass pass;
    private MethodHandle overlay;
    private DisplayWindow stock;
    private boolean handedOff;
    private boolean reduced;
    private boolean minimal;
    private boolean animateBackground;
    private boolean legacyStyle;
    private boolean nebula, stardust;
    private int detail;

    @Override public String name() { return "gt_shanhai_genesis"; }

    @Override public Runnable initialize(String[] arguments) {
        String configured = preferences();
        if (!flag(configured, "startup", true)) return initializeStock(arguments);
        if (!glfwInit()) throw new IllegalStateException("Unable to initialize the Forge Genesis window");
        int width = FMLConfig.getIntConfigValue(EARLY_WINDOW_WIDTH);
        int height = FMLConfig.getIntConfigValue(EARLY_WINDOW_HEIGHT);
        boolean maximized = FMLConfig.getBoolConfigValue(EARLY_WINDOW_MAXIMIZED);
        for (int i = 0; i < arguments.length; i++) {
            switch (arguments[i]) {
                case "--width" -> width = Integer.parseInt(arguments[++i]);
                case "--height" -> height = Integer.parseInt(arguments[++i]);
                case "--earlywindow.maximized" -> maximized = true;
            }
        }
        minimal = Pattern.compile("\"brandIntro\"\\s*:\\s*\"MINIMAL\"").matcher(configured).find();
        reduced = minimal || flag(configured, "reduceMotion", false) || flag(configured, "reducedMotion", false)
                || Boolean.getBoolean("gt_shanhai.early.reduceMotion");
        animateBackground = !reduced && flag(configured, "backgroundAnimation", true);
        legacyStyle = flag(configured, "legacyStyle", false);
        nebula = flag(configured, "nebulaEffect", true);
        stardust = flag(configured, "stardustEffect", true);
        var quality = Pattern.compile("\"quality\"\\s*:\\s*\"(ULTRA|HIGH|MEDIUM|LOW)\"").matcher(configured);
        detail = quality.find() ? switch (quality.group(1)) {
            case "ULTRA" -> 0;
            case "MEDIUM" -> 2;
            case "LOW" -> 3;
            default -> 1;
        } : 1;
        var skipped = FMLConfig.<String>getListConfigValue(EARLY_WINDOW_SKIP_GL_VERSIONS);
        for (String candidate : new String[]{"4.6", "4.5", "4.3", "4.1", "3.3", "3.2"}) {
            if (skipped.contains(candidate)) continue;
            glfwDefaultWindowHints();
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, candidate.charAt(0) - '0');
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, candidate.charAt(2) - '0');
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_MAXIMIZED, maximized ? GLFW_TRUE : GLFW_FALSE);
            window = glfwCreateWindow(Math.max(1, width), Math.max(1, height), "", 0, 0);
            if (window != 0) break;
        }
        if (window == 0) return initializeStock(arguments);
        version = glfwGetWindowAttrib(window, GLFW_CONTEXT_VERSION_MAJOR) + "."
                + glfwGetWindowAttrib(window, GLFW_CONTEXT_VERSION_MINOR);
        try {
            glfwMakeContextCurrent(window);
            glfwSwapInterval(0);
            GL.createCapabilities();
            pass = new EarlyGenesisPass(System.nanoTime());
            glfwSetWindowTitle(window, pass.title());
            try (var stack = MemoryStack.stackPush()) {
                var w = stack.mallocInt(1);
                var h = stack.mallocInt(1);
                glfwGetFramebufferSize(window, w, h);
                resize(w.get(0), h.get(0));
            }
            glfwSetFramebufferSizeCallback(window, (handle, w, h) -> resize(w, h));
            draw();
        } catch (IOException | RuntimeException failure) {
            if (pass != null) pass.close();
            Callbacks.glfwFreeCallbacks(window);
            glfwDestroyWindow(window);
            window = 0;
            System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING,
                    "Unable to create Forge Genesis resources. Starting the Forge window", failure);
        } finally {
            glfwMakeContextCurrent(0);
            GL.setCapabilities(null);
        }
        if (window == 0) return initializeStock(arguments);
        glfwShowWindow(window);
        frames = Executors.newSingleThreadScheduledExecutor(work -> {
            Thread thread = new Thread(work, "GTSH Early Genesis");
            thread.setDaemon(true);
            return thread;
        });
        frames.scheduleWithFixedDelay(this::paint, 0, reduced ? 45 : 30, TimeUnit.MILLISECONDS);
        return this::periodicTick;
    }

    private Runnable initializeStock(String[] arguments) {
        stock = new DisplayWindow();
        return stock.initialize(arguments);
    }

    private static String preferences() {
        var file = FMLPaths.CONFIGDIR.get().resolve("gt_shanhai/client/loading_animation.json");
        if (!Files.isRegularFile(file)) return "";
        try {
            return Files.readString(file);
        } catch (IOException failure) {
            System.getLogger(GenesisWindow.class.getName()).log(System.Logger.Level.WARNING, "Unable to read Genesis preferences", failure);
            return "";
        }
    }

    // The client writes unique preference keys. The service does not load its JSON or UI dependencies.
    private static boolean flag(String configuration, String key, boolean defaultValue) {
        var value = Pattern.compile("\"" + key + "\"\\s*:\\s*(true|false)\\b").matcher(configuration);
        return value.find() ? Boolean.parseBoolean(value.group(1)) : defaultValue;
    }

    private void resize(int width, int height) {
        framebufferSize = (long) width << 32 | Integer.toUnsignedLong(height);
    }

    private void paint() {
        synchronized (contextLock) {
            if (handedOff) return;
            glfwMakeContextCurrent(window);
            GL.setCapabilities(pass.capabilities());
            try {
                draw();
            } catch (RuntimeException failure) {
                System.getLogger(getClass().getName()).log(System.Logger.Level.ERROR, "Forge Genesis rendering stopped", failure);
                frames.shutdown();
            } finally {
                GL.setCapabilities(null);
                glfwMakeContextCurrent(0);
            }
        }
    }

    private void draw() {
        long size = framebufferSize;
        int width = (int) (size >>> 32);
        int height = (int) size;
        if (width <= 0 || height <= 0) return;
        pass.draw(width, height, System.nanoTime(), reduced, minimal, animateBackground, legacyStyle,
                detail, nebula, stardust);
        glfwSwapBuffers(window);
    }

    @Override public long setupMinecraftWindow(IntSupplier width, IntSupplier height, Supplier<String> title,
                                               LongSupplier monitor) {
        if (stock != null) return stock.setupMinecraftWindow(width, height, title, monitor);
        frames.shutdown();
        synchronized (contextLock) {
            handedOff = true;
            glfwMakeContextCurrent(window);
            GL.setCapabilities(pass.capabilities());
            pass.close();
            GL.setCapabilities(null);
            glfwSetFramebufferSizeCallback(window, null).free();
            glfwSetWindowTitle(window, title.get());
        }
        return window;
    }

    @Override public boolean positionWindow(Optional<Object> monitor, IntConsumer width, IntConsumer height,
                                            IntConsumer x, IntConsumer y) {
        if (stock != null) return stock.positionWindow(monitor, width, height, x, y);
        try (var stack = MemoryStack.stackPush()) {
            var first = stack.mallocInt(1);
            var second = stack.mallocInt(1);
            glfwGetWindowSize(window, first, second);
            width.accept(first.get(0));
            height.accept(second.get(0));
            glfwGetWindowPos(window, first, second);
            x.accept(first.get(0));
            y.accept(second.get(0));
        }
        return true;
    }

    @Override public void updateFramebufferSize(IntConsumer width, IntConsumer height) {
        if (stock != null) { stock.updateFramebufferSize(width, height); return; }
        long size = framebufferSize;
        width.accept((int) (size >>> 32));
        height.accept((int) size);
    }

    @Override public void updateModuleReads(ModuleLayer game) {
        if (stock != null) { stock.updateModuleReads(game); return; }
        var forge = game.findModule("forge").orElseThrow();
        var factory = Class.forName(forge, "net.minecraftforge.client.loading.NoVizFallback");
        if (factory == null) throw new IllegalStateException("Missing Forge client overlay factory");
        try {
            overlay = MethodHandles.publicLookup().findStatic(factory, "loadingOverlay", MethodType.methodType(
                    Supplier.class, Supplier.class, Supplier.class, Consumer.class, boolean.class));
        } catch (NoSuchMethodException | IllegalAccessException failure) {
            throw new IllegalStateException("Incompatible Forge client overlay factory", failure);
        }
    }

    @Override @SuppressWarnings("unchecked")
    public <T> Supplier<T> loadingOverlay(Supplier<?> minecraft, Supplier<?> reload, Consumer<Optional<Throwable>> result,
                                          boolean fade) {
        if (stock != null) return stock.loadingOverlay(minecraft, reload, result, fade);
        try {
            return (Supplier<T>) overlay.invokeExact(minecraft, reload, result, fade);
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Unable to create the Minecraft loading overlay", failure);
        }
    }

    @Override public void periodicTick() {
        if (stock != null) { stock.periodicTick(); return; }
        if (handedOff) return;
        glfwPollEvents();
        if (glfwWindowShouldClose(window)) System.exit(0);
    }

    @Override public String getGLVersion() { return stock == null ? version : stock.getGLVersion(); }
}
