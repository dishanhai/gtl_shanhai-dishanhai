package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.client.loading.BrandLoading;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterHudTarget;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterHudTelemetry.Snapshot;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterHudTelemetry.State;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarBootEffect;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarHudEffect;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarHudMode;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarHudMotion;
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation;
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Objects;

import static com.dishanhai.gt_shanhai.client.gui.starlifter.StellarHudStyle.*;
import static com.dishanhai.gt_shanhai.client.gui.starlifter.StellarTerminalBoot.window;

/** One visible panel and one motion clock. Jade owns placement, scaling, and third-party rows. */
public final class StellarHudPanel {
    private static final int WIDTH = 224, HEADER_RULE = 40, COMPACT_HEADER_RULE = 24, METER_TOP = 61, METER_HEIGHT = 15;
    private static final int HISTORY = 20;
    private static final int ALERT_HEIGHT = 11;
    private static final float ALPHA_FLOOR = .035f;
    private static final Component EMPTY = Component.empty();
    private static final int FULL_BRIGHT = 0xf000f0;

    private final StellarEngineeringArt art = new StellarEngineeringArt();
    private final StellarTerminalBoot boot = new StellarTerminalBoot();
    private final InterruptibleAnimation visibility = track(0), change = track(1);
    private final InterruptibleAnimation reserve = track(0), progress = track(0), tone = track(1);
    private final Digits reserveDigits = new Digits(), progressDigits = new Digits();
    private final float[] history = new float[HISTORY];
    private final long[] historyTime = new long[HISTORY];
    private StarLifterHudCache.Target target, previousTarget;
    private StellarTerminalBoot.Device device;
    private StellarHudReadout.Header header, previousHeader;
    private StellarHudReadout readout;
    private List<StellarTelemetryField> fields = List.of();
    private StellarBootReadout bootReadout;
    private Snapshot snapshot, trended;
    private ClientLevel world;
    private BlockPos controller;
    private long incarnation, lastSample, syncedAt, now;
    private long lastFrame;
    private int slowFrames, fastFrames;
    private boolean frameLimited;
    private int width, historySize, historyIndex, previousTone;
    private int bootHeight, bodyBudget, coldMs, fastMs, warmMs, cacheMs, resources;
    private boolean compact;
    private boolean detailed, showBrand, meters, departing, detailHeld, jadeIcon, nativeCoreCoordinates;
    private boolean brandMotion, iconsMotion, scanMotion, glowMotion, digitMotion, bootText, bootBrand,
            bootDevice, bootScan, bootMorph, bootMotto, bootSpatial, bootEnabled;
    private float presence, visualAlpha, contentMix, colorMix, previousWeight = 1;
    private double phase;
    private Font font;
    private Language language;
    private Component detailKey = EMPTY;
    private String locale;
    private String narration = "";
    private StellarHudStyle.Palette palette;
    private static int resourceGeneration;

    @Mod.EventBusSubscriber(modid = "gt_shanhai", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Resources {
        @SubscribeEvent
        public static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)
                    manager -> resourceGeneration++);
        }
    }

    public int configure(StarLifterHudCache.Target next, boolean showDetails, boolean icon, boolean animated, Component key,
                         StellarHudMode mode, boolean nativeCoordinates, int widthBudget, int heightBudget) {
        var client = Minecraft.getInstance();
        int nextWidth = Math.clamp(widthBudget, 110, WIDTH);
        bodyBudget = heightBudget;
        compact = heightBudget < 120;
        if (world != next.level() || font != client.font || language != Language.getInstance() || resources != resourceGeneration) {
            reset();
            world = next.level();
            font = client.font;
            language = Language.getInstance();
            locale = client.getLanguageManager().getSelected();
            resources = resourceGeneration;
        }
        boolean sameLayout = width == nextWidth && jadeIcon == icon;
        width = nextWidth;
        jadeIcon = icon;
        if (showBrand != ShanhaiUiClientConfig.stellarHudBrandDetails() || !key.equals(detailKey)
                || nativeCoreCoordinates != nativeCoordinates) readout = null;
        nativeCoreCoordinates = nativeCoordinates;
        detailKey = key;
        detailHeld = showDetails || mode == StellarHudMode.ENGINEERING;
        meters = mode != StellarHudMode.MINIMAL && next.role() == StarLifterHudTarget.CORE;
        showBrand = ShanhaiUiClientConfig.stellarHudBrandDetails();
        var requested = StellarHudMotion.current();
        if (BrandLoading.reducedMotion() && requested.ordinal() < StellarHudMotion.REDUCED.ordinal()) {
            requested = StellarHudMotion.REDUCED;
        }
        if (frameLimited && ShanhaiUiClientConfig.stellarHudAdaptiveMotion()
                && requested.ordinal() < StellarHudMotion.PERFORMANCE.ordinal()) requested = StellarHudMotion.PERFORMANCE;
        var limit = ShanhaiUiClientConfig.stellarBootQuality();
        boolean enabled = StellarBootEffect.ENABLED.enabled();
        palette = resolve(enabled && limit.ordinal() >= StellarHudMotion.REDUCED.ordinal()
                && limit.ordinal() > requested.ordinal() ? limit : requested, animated && enabled);
        var quality = limit.ordinal() > palette.motion().ordinal() ? limit : palette.motion();
        bootEnabled = quality != StellarHudMotion.DISABLED;
        bootSpatial = quality.ordinal() < StellarHudMotion.REDUCED.ordinal();
        boolean full = quality.ordinal() < StellarHudMotion.PERFORMANCE.ordinal();
        brandMotion = StellarHudEffect.BRAND.enabled() && palette.spatial();
        iconsMotion = StellarHudEffect.ICONS.enabled();
        scanMotion = StellarHudEffect.SCAN.enabled() && palette.liveIcons();
        glowMotion = StellarHudEffect.GLOW.enabled() && palette.rich();
        digitMotion = StellarHudEffect.DIGITS.enabled() && palette.liveIcons();
        bootText = bootSpatial && StellarBootEffect.TEXT.enabled();
        bootBrand = full && brandMotion && StellarBootEffect.BRAND.enabled();
        bootDevice = full && iconsMotion && StellarBootEffect.DEVICE.enabled();
        bootScan = full && scanMotion && StellarBootEffect.SCAN.enabled();
        bootMorph = bootSpatial && StellarBootEffect.MORPH.enabled();
        bootMotto = bootBrand && quality.ordinal() <= StellarHudMotion.HIGH.ordinal() && StellarBootEffect.MOTTO.enabled();
        coldMs = ShanhaiUiClientConfig.stellarBootCold();
        fastMs = ShanhaiUiClientConfig.stellarBootFast();
        warmMs = ShanhaiUiClientConfig.stellarBootWarm();
        cacheMs = ShanhaiUiClientConfig.stellarBootCache();
        if (!bootEnabled) boot.reset();
        if (!sameLayout) bootReadout = null;
        if (bootText && bootReadout == null) bootReadout = new StellarBootReadout(font, width);
        if (!sameLayout) {
            header = null;
            previousHeader = null;
            previousTarget = null;
        }
        return width;
    }

    public int prepare(StarLifterHudCache.Target next, Component name) {
        now = ShBetterUiApi.motion().nowMs();
        if (header == null || !next.equals(target)) {
            boolean fresh = header == null || boot.expired(now, cacheMs);
            float mix = change.sample(now);
            if (!fresh && next.equals(previousTarget) && previousWeight == 1) {
                var outgoing = header;
                header = previousHeader;
                previousHeader = outgoing;
                previousTarget = target;
                change.snapTo(1 - mix);
            } else {
                if (fresh || mix >= .5f) {
                    previousHeader = fresh ? null : header;
                    previousTarget = fresh ? null : target;
                    previousWeight = fresh ? 0 : mix;
                } else previousWeight *= 1 - mix;
                header = StellarHudReadout.header(font, width, name, next.role(), jadeIcon);
                change.snapTo(previousHeader == null ? 1 : 0);
            }
            target = next;
            device = new StellarTerminalBoot.Device(next.pos().asLong(), next.block().getBlock(), next.entity());
            readout = null;
        }
        Snapshot current = StarLifterHudCache.snapshot(next, now);
        update(current);
        bootHeight = bootText ? Math.round(boot.space(now)) : 0;
        if (bootText && !boot.current(device)) {
            var nextPolicy = boot.policyFor(device, owner(current), current.incarnation(), now, cacheMs);
            if (nextPolicy == StellarTerminalBoot.Policy.COLD) bootHeight = coldRail();
            else if (nextPolicy == StellarTerminalBoot.Policy.FAST) bootHeight = Math.max(19, bootHeight);
        }
        int base = compact ? compactHeight() : contentHeight();
        bootHeight = compact ? 0 : Math.min(bootHeight, Math.max(0, bodyBudget - base));
        return base + bootHeight;
    }

    public void fields(List<StellarTelemetryField> next) {
        if (!fields.equals(next)) {
            fields = List.copyOf(next);
            readout = null;
        }
    }

    public int bootHeight() { return bootHeight; }
    public int detailRows(boolean diagnostics) { return diagnostics ? readout.diagnostics.length : readout.details.length; }

    public void drawEngineering(GuiGraphics gui, int x, int y, int first, int count, boolean diagnostics) {
        float alpha = visualAlpha * (bootSpatial ? .65f + .35f * boot.detail(now) : 1);
        var rows = diagnostics ? readout.diagnostics : readout.details;
        drawRows(gui, x, y, first, count, rows, alpha);
    }

    private void drawRows(GuiGraphics gui, int x, int y, int first, int count, StellarHudReadout.Row[] rows, float alpha) {
        for (int i = 0; i < count && first + i < rows.length; i++) {
            var row = rows[first + i];
            int line = y + i * 11;
            text(gui, row.label(), x + 6, line, palette.muted(), alpha);
            if (row.value() != null) text(gui, row.value(), x + width - row.value().width() - 6, line, DATA, alpha);
        }
    }

    public void drawSignature(GuiGraphics gui, int x, int y) {
        gui.fill(x + 6, y, x + width - 6, y + 1, color(palette.edge(), visualAlpha));
        text(gui, readout.signature, x + 6, y + 3, SIGNATURE, visualAlpha);
    }

    private int coldRail() { return bootBrand || bootDevice ? 39 : 16; }

    private static long owner(Snapshot value) { return value.controller() == null ? 0 : value.controller().asLong(); }

    public void visible(StarLifterHudCache.Target next, long time, float jadeAlpha) {
        now = time;
        sampleFrame(time);
        Snapshot current = StarLifterHudCache.observe(next, now);
        if (bootEnabled) {
            if (boot.policyFor(device, owner(current), current.incarnation(), now, cacheMs) == StellarTerminalBoot.Policy.COLD
                    && !boot.current(device)) visibility.snapTo(bootSpatial ? .76f : .58f);
            boot.observe(device, owner(current), current.incarnation(), now, cacheMs,
                    coldMs, fastMs, warmMs, bootText ? coldRail() : 0, bootText ? 19 : 0, !bootSpatial);
            boot.details(detailHeld, now);
        }
        boolean resuming = departing;
        departing = false;
        if (resuming && bootEnabled && visibility.target() != 1 && visibility.running()) visibility.animateTo(1, now);
        else to(visibility, 1, bootSpatial ? warmMs : StellarTerminalBoot.REDUCED_MS, bootEnabled);
        to(change, 1, StellarTerminalBoot.MODULE_MS, bootSpatial);
        update(current);
        animate(jadeAlpha);
    }

    private void sampleFrame(long time) {
        long elapsed = time - lastFrame;
        lastFrame = time;
        if (elapsed <= 0 || elapsed > 180) {
            slowFrames = fastFrames = 0;
            return;
        }
        if (!frameLimited) {
            slowFrames = elapsed > 25 ? slowFrames + 1 : Math.max(0, slowFrames - 2);
            if (slowFrames >= 35) {
                frameLimited = true;
                fastFrames = 0;
            }
        } else {
            fastFrames = elapsed < 17 ? fastFrames + 1 : Math.max(0, fastFrames - 2);
            if (fastFrames >= 120) {
                frameLimited = false;
                slowFrames = 0;
            }
        }
    }

    public void lost(long time, float jadeAlpha) {
        StarLifterHudCache.stopObserving();
        now = time;
        departing = true;
        boot.lose(now);
        to(visibility, 0, bootSpatial ? StellarTerminalBoot.EXIT_MS : StellarTerminalBoot.REDUCED_MS, bootEnabled);
        if (readout == null) return;
        animate(jadeAlpha);
    }

    public void handoff(long time, float jadeAlpha) {
        StarLifterHudCache.stopObserving();
        now = time;
        if (departing || readout == null) return;
        animate(jadeAlpha);
    }

    public void idle(long time) {
        if (target == null) return;
        lost(time, 1);
        if (!bootEnabled || boot.expired(time, cacheMs)) reset();
    }

    public void suspendForRecipe(long time) {
        if (!departing) lost(time, 1);
        boot.refreshSuspension(time);
    }

    private void animate(float jadeAlpha) {
        presence = Math.clamp(visibility.sample(now), 0, 1);
        visualAlpha = presence * (bootEnabled ? jadeAlpha : 1);
        contentMix = change.sample(now);
        colorMix = tone.sample(now);
        if (contentMix >= .999f) {
            previousHeader = null;
            previousTarget = null;
        }
        if (lastSample != 0 && presence > ALPHA_FLOOR && !departing && palette.liveIcons() && iconsMotion) {
            double speed = snapshot.running() ? 1.0 : snapshot.state() == State.FAULT ? 0 : .34;
            phase = (phase + Math.max(0, now - lastSample) * speed / 2600d) % 1;
        }
        lastSample = now;
    }

    private void update(Snapshot current) {
        boolean sameOwner = current.controller() != null && current.controller().equals(controller)
                && incarnation == current.incarnation();
        boolean valid = current.formed();
        if (current.controller() != null && !sameOwner || !valid && current.state() != State.WAITING_FOR_DATA) {
            historySize = historyIndex = 0;
        }
        float reserveFraction = current.evolution() == null ? fraction(current.reserve(), current.capacity())
                : current.reservePermille() / 1000f;
        if (valid && current != trended) {
            history[historyIndex] = reserveFraction;
            historyTime[historyIndex] = now;
            historyIndex = (historyIndex + 1) % HISTORY;
            historySize = Math.min(historySize + 1, HISTORY);
            trended = current;
        }
        if (readout == null || !current.equals(snapshot) || detailed != detailHeld) {
            boolean interpolate = valid && sameOwner && palette.spatial() && current.state() != State.FAULT;
            if (current.controller() != null) {
                controller = current.controller();
                incarnation = current.incarnation();
            }
            to(reserve, reserveFraction, VALUE, interpolate);
            to(progress, fraction(current.progress(), current.duration()), VALUE, interpolate && current.running()
                    && current.duration() > 0 && snapshot != null && Objects.equals(current.recipe(), snapshot.recipe())
                    && current.progress() >= snapshot.progress());
            if (snapshot != null && current.state() != snapshot.state()) {
                previousTone = mixedTone();
                tone.snapTo(interpolate ? 0 : 1);
                to(tone, 1, VALUE, interpolate);
            }
            var replacement = new StellarHudReadout(font, width, header, current, locale, showBrand, detailKey, fields);
            reserveDigits.set(replacement.reserveValue, now, interpolate && digitMotion);
            progressDigits.set(replacement.progressValue, now, interpolate && digitMotion);
            if (current.formed() && !current.equals(snapshot)) syncedAt = now;
            readout = replacement;
            snapshot = current;
            detailed = detailHeld;
            narration = readout.narration(detailed, meters, nativeCoreCoordinates);
        }
    }

    public String narration() { return narration; }

    public boolean hasTarget(StarLifterHudCache.Target value) { return value.equals(target); }

    public boolean tracking() { return target != null; }

    public boolean closing() { return bootEnabled && visualAlpha > ALPHA_FLOOR; }
    public boolean departing() { return departing; }
    public boolean spatialMotion() { return palette != null && palette.spatial(); }

    public void background(GuiGraphics gui, int w, int h, float opacity) {
        if (visualAlpha <= ALPHA_FLOOR) return;
        art.bind(gui);
        float p = boot.progress(now);
        float layout = boot.layout(now);
        boolean acquisition = bootSpatial && boot.policy() == StellarTerminalBoot.Policy.COLD;
        float open = bootSpatial ? .35f + .65f * window(layout, 0, .27f) : 1;
        float close = departing && bootSpatial ? .9f + .1f * presence : 1;
        float left = w * (1 - open * close) / 2;
        float right = w - left;
        float bottom = Math.max(3, h - (departing && bootSpatial ? (1 - presence) * 4 : 0));
        float fillAlpha = visualAlpha * opacity;
        int border = color(palette.edge(), visualAlpha);
        art.rect(0, 0, w, bottom, color(BACKGROUND, fillAlpha));
        art.rect(1, 1, w - 1, Math.min(39, bottom), color(SURFACE, fillAlpha * .68f));
        art.rect(left, 0, right, 1, border);
        art.rect(left, bottom - 1, right, bottom, border);
        art.rect(left, 1, left + 1, bottom - 1, color(palette.edge(), visualAlpha * open));
        art.rect(right - 1, 1, right, bottom - 1, color(palette.edge(), visualAlpha * open));
        boolean lock = bootSpatial && p < .29f && (acquisition || boot.policy() == StellarTerminalBoot.Policy.FAST);
        float inset = lock && !departing ? 11 * (1 - window(p, 0, .20f)) : 0;
        float locatorAlpha = lock ? .45f + .55f * window(p, 0, .13f) - .16f * window(p, .16f, .29f) : .84f;
        int locator = color(palette.accent(), visualAlpha * locatorAlpha);
        corner(inset, 0, 1, 1, locator);
        corner(w - inset, 0, -1, 1, locator);
        corner(inset, bottom, 1, -1, locator);
        corner(w - inset, bottom, -1, -1, locator);
        if (bootBrand && acquisition && !departing && p >= .15f && p < .42f) {
            float sweep = left + (right - left) * window(p, .15f, .42f);
            art.rect(sweep, 1, Math.min(right, sweep + 3), Math.min(39, bottom), color(palette.accent(), visualAlpha * .12f));
        }
        gui.flush();
    }

    public void draw(GuiGraphics gui, float rawX, float rawY, int height, int reservedRail) {
        if (readout == null || visualAlpha <= ALPHA_FLOOR && (departing || !bootSpatial)) return;
        int x = Math.round(rawX), y = Math.round(rawY);
        if (compact) {
            drawCompact(gui, x, y);
            return;
        }
        int animatedRail = Math.min(reservedRail, Math.round(boot.space(now)));
        int footer = y + height;
        float p = boot.progress(now);
        float layout = boot.layout(now);
        boolean cold = boot.policy() == StellarTerminalBoot.Policy.COLD;
        var stage = boot.stage(now, snapshot.formed());
        boolean usingBrand = bootBrand && (cold || layout > .09f) && layout < 1 && header.icon();
        float morph = bootMorph ? window(layout, .68f, 1) : window(layout, .65f, .79f);
        float info = departing || !bootSpatial ? visualAlpha : Math.max(.90f, visualAlpha);
        float dataAlpha = visualAlpha * (departing ? presence : 1);
        int signal = !snapshot.formed() || snapshot.state() == State.FAULT || snapshot.state() == State.OFFLINE
                ? stateColor(snapshot.state()) : mixedTone();
        int alert = readout.alert != null && footer - y >= contentHeight() ? ALERT_HEIGHT : 0;
        int meterTop = METER_TOP + alert;
        int primaryY = meters ? meterTop + 2 * METER_HEIGHT + 4 : 62 + alert;
        int bodyHeight = primaryY + readout.primary.length * 11;
        int railY = y + bodyHeight;
        int rail = Math.max(0, Math.min(animatedRail, footer - railY));
        art.bind(gui);
        geometry(x, y, footer, p, layout, cold, usingBrand, morph, signal);
        if (meters) {
            float open = !bootSpatial || departing || !snapshot.formed() ? 1 : .84f + .16f * window(p, .63f, .97f);
            meter(x, y + meterTop, reserve.sample(now), palette.accent(), snapshot.formed(), dataAlpha * open);
            meter(x, y + meterTop + METER_HEIGHT, progress.sample(now), signal, snapshot.duration() > 0, dataAlpha * open);
        }
        bootLines(x, railY, rail, p, stage);
        gui.flush();
        drawHeader(gui, header, x, y, info);
        float brand = usingBrand ? .42f + .58f * window(morph, .45f, 1) : 1;
        text(gui, readout.brand, x + width - 20 - readout.brand.width(), y + 2, palette.accent(), visualAlpha * brand);
        text(gui, readout.state, x + 16, y + 47, signal, info);
        waitingSignal(gui, x + width - 18, y + 55, info);
        if (alert != 0) text(gui, readout.alert, x + 6, y + 58, signal, info);
        if (meters) {
            drawMeter(gui, x, y + meterTop, readout.reserve, reserveDigits, dataAlpha);
            drawMeter(gui, x, y + meterTop + METER_HEIGHT, readout.progress, progressDigits, dataAlpha);
        }
        drawBootText(gui, x, railY, rail, p, stage);
        drawRows(gui, x, y + primaryY, 0, readout.primary.length, readout.primary, dataAlpha);
        gui.flush();
    }

    private int compactHeight() {
        return compactBase() + compactPrimary() * 11;
    }

    private int compactBase() { return 35 + (readout.alert == null ? 0 : 10) + (meters ? 15 : 0); }
    private int compactPrimary() { return Math.clamp((bodyBudget - compactBase()) / 11, 0, readout.primary.length); }

    private void drawCompact(GuiGraphics gui, int x, int y) {
        int signal = stateColor(displayState());
        float alpha = departing ? visualAlpha : Math.max(.90f, visualAlpha);
        int titleX = x + StellarHudReadout.headerTextInset(header.icon());
        art.bind(gui);
        drawIcon(header, x + 19, y + COMPACT_HEADER_RULE / 2, 1, alpha);
        art.rect(x + 6, y + COMPACT_HEADER_RULE, x + width - 6, y + COMPACT_HEADER_RULE + 1,
                color(palette.edge(), alpha));
        int bar = y + compactBase() - 4;
        int half = width / 2;
        if (meters) {
            art.rect(x + 6, bar, x + half - 3, bar + 2, color(palette.edge(), alpha));
            art.rect(x + half + 3, bar, x + width - 6, bar + 2, color(palette.edge(), alpha));
            art.rect(x + 6, bar, x + 6 + (half - 9) * reserve.sample(now), bar + 2, color(palette.accent(), alpha));
            art.rect(x + half + 3, bar, x + half + 3 + (width - half - 9) * progress.sample(now), bar + 2,
                    color(signal, alpha));
        }
        text(gui, header.section(), titleX, y + 2, palette.accent(), alpha);
        text(gui, header.name(), titleX, y + 13, DATA, alpha);
        text(gui, readout.state, x + 6, y + 26, signal, alpha);
        waitingSignal(gui, x + width - 18, y + 32, alpha);
        if (readout.alert != null) text(gui, readout.alert, x + 6, y + 36, signal, alpha);
        if (meters) {
            text(gui, readout.compactReserve, x + 6, bar - 10, palette.muted(), alpha);
            text(gui, readout.compactProgress, x + half + 3, bar - 10, palette.muted(), alpha);
            reserveDigits.draw(gui, x + half - 4, bar - 10, alpha);
            progressDigits.draw(gui, x + width - 6, bar - 10, alpha);
        }
        drawRows(gui, x, y + compactBase(), 0, compactPrimary(), readout.primary, alpha);
        gui.flush();
    }

    private void waitingSignal(GuiGraphics gui, int x, int y, float alpha) {
        if (!departing && snapshot.state() == State.WAITING_FOR_DATA) {
            BrandLoading.draw(gui, BrandLoading.Style.TERMINAL_LINK, BrandLoading.Theme.ENGINEERING,
                    x, y, 12, 2, BrandLoading.UNKNOWN, alpha, !bootSpatial, now);
        }
    }

    private void geometry(int x, int y, int footer, float p, float layout, boolean cold, boolean usingBrand, float morph, int signal) {
        float right = x + width - 6;
        float center = x + width / 2f;
        float rule = bootMorph ? .42f + .58f * window(layout, .15f, 1) : 1;
        int ruleColor = color(palette.edge(), visualAlpha);
        art.rect(center - (center - x - 6) * rule, y + HEADER_RULE, center + (right - center) * rule, y + HEADER_RULE + 1, ruleColor);
        art.rect(x + 6, footer, right, footer + 1, color(palette.edge(), visualAlpha * .62f));
        if (glowMotion && bootEnabled && !departing && p >= 1) {
            art.emblem(x + width - 31, y + 30, 1.35f, 1, color(palette.accent(), visualAlpha * .13f));
        }
        float dock = usingBrand ? morph : 1;
        art.emblem(x + width - 10, y + 6, .53f + (1 - dock) * .11f, 1,
                color(palette.accent(), visualAlpha * (.6f + dock * .3f)));
        drawIcon(previousHeader, x + 17, y + 24, 1, previousWeight * (1 - contentMix) * visualAlpha);
        float unlock = bootDevice && (cold || boot.policy() == StellarTerminalBoot.Policy.FAST)
                ? .24f + .76f * window(p, cold ? .53f : .10f, cold ? .81f : .68f) : 1;
        if (usingBrand) {
            int brand = color(palette.accent(), visualAlpha * window(layout, .04f, .17f));
            if (morph <= 0) art.emblem(x + 19, y + 23, 1, window(layout, .09f, .30f), brand);
            else if (bootMorph) art.morph(header.role().icon, x + 19 - 2 * morph, y + 23 + morph, morph,
                    palette.orbitSegments(), color(palette.accent(), visualAlpha * (1 - window(morph, .53f, 1))));
            unlock *= morph;
        }
        float iconAlpha = visualAlpha * (.56f + .44f * contentMix);
        drawIcon(header, x + 17, y + 24, unlock, usingBrand ? iconAlpha * window(morph, .35f, 1) : iconAlpha);
        float scanIn = cold ? .59f : .26f;
        float scanOut = cold ? .82f : .67f;
        if (bootScan && header.icon() && !departing && p > scanIn && p < scanOut
                && (cold || boot.policy() == StellarTerminalBoot.Policy.FAST)) {
            float scan = window(p, scanIn, scanOut);
            art.scan(x + 17, y + 24, scan, snapshot.formed(),
                    color(palette.accent(), visualAlpha * Math.min(1, Math.min(scan * 5, (1 - scan) * 5))));
        }

        var state = displayState();
        float pulse = glowMotion && !departing && (snapshot.running() || state == State.FAULT)
                ? .25f + .15f * (float) Math.sin(now / (state == State.FAULT ? 235d : 340d)) : 0;
        art.diamond(x + 9, y + 51, 4.8f, color(signal, visualAlpha * pulse));
        int marker = color(signal, visualAlpha);
        switch (state) {
            case FAULT -> {
                art.line(x + 6, y + 48, x + 12, y + 54, marker);
                art.line(x + 12, y + 48, x + 6, y + 54, marker);
            }
            case UNFORMED, DISCONNECTED -> {
                art.rect(x + 6, y + 48, x + 8, y + 54, marker);
                art.rect(x + 10, y + 48, x + 12, y + 54, marker);
            }
            case OFFLINE, STANDBY -> art.rect(x + 6, y + 50, x + 12, y + 52, marker);
            default -> art.diamond(x + 9, y + 51, 3, marker);
        }
        if (palette.rich() && !departing && now - syncedAt < VALUE && snapshot.formed()) {
            art.rect(right - 9, y + 50, right, y + 51, color(palette.accent(), visualAlpha * (1 - (now - syncedAt) / (float) VALUE)));
        }
    }

    private void drawIcon(StellarHudReadout.Header selected, int centerX, int centerY, float reveal, float alpha) {
        if (selected == null || !selected.icon() || alpha < ALPHA_FLOOR) return;
        double iconPhase = iconsMotion && palette.liveIcons() ? phase : 0;
        float strength = glowMotion && snapshot.running() ? .48f + .36f * (float) Math.sin(now / 420d) : 0;
        art.icon(selected.role().icon, centerX, centerY, reveal, iconPhase, strength,
                color(palette.accent(), alpha), palette.orbitSegments());
    }

    private void drawHeader(GuiGraphics gui, StellarHudReadout.Header value, int x, int y, float alpha) {
        int title = x + StellarHudReadout.headerTextInset(value.icon());
        text(gui, value.section(), x + 6, y + 2, palette.accent(), alpha);
        text(gui, value.name(), title, y + 15, TEXT, alpha);
        text(gui, value.purpose(), title, y + 28, palette.muted(), alpha);
    }

    private void bootLines(int x, int y, int height, float p, StellarTerminalBoot.Stage stage) {
        if (height < 3 || !bootText || stage == StellarTerminalBoot.Stage.ONLINE) return;
        float alpha = bootAlpha(p);
        if (alpha < ALPHA_FLOOR) return;
        float right = x + width - 6;
        float line = y + height - 2;
        art.rect(x + 6, line, right, line + 1, color(palette.edge(), alpha * .8f));
        float extent = (width - 12) * p;
        if (stage == StellarTerminalBoot.Stage.BRAND_REVEAL) {
            art.rect(x + width / 2f - extent, line, x + width / 2f + extent, line + 1,
                    color(palette.accent(), alpha));
        } else {
            art.rect(x + 6, line, x + 6 + extent, line + 1, color(palette.accent(), alpha));
        }
        if (!departing && stage == StellarTerminalBoot.Stage.TELEMETRY_SYNC && snapshot.formed()) {
            float sweep = x + 6 + (width - 17) * window(p, .58f, .81f);
            art.rect(sweep, line - 1, sweep + 5, line + 2, color(DATA, alpha * .72f));
        }
    }

    private float bootAlpha(float p) {
        return visualAlpha * (1 - window(p, bootMorph ? .78f : .91f, 1)) * (departing ? presence : 1);
    }

    private void drawBootText(GuiGraphics gui, int x, int y, int height, float p, StellarTerminalBoot.Stage stage) {
        if (height < 13 || !bootText) return;
        float alpha = bootAlpha(p);
        if (alpha < ALPHA_FLOOR) return;
        int left = x + 6;
        var labels = bootReadout;
        switch (stage) {
            case TARGET_ACQUISITION -> text(gui, labels.target, left, y, palette.accent(), alpha);
            case BRAND_REVEAL -> {
                if (!bootBrand) {
                    text(gui, labels.target, left, y, palette.accent(), alpha);
                    break;
                }
                boolean bilingual = !labels.english.plain().equals(labels.brand.plain());
                if (bilingual) {
                    text(gui, labels.brand, left, y, TEXT, alpha * window(p, .10f, .19f));
                    if (height >= 24) drawWordmark(gui, left, y + 11, p, alpha);
                } else drawWordmark(gui, left, y, p, alpha);
                int line = bilingual ? 22 : 11;
                if (height >= line + 13) text(gui, bootMotto && p >= .27f ? labels.motto : labels.division,
                        left, y + line, palette.muted(), alpha * window(p, .15f, .23f));
            }
            case TERMINAL_INIT -> {
                text(gui, labels.terminal, left, y, TEXT, alpha);
                if (height >= 24) text(gui, p < .48f ? labels.display : labels.profile,
                        left, y + 11, palette.accent(), alpha * window(p, .35f, .40f));
                if (height >= 35) {
                    var channel = p < .52f ? labels.telemetry : snapshot.state() == State.WAITING_FOR_DATA ? labels.channel
                            : snapshot.formed() ? labels.synchronizedData : readout.state;
                    text(gui, channel, left, y + 22, palette.muted(), alpha * window(p, .42f, .49f));
                }
            }
            case DEVICE_IDENTIFICATION -> text(gui, target.role() == StarLifterHudTarget.CORE ? labels.device : labels.module,
                    left, y, palette.accent(), alpha);
            case STRUCTURE_SCAN -> text(gui, snapshot.formed() ? labels.structure : labels.scan, left, y, palette.accent(), alpha);
            case TELEMETRY_CONNECT, TELEMETRY_SYNC, INTERFACE_MORPH -> {
                var status = snapshot.formed() ? target.role() == StarLifterHudTarget.CORE ? labels.synchronizedData : labels.linked
                        : snapshot.state() == State.WAITING_FOR_DATA ? labels.waiting : readout.state;
                text(gui, status, left, y, snapshot.formed() ? palette.accent() : stateColor(snapshot.state()), alpha);
            }
            default -> { }
        }
    }

    private void drawWordmark(GuiGraphics gui, int x, int y, float p, float alpha) {
        var label = bootReadout.english;
        var letters = bootReadout.trackedWordmark;
        float opacity = alpha * window(p, .15f, .23f);
        if (letters.length == 0 || p >= .29f) {
            text(gui, label, x, y, palette.accent(), opacity);
            return;
        }
        float gap = Math.min(1.4f, (width - 12 - label.width()) / (float) Math.max(1, letters.length - 1))
                * (1 - window(p, .15f, .29f));
        float cursor = x;
        for (var letter : letters) {
            text(gui, letter, Math.round(cursor), y, palette.accent(), opacity);
            cursor += letter.width() + gap;
        }
    }

    public boolean hasTrend() { return meters && historySize > 1 && snapshot.formed(); }

    public void drawTrend(GuiGraphics gui, int x, int first) {
        if (!hasTrend()) return;
        art.bind(gui);
        float left = x + 6, top = first, right = x + width - 6;
        int index = (historyIndex + HISTORY - historySize) % HISTORY;
        long end = historyTime[(historyIndex + HISTORY - 1) % HISTORY];
        float span = Math.max(1, end - historyTime[index]);
        art.rect(left, top, right, top + 13, color(SURFACE, visualAlpha * .5f));
        for (int i = 1; i < historySize; i++) {
            int a = (index + i - 1) % HISTORY, b = (index + i) % HISTORY;
            art.line(right - (end - historyTime[a]) / span * (right - left), top + 12 - history[a] * 11,
                    right - (end - historyTime[b]) / span * (right - left), top + 12 - history[b] * 11,
                    color(palette.accent(), visualAlpha * .72f));
        }
    }

    private void meter(int x, int y, float value, int accent, boolean valid, float alpha) {
        int left = x + 6, right = x + width - 6;
        art.rect(left, y + 10, right, y + 12, color(EDGE, alpha * .73f));
        if (valid) art.rect(left, y + 10, left + (right - left) * value, y + 12, color(accent, alpha * .93f));
    }

    private void drawMeter(GuiGraphics gui, int x, int y, StellarHudReadout.Label label, Digits digits, float alpha) {
        text(gui, label, x + 6, y, palette.muted(), alpha);
        digits.draw(gui, x + width - 6, y, alpha);
    }

    private void corner(float x, float y, int dx, int dy, int argb) {
        art.rect(Math.min(x, x + 8 * dx), y - (dy < 0 ? 1 : 0),
                Math.max(x, x + 8 * dx), y + (dy > 0 ? 1 : 0), argb);
        art.rect(x - (dx < 0 ? 1 : 0), Math.min(y, y + 5 * dy),
                x + (dx > 0 ? 1 : 0), Math.max(y, y + 5 * dy), argb);
    }

    private void text(GuiGraphics gui, StellarHudReadout.Label label, int x, int y, int ink, float alpha) {
        if (alpha >= ALPHA_FLOOR) {
            font.drawInBatch(label.glyphs(), x, y, color(ink, alpha), false, gui.pose().last().pose(),
                    gui.bufferSource(), Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        }
    }

    private int contentHeight() {
        return (meters ? METER_TOP + 2 * METER_HEIGHT + 4 : 62) + (readout.alert == null ? 0 : ALERT_HEIGHT)
                + readout.primary.length * 11;
    }
    private int mixedTone() {
        int selected = stateColor(displayState());
        return colorMix >= .999f ? selected : ShBetterUiApi.motion().lerpColor(previousTone, selected, colorMix);
    }

    private State displayState() {
        var state = snapshot.state();
        return target.role() != StarLifterHudTarget.CORE && snapshot.formed() && state != State.FAULT
                ? State.PROCESSING : state;
    }

    private static float fraction(long current, long total) {
        return total > 0 ? Mth.clamp((float) ((double) current / total), 0, 1) : 0;
    }

    private static InterruptibleAnimation track(float start) {
        return ShBetterUiApi.motion().animation(Spring.PANEL, start);
    }

    private void to(InterruptibleAnimation track, float value, long duration, boolean animated) {
        if (!animated) track.snapTo(value);
        else if (value != track.target()) {
            track.blendTo(value, now, 0, duration, InterruptibleAnimation.BlendCurve.SMOOTHSTEP);
        }
    }

    public void reset() {
        target = null;
        previousTarget = null;
        device = null;
        world = null;
        header = previousHeader = null;
        readout = null;
        fields = List.of();
        bootReadout = null;
        boot.reset();
        snapshot = trended = null;
        controller = null;
        historySize = historyIndex = 0;
        lastSample = 0;
        lastFrame = 0;
        slowFrames = fastFrames = 0;
        frameLimited = false;
        departing = false;
        phase = 0;
        visibility.snapTo(0);
        change.snapTo(1);
        tone.snapTo(1);
        colorMix = 1;
        previousWeight = 1;
        narration = "";
        reserveDigits.clear();
        progressDigits.clear();
        StarLifterHudCache.clear();
    }

    private final class Digits {
        private String value;
        private int valueWidth;
        private long start = -VALUE;

        void set(String next, long time, boolean animate) {
            if (next.equals(value)) {
                if (!animate) start = time - VALUE;
                return;
            }
            value = next;
            valueWidth = font.width(next);
            start = animate ? time : time - VALUE;
        }

        void draw(GuiGraphics gui, int right, int y, float alpha) {
            if (alpha < ALPHA_FLOOR) return;
            float pulse = digitMotion ? 1 - ease(now - start, 0, VALUE) : 0;
            int ink = pulse <= 0 ? DATA : ShBetterUiApi.motion().lerpColor(0xff000000 | DATA, 0xffffffff, pulse);
            font.drawInBatch(value, right - valueWidth, y, color(ink, alpha), false, gui.pose().last().pose(),
                    gui.bufferSource(), Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        }

        void clear() {
            value = null;
            valueWidth = 0;
            start = -VALUE;
        }

    }
}
