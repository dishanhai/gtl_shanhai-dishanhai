package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.primordial.PrimordialTooltip;
import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.client.branding.BrandInspection;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Brand;
import com.dishanhai.gt_shanhai.common.machine.aetherophasic.AetherophasicEnginePreviewMachine;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec2;
import net.minecraftforge.registries.ForgeRegistries;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.Element;

public enum PrimordialJadeIdentity implements IBlockComponentProvider {
    INSTANCE;

    static final ResourceLocation ID = new ResourceLocation("gt_shanhai", "primordial_identity");

    @Override public ResourceLocation getUid() { return ID; }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        var id = accessor.getBlockEntity() instanceof MetaMachineBlockEntity holder && holder.getMetaMachine() != null
                ? holder.getMetaMachine().getDefinition().getId() : ForgeRegistries.BLOCKS.getKey(accessor.getBlock());
        Component role = PrimordialTooltip.role(id);
        Brand brand = BrandRegistry.forMachine(id);
        if (brand == null && role == null) return;
        if (brand == null) brand = BrandRegistry.IMAGINATION;
        Brand mark = BrandRegistry.markForMachine(id);
        tooltip.add(new Plate(accessor, brand, mark == null ? brand : mark));
        if (PrimordialIdentity.ENGINE.equals(id)) {
            tooltip.add(PrimordialIdentity.text("institute").append(" · ").append(PrimordialIdentity.designation()));
            tooltip.add(Component.translatable("gt_shanhai.engineering.jade.primordial_omega_engine"));
        } else if (id != null && "gt_shanhai".equals(id.getNamespace())) {
            switch (id.getPath()) {
                case "guixu_vision_core", "guixu_kerr_singularity_engine", "guixu_penrose_containment_field",
                     AetherophasicEnginePreviewMachine.ID ->
                        tooltip.add(Component.translatable("gt_shanhai.engineering.jade." + id.getPath()));
            }
        }
        if (role != null) tooltip.add(role);
    }

    private static final class Plate extends Element {
        private static final BrandInspection MOTION = new BrandInspection();

        private record Hover(net.minecraft.world.level.Level level, long pos, Brand brand) {}
        private final Hover hover;
        private final Component text;
        private final Vec2 size;

        Plate(BlockAccessor accessor, Brand brand, Brand mark) {
            hover = new Hover(accessor.getLevel(), accessor.getPosition().asLong(), mark);
            text = brand.affiliation();
            size = new Vec2(Minecraft.getInstance().font.width(text) + 25, 18);
        }

        @Override public Vec2 getSize() { return size; }
        @Override public String getMessage() { return text.getString(); }

        @Override
        public void render(GuiGraphics graphics, float x, float y, float right, float bottom) {
            float age = MOTION.progress(hover);
            BrandClient.drawAnimated(graphics, hover.brand(), x + 1, y, 16, age, 1);
            graphics.drawString(Minecraft.getInstance().font, text, (int) x + 21, (int) y + 4,
                    0xff000000 | hover.brand().getHighlight(), false);
        }
    }
}
