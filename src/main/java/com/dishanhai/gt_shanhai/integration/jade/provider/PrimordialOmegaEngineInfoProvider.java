package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity;
import com.dishanhai.gt_shanhai.client.branding.BrandInspection;
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks;
import com.dishanhai.gt_shanhai.common.machine.primordial.OmegaTelemetry;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec2;
import snownee.jade.api.Accessor;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.ui.Element;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.Rect2i;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElementHelper;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.callback.JadeBeforeRenderCallback.ColorSetting;
import snownee.jade.api.theme.Theme;
import snownee.jade.impl.Tooltip;
import snownee.jade.impl.ui.TextElement;

/** Ω 主机在 Jade 标记贡献来源后替换冲突的行。 */
public enum PrimordialOmegaEngineInfoProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "primordial_omega_engine_info");
    public static final ResourceLocation DETAILED = new ResourceLocation("gt_shanhai", "omega_detailed");
    private static final String DATA = "primordialOmegaEngine";
    private static final List<ResourceLocation> REPLACED = List.of(
            new ResourceLocation("gtceu", "multiblock_structure"), new ResourceLocation("gtceu", "machine_mode"),
            new ResourceLocation("gtceu", "parallel_info"), new ResourceLocation("gtceu", "recipe_logic_provider"),
            new ResourceLocation("gtceu", "workable_provider"), new ResourceLocation("gtceu", "controllable_provider"),
            new ResourceLocation("gtlcore", "recipe_multiplier_provider"));

    public static boolean isOmega(BlockAccessor accessor) {
        return accessor.getBlockEntity() instanceof MetaMachineBlockEntity holder
                && holder.getMetaMachine() instanceof PrimordialOmegaEngineMachine engine
                && PrimordialIdentity.ENGINE.equals(engine.getDefinition().getId());
    }

    @Override
    public ResourceLocation getUid() { return UID; }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        try {
            if (accessor == null || accessor.getBlockEntity() == null) return;
            if (!(accessor.getBlockEntity() instanceof com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity mbe)) return;
            if (!(mbe.getMetaMachine() instanceof PrimordialOmegaEngineMachine engine)) return;

            if (PrimordialIdentity.ENGINE.equals(engine.getDefinition().getId())) {
                data.put(DATA, OmegaTelemetry.capture(engine));
                return;
            }

            var tag = new CompoundTag();
            tag.putBoolean("formed", engine.isFormed());
            tag.putBoolean("working", engine.getRecipeLogic().isWorking());
            tag.putBoolean("hasModules", engine.hasModules);
            tag.putInt("moduleCount", engine.getModuleSet().size());
            tag.putBoolean("overdriver", engine.hasOverdriverInstalled());
            // 产出倍率：主机对全部已连接模块取最大值（万物增殖核心），1 倍时不写
            int outputMultiplier = engine.getMountedOutputMultiplier();
            if (outputMultiplier > 1) tag.putInt("outputMultiplier", outputMultiplier);
            data.put(DATA, tag);
        } catch (Exception ignored) {}
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (accessor == null || accessor.getBlockEntity() == null) return;
        if (!(accessor.getBlockEntity() instanceof com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity mbe)) return;
        if (!(mbe.getMetaMachine() instanceof PrimordialOmegaEngineMachine)) return;

        var data = accessor.getServerData().getCompound(DATA);
        if (data.isEmpty() || isOmega(accessor)) return;

        var helper = IElementHelper.get();
        tooltip.add(helper.text(Component.literal("§6§l原初引擎")));

        if (!data.getBoolean("formed")) {
            tooltip.add(helper.text(Component.literal("§c◆ 结构未成型")));
            return;
        }

        int moduleCount = data.getInt("moduleCount");
        if (data.getBoolean("hasModules") && moduleCount > 0) {
            tooltip.add(helper.text(Component.literal("§b◆ 已连接模块: §f" + moduleCount + " §7个")));
        } else {
            tooltip.add(helper.text(Component.literal("§8◆ 未连接模块")));
        }

        tooltip.add(helper.text(Component.literal(data.getBoolean("working") ? "§a◆ 状态: 运行中" : "§7◆ 状态: 待机")));

        if (data.getBoolean("overdriver")) {
            tooltip.add(helper.text(Component.literal("§d◆ 超限模式 · 已激活")));
        }

        int outputMultiplier = data.getInt("outputMultiplier");
        if (outputMultiplier > 1) {
            tooltip.add(helper.text(Component.literal("§6☆ 产出倍率: §f×" + outputMultiplier)));
        }
    }

    public void collect(ITooltip tooltip, Accessor<?> accessor) {
        if (!(accessor instanceof BlockAccessor block) || !isOmega(block)) return;
        var config = IWailaConfig.get().getPlugin();
        if (!config.get(UID)) return;
        var snapshot = accessor.getServerData().getCompound(DATA);
        if (!snapshot.contains("state")) return;
        REPLACED.forEach(tooltip::remove);
        if (tooltip instanceof Tooltip lines) {
            // A compatibility provider can put the native structure warning beside its own diagnostics.
            for (var line : lines.lines) {
                line.getAlignedElements(IElement.Align.LEFT).removeIf(PrimordialOmegaEngineInfoProvider::duplicateStructure);
                line.getAlignedElements(IElement.Align.RIGHT).removeIf(PrimordialOmegaEngineInfoProvider::duplicateStructure);
            }
            lines.lines.removeIf(line -> line.getAlignedElements(IElement.Align.LEFT).isEmpty()
                    && line.getAlignedElements(IElement.Align.RIGHT).isEmpty());
        }
        tooltip.add(1, new Status(block, snapshot).tag(UID));
        boolean expanded = accessor.showDetails();
        if (!expanded && !config.get(DETAILED)) {
            if (snapshot.getBoolean("formed")) tooltip.add(PrimordialIdentity.text("jade_details"), UID);
            return;
        }
        long parallel = snapshot.getLong("parallel");
        tooltip.add(PrimordialIdentity.text("theoretical"), UID);
        tooltip.add(PrimordialIdentity.text("parallel_live", parallel < 0 ? PrimordialIdentity.text("unknown") : parallel), UID);
        tooltip.add(PrimordialIdentity.text("thread_live", snapshot.getInt("running"), snapshot.getLong("configured")), UID);
        var protocols = snapshot.getList("protocols", 8);
        var names = Component.empty();
        for (int i = 0; i < protocols.size(); i++) {
            if (i > 0) names.append(" · ");
            names.append(PrimordialIdentity.text("craft." + protocols.getString(i)));
        }
        tooltip.add(PrimordialIdentity.text("active_protocols", protocols.isEmpty() ? PrimordialIdentity.text("no_protocols") : names), UID);
        tooltip.add(PrimordialIdentity.text("grid_draw", snapshot.getString("draw")), UID);
        tooltip.add(PrimordialIdentity.text("grid_balance", snapshot.contains("balance") ? snapshot.getString("balance") : "—"), UID);
        tooltip.add(PrimordialIdentity.text("modifiers", factor(snapshot.getDouble("energyFactor")),
                factor(snapshot.getDouble("timeFactor"))), UID);
        if (expanded) {
            tooltip.add(PrimordialIdentity.text("thread_effective", snapshot.getLong("capacity")), UID);
            tooltip.add(PrimordialIdentity.text("connected_modules", snapshot.getInt("modules")), UID);
            if (snapshot.contains("reason")) {
                var reason = Component.Serializer.fromJson(snapshot.getString("reason"));
                if (reason != null) tooltip.add(reason, UID);
            }
        }
    }

    private static boolean duplicateStructure(IElement element) {
        if (!(element instanceof TextElement text)) return false;
        if (text.text instanceof Component component && component.getContents() instanceof TranslatableContents translated) {
            return translated.getKey().equals("gtceu.multiblock.invalid_structure")
                    || translated.getKey().equals("gtceu.top.invalid_structure");
        }
        String message = text.getMessage();
        return Component.translatable("gtceu.multiblock.invalid_structure").getString().equals(message)
                || Component.translatable("gtceu.top.invalid_structure").getString().equals(message);
    }

    public boolean theme(ITooltip tooltip, Rect2i area, GuiGraphics graphics, Accessor<?> accessor, ColorSetting color) {
        if (!tooltip.get(UID).isEmpty()) color.theme.setValue(Palette.OMEGA);
        return false;
    }

    private static final class Palette {
        private static final Theme OMEGA = create();

        private static Theme create() {
            var theme = new Theme();
            theme.id = UID;
            theme.backgroundColor = 0x14100d;
            theme.borderColor[0] = 0xffb28a55;
            theme.borderColor[1] = 0xff8a673f;
            theme.borderColor[2] = 0xff29496b;
            theme.borderColor[3] = 0xff554332;
            theme.titleColor = 0xffe2c58b;
            theme.normalColor = 0xffe0f1ff;
            theme.squareBorder = true;
            theme.opacity = .95f;
            return theme;
        }
    }

    private static String factor(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static final class Status extends Element {
        private static final BrandInspection ENTER = new BrandInspection();
        private static final BrandInspection CHANGE = new BrandInspection();
        private record Target(net.minecraft.world.level.Level level, long pos) {}
        private record Reading(Target target, String state, long batches, int workers) {}

        private final Target target;
        private final Reading reading;
        private final Component label;
        private final Vec2 size;
        private final int color;

        private Status(BlockAccessor accessor, CompoundTag data) {
            target = new Target(accessor.getLevel(), accessor.getPosition().asLong());
            String state = data.getString("state");
            reading = new Reading(target, state, data.getLong("done"), data.getInt("running"));
            label = PrimordialIdentity.text("state." + state);
            size = new Vec2(Minecraft.getInstance().font.width(label) + 20, 15);
            color = switch (state) {
                case "unformed", "low_power", "fault" -> 0xffff9b7d;
                case "running", "loaded" -> 0xff92dfff;
                default -> 0xffe2c58b;
            };
        }

        @Override public Vec2 getSize() { return size; }
        @Override public String getMessage() { return label.getString(); }

        @Override
        public void render(GuiGraphics graphics, float x, float y, float right, float bottom) {
            float reveal = ENTER.progress(target);
            float update = CHANGE.progress(reading);
            EngineeringMarks.OMEGA.draw(graphics, x + 1, y, 14, reveal, 1);
            graphics.drawString(Minecraft.getInstance().font, label, (int) x + 18, (int) y + 3, color, false);
            int underline = (int) ((size.x - 19) * update);
            if (underline > 0) graphics.fill((int) x + 18, (int) y + 13, (int) x + 18 + underline, (int) y + 14, 0xff967342);
        }
    }
}
