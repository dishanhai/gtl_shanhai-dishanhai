package com.dishanhai.gt_shanhai.client.holo;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/** 只注册客户端的 menu 子树；相同根下的服务器命令与两个 C2S 入口独立。 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShanhaiHoloMenuClient {
    public static final String COMMAND_ROOT = "shanhai";
    public static final String COMMAND_ARG = "menu";
    public static final String LOG_PREFIX = ShanhaiHoloMenuInput.PREFIX;

    private ShanhaiHoloMenuClient() {}

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        ShanhaiHoloMenuRenderer.onRenderLevelStage(event);
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        var root = event.getDispatcher().register(Commands.literal(COMMAND_ROOT).then(menuBranch()));
        GTDishanhaiMod.LOGGER.info("{} command_registered /{} {} present={} (client-side)",
                LOG_PREFIX, COMMAND_ROOT, COMMAND_ARG, root.getChild(COMMAND_ARG) != null);
        ShanhaiHoloMenuState.logSelfTest();
    }

    static LiteralArgumentBuilder<CommandSourceStack> menuBranch() {
        var facing = Commands.literal("facing");
        for (var value : ShanhaiHoloMenuState.Facing.values()) {
            String name = value.name().toLowerCase(Locale.ROOT);
            facing.then(Commands.literal(name).executes(ctx -> {
                ShanhaiHoloMenuState.setFacing(value);
                return reply(ctx.getSource(), "facing." + name);
            }));
        }
        var layout = Commands.literal("layout");
        for (var value : ShanhaiHoloMenuState.Layout.values()) {
            String name = value.name().toLowerCase(Locale.ROOT);
            layout.then(Commands.literal(name).executes(ctx -> {
                ShanhaiHoloMenuState.setLayout(value);
                return reply(ctx.getSource(), "layout." + name);
            }));
        }
        return Commands.literal(COMMAND_ARG)
                .executes(ctx -> toggle(ctx.getSource(), !ShanhaiHoloMenuState.enabled()))
                .then(Commands.literal("on").executes(ctx -> toggle(ctx.getSource(), true)))
                .then(Commands.literal("off").executes(ctx -> toggle(ctx.getSource(), false)))
                .then(facing).then(layout)
                .then(Commands.literal("distance")
                        .then(Commands.argument("blocks", DoubleArgumentType.doubleArg(.8D, 8D)).executes(ctx -> {
                            float d = ShanhaiHoloMenuState.setDistance((float) DoubleArgumentType.getDouble(ctx, "blocks"));
                            return reply(ctx.getSource(), "distance", Float.toString(d));
                        })))
                .then(Commands.literal("panel")
                        .then(Commands.literal("settings").executes(ctx ->
                                panel(ctx.getSource(), ShanhaiHoloMenuPanel.MODE_SETTINGS)))
                        .then(Commands.literal("command").executes(ctx ->
                                panel(ctx.getSource(), ShanhaiHoloMenuPanel.MODE_COMMAND)))
                        .then(Commands.literal("close").executes(ctx -> {
                            ShanhaiHoloMenuInput.navigate(ShanhaiHoloMenuPanel.MODE_NONE, -1);
                            return reply(ctx.getSource(), ShanhaiHoloMenuState.enabled() ? "main" : "closed");
                        }))
                        .then(Commands.literal("dump").executes(ctx -> panelDump(ctx.getSource()))))
                .then(Commands.literal("dump").executes(ctx -> dump(ctx.getSource())))
                .then(Commands.literal("selftest").executes(ctx -> {
                    String detail = ShanhaiHoloMenuState.selfTest();
                    if (detail == null) return reply(ctx.getSource(), "pass");
                    GTDishanhaiMod.LOGGER.warn("{} state_selftest FAILED:{}", LOG_PREFIX, detail);
                    return fail(ctx.getSource(), "failed");
                }));
    }

    private static int toggle(CommandSourceStack source, boolean enable) {
        if (enable && !canProject()) return fail(source, "need_module");
        ShanhaiHoloMenuInput.setEnabled(enable);
        return reply(source, enable ? "opened" : "closed");
    }

    private static boolean canProject() {
        var player = Minecraft.getInstance().player;
        return player != null && player.isAlive() && ShanhaiHoloMenuInput.moduleAnywhere(player);
    }

    private static int panel(CommandSourceStack source, int mode) {
        if (!canProject()) return fail(source, "need_module");
        ShanhaiHoloMenuInput.setEnabled(true);
        ShanhaiHoloMenuInput.navigate(mode, -1);
        return reply(source, mode == ShanhaiHoloMenuPanel.MODE_COMMAND ? "command" : "settings");
    }

    /** 保留逐格和热区诊断，不记录玩家尚未确认的命令文本。 */
    private static int panelDump(CommandSourceStack source) {
        int mode = ShanhaiHoloMenuState.panelMode();
        JsonObject json = new JsonObject();
        json.addProperty("panel", ShanhaiHoloMenuPanel.modeName(mode));
        JsonArray rows = new JsonArray();
        if (mode != ShanhaiHoloMenuPanel.MODE_NONE) {
            for (int row = 0; row < ShanhaiHoloMenuPanel.ROWS; row++) {
                JsonArray cells = new JsonArray();
                if (ShanhaiHoloMenuPanel.rowVisible(mode, row)) {
                    for (int cell = 0; cell < ShanhaiHoloMenuPanel.CELLS; cell++) {
                        boolean input = mode == ShanhaiHoloMenuPanel.MODE_COMMAND
                                && row == ShanhaiHoloMenuPanel.COMMAND_INPUT_ROW;
                        cells.add(input ? "" : ShanhaiHoloMenuPanel.cellText(mode, row, cell));
                    }
                }
                rows.add(cells);
            }
        }
        json.add("rows", rows);
        json.addProperty("hover_row", ShanhaiHoloMenuState.panelHoverRow());
        json.addProperty("hover_cell", ShanhaiHoloMenuState.panelHoverCell());
        json.addProperty("keyboard", ShanhaiHoloMenuState.keyboardFocus());
        json.addProperty("command_length", ShanhaiHoloMenuPanel.command().length());
        json.addProperty("pending_editor", ShanhaiHoloMenuPending.isPending());
        json.addProperty("cell_width_bu", ShanhaiHoloMenuPanel.CELL_W_BU);
        json.addProperty("row_pitch_blocks", ShanhaiHoloMenuTuning.PANEL_ROW_PITCH_BLOCKS
                * ShanhaiHoloMenuLayout.panelScale(ShanhaiHoloMenuState.distance()));
        GTDishanhaiMod.LOGGER.info("{} panel_dump_json {}", LOG_PREFIX, json);
        return reply(source, "dump", "panel_dump_json");
    }

    private static int dump(CommandSourceStack source) {
        var p = Minecraft.getInstance().player;
        if (p == null) return fail(source, "no_player");
        String layout = ShanhaiHoloMenuState.layoutName();
        float distance = ShanhaiHoloMenuState.distance();
        GTDishanhaiMod.LOGGER.info("{} tuning_json {}", LOG_PREFIX, ShanhaiHoloMenuTuning.toJson());
        GTDishanhaiMod.LOGGER.info("{} layout_json_column {}", LOG_PREFIX, ShanhaiHoloMenuLayout.toJson(false));
        GTDishanhaiMod.LOGGER.info("{} layout_json_row {}", LOG_PREFIX, ShanhaiHoloMenuLayout.toJson(true));
        GTDishanhaiMod.LOGGER.info("{} pose_json {}", LOG_PREFIX, ShanhaiHoloMenuLayout.dumpJson(
                layout, p.getX(), p.getY(), p.getZ(), p.getEyeHeight(), p.getYRot(), distance));
        GTDishanhaiMod.LOGGER.info("{} pose_check layout={} {}", LOG_PREFIX, layout, ShanhaiHoloMenuLayout.checksLine(
                layout, p.getX(), p.getY(), p.getZ(), p.getEyeHeight(), p.getYRot(), distance));
        return reply(source, "dump", "pose_json");
    }

    private static int fail(CommandSourceStack source, String key) {
        source.sendFailure(Component.translatable("gt_shanhai.holo.menu." + key));
        return 0;
    }

    private static int reply(CommandSourceStack source, String key, Object... args) {
        GTDishanhaiMod.LOGGER.info("{} cmd {} state={}", LOG_PREFIX, key, ShanhaiHoloMenuState.describe());
        source.sendSuccess(() -> Component.translatable("gt_shanhai.holo.menu." + key, args), false);
        return 1;
    }
}
