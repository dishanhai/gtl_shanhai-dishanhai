package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;

/** Client-only controls for the production material, shared with the offscreen acceptance probe. */
final class CoronaInspector {
    enum Field { RADIANCE, TOPOLOGY, DENSITY, VELOCITY, TEMPERATURE, HOLES, SHOCK, COUPLING }

    static Field field = Field.RADIANCE;
    static float innerOffset;
    static float thickness = 1;
    static float[] spectrum;
    static float exposure;
    static boolean visible = true, bloom = true, lockCamera, captureQuality;
    static CoronaEvents.Kind event;
    static double eventTick;
    private static final float[] WEIGHTS = new float[CoronaProfile.Morphology.values().length];
    private static boolean overrideWeights;
    static boolean solo;
    private static double heldTick = Double.NaN, lastTick;
    private static int steps;
    private static long revision;
    private static StarLifterTerminalPreview.View pausedPreview;
    private static Matrix4f lockedView, lockedProjection;

    private CoronaInspector() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var root = Commands.literal("corona").executes(ctx -> report(ctx.getSource()));
        var soloCommand = Commands.literal("solo");
        var weight = Commands.literal("weight");
        for (var morphology : CoronaProfile.Morphology.values()) {
            var name = morphology.name().toLowerCase(Locale.ROOT);
            soloCommand.then(Commands.literal(name).executes(ctx -> { solo(morphology); return report(ctx.getSource()); }));
            weight.then(Commands.literal(name).then(Commands.argument("value", FloatArgumentType.floatArg(0, 10))
                    .executes(ctx -> {
                        weight(morphology, FloatArgumentType.getFloat(ctx, "value"));
                        return report(ctx.getSource());
                    })));
        }
        var fields = Commands.literal("field");
        for (var mode : Field.values()) {
            fields.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                field = mode;
                return report(ctx.getSource());
            }));
        }
        var events = Commands.literal("event");
        for (var kind : CoronaEvents.Kind.values()) {
            events.then(Commands.literal(kind.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                trigger(kind, Double.NaN);
                return report(ctx.getSource());
            }));
        }
        return root.then(soloCommand).then(weight).then(fields).then(events)
                .then(Commands.literal("preset").executes(ctx -> { solo = overrideWeights = false; return report(ctx.getSource()); }))
                .then(Commands.literal("reset").executes(ctx -> { reset(); return report(ctx.getSource()); }))
                .then(Commands.literal("visible").then(Commands.argument("value", BoolArgumentType.bool())
                        .executes(ctx -> { visible = BoolArgumentType.getBool(ctx, "value"); return report(ctx.getSource()); })))
                .then(Commands.literal("bloom").then(Commands.argument("value", BoolArgumentType.bool())
                        .executes(ctx -> { bloom = BoolArgumentType.getBool(ctx, "value"); return report(ctx.getSource()); })))
                .then(Commands.literal("camera").then(Commands.argument("locked", BoolArgumentType.bool())
                        .executes(ctx -> {
                            lockCamera = BoolArgumentType.getBool(ctx, "locked");
                            lockedView = lockedProjection = null;
                            return report(ctx.getSource());
                        })))
                .then(Commands.literal("exposure").then(Commands.argument("value", FloatArgumentType.floatArg(0, 4))
                        .executes(ctx -> { exposure = FloatArgumentType.getFloat(ctx, "value"); return report(ctx.getSource()); })))
                .then(Commands.literal("radius").then(Commands.argument("innerOffset", FloatArgumentType.floatArg(0, .15f))
                        .then(Commands.argument("thickness", FloatArgumentType.floatArg(.25f, 2.6f))
                                .executes(ctx -> {
                                    innerOffset = FloatArgumentType.getFloat(ctx, "innerOffset");
                                    thickness = FloatArgumentType.getFloat(ctx, "thickness");
                                    return report(ctx.getSource());
                                }))))
                .then(Commands.literal("spectrum").then(Commands.argument("red", FloatArgumentType.floatArg(0, 2))
                        .then(Commands.argument("green", FloatArgumentType.floatArg(0, 2))
                                .then(Commands.argument("blue", FloatArgumentType.floatArg(0, 2))
                                        .executes(ctx -> {
                                            spectrum = new float[]{FloatArgumentType.getFloat(ctx, "red"),
                                                    FloatArgumentType.getFloat(ctx, "green"), FloatArgumentType.getFloat(ctx, "blue")};
                                            return report(ctx.getSource());
                                        })))))
                .then(Commands.literal("pause").executes(ctx -> {
                    if (!paused()) { heldTick = lastTick; steps = 0; }
                    return report(ctx.getSource());
                }))
                .then(Commands.literal("step").executes(ctx -> {
                    if (!paused()) { heldTick = lastTick; steps = 0; }
                    steps++;
                    return report(ctx.getSource());
                }))
                .then(Commands.literal("resume").executes(ctx -> {
                    heldTick = Double.NaN;
                    pausedPreview = null;
                    return report(ctx.getSource());
                }));
    }

    private static int report(CommandSourceStack source) {
        revision++;
        String weights = "profile";
        if (overrideWeights) {
            var output = new StringBuilder();
            for (var morphology : CoronaProfile.Morphology.values()) {
                if (WEIGHTS[morphology.ordinal()] <= 0) continue;
                if (!output.isEmpty()) output.append(", ");
                output.append(morphology.name()).append('=').append(WEIGHTS[morphology.ordinal()]);
            }
            if (!output.isEmpty()) weights = output.toString();
        }
        String selected = weights;
        source.sendSuccess(() -> Component.translatable("gt_shanhai.star_lifter.corona.inspector", field.name(), selected), false);
        return 1;
    }

    static void solo(CoronaProfile.Morphology morphology) {
        Arrays.fill(WEIGHTS, 0);
        weight(morphology, 1);
        solo = true;
    }

    private static void weight(CoronaProfile.Morphology morphology, float value) {
        if (!overrideWeights) Arrays.fill(WEIGHTS, 0);
        WEIGHTS[morphology.ordinal()] = value;
        overrideWeights = true;
        solo = false;
    }

    static float[] weights(CoronaProfile profile) {
        if (!overrideWeights) return profile.morphologyWeights();
        float total = 0;
        for (float weight : WEIGHTS) total += weight;
        if (total == 0) return profile.morphologyWeights();
        var normalized = WEIGHTS.clone();
        for (int i = 0; i < normalized.length; i++) normalized[i] /= total;
        return normalized;
    }

    static long revision() { return revision; }

    static double worldTick(double running) {
        lastTick = running;
        return currentTick(running);
    }

    private static double currentTick(double running) {
        return paused() ? heldTick + steps : running;
    }

    private static boolean paused() { return !Double.isNaN(heldTick); }

    static StarLifterTerminalPreview.View previewTime(StarLifterTerminalPreview.View view) {
        if (!paused()) {
            lastTick = view.ticks();
            return view;
        }
        if (pausedPreview == null || !Objects.equals(previewCenter(pausedPreview), previewCenter(view))) pausedPreview = view;
        return view.inspectTime(pausedPreview, steps);
    }

    private static Object previewCenter(StarLifterTerminalPreview.View view) {
        return view.installation() == null ? null : view.installation().center();
    }

    static void trigger(CoronaEvents.Kind kind, double tick) {
        event = kind;
        eventTick = tick;
    }

    static double eventStart(double tick) {
        if (event != null && Double.isNaN(eventTick)) eventTick = tick - 1;
        return eventTick;
    }

    static void camera(Matrix4f view, Matrix4f projection) {
        if (!lockCamera) return;
        if (lockedView == null) {
            lockedView = new Matrix4f(view);
            lockedProjection = new Matrix4f(projection);
        }
        view.set(lockedView);
        projection.set(lockedProjection);
    }

    static void reset() {
        field = Field.RADIANCE;
        innerOffset = exposure = 0;
        thickness = 1;
        visible = bloom = true;
        lockCamera = captureQuality = overrideWeights = solo = false;
        spectrum = null;
        event = null;
        eventTick = 0;
        heldTick = Double.NaN;
        steps = 0;
        revision++;
        pausedPreview = null;
        lockedView = lockedProjection = null;
    }
}
