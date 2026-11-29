package com.shanhai.common.luck;

import com.lowdragmc.lowdraglib.gui.factory.UIFactory;
import com.lowdragmc.lowdraglib.gui.modular.IUIHolder;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.shanhai.ShanhaiMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Map;

/**
 * 模式面板的<b>服务端权威入口</b>（LDLib {@code UIFactory}，与 {@code ShanhaiSaveEditFactory} /
 * {@code ShanhaiRealityInputFactory} / {@code ShanhaiCreativeItemsFactory} 同一套写法）。
 *
 * <h2>为什么必须走 UIFactory（不能纯客户端 new 一个 ModularUI）</h2>
 * LDLib 的控件动作在服务端只认 {@code player.containerMenu instanceof ModularUIContainer}，
 * 否则<b>直接丢弃、不报错</b>（本工程在这个坑上付过账，见 {@code ShanhaiSaveEditFactory} 的类注释 §一）。
 * 走 UIFactory 会在服务端建一份 UI、开一个真的 {@code ModularUIContainer}，客户端那份由
 * {@link #readHolderFromSyncData(FriendlyByteBuf)} 重建。
 *
 * <h2>模式为什么两边各存一份</h2>
 * 权威值在服务端（{@code player.getPersistentData()}）；客户端那份 Holder 只用来<b>立刻把标签画对</b>
 * （开面板时由 {@link #writeHolderToSyncData} 带过去，点按钮时两侧各自更新自己那份）。
 * 这样"点一下要等一个包回来才变"的那种手感不会出现。
 */
public final class ShanhaiLuckPanelFactory extends UIFactory<ShanhaiLuckPanelFactory.Holder> {

    /** 工厂 id（注册表键，也是"开界面"包里的分派键）。 */
    public static final ResourceLocation ID = new ResourceLocation("shanhai", "luck_mode");

    /** 单例（UIFactory 的注册表按 id 存，重复注册会被挡住）。 */
    public static final ShanhaiLuckPanelFactory INSTANCE = new ShanhaiLuckPanelFactory();

    /** 面板尺寸（逻辑像素，LDLib 会自己按 GUI 缩放画）。 */
    public static final int W = 232;
    /** 面板高度：标题 1 行 + 三个模式按钮 + 三行说明 + 一行状态 + 关闭按钮。 */
    public static final int H = 168;

    private ShanhaiLuckPanelFactory() {
        super(ID);
    }

    /** 幂等注册（第一次开面板时兜一次；两侧各跑一次也无害）。 */
    public static void registerOnce() {
        if (!UIFactory.FACTORIES.containsKey(ID)) {
            UIFactory.register(INSTANCE);
            ShanhaiMod.LOGGER.info("{} uifactory_registered id={} factories_now={}",
                    ShanhaiLuckEvents.PREFIX, ID, UIFactory.FACTORIES.size());
        }
    }

    /**
     * 开面板（<b>只在服务端调用才有意义</b>）。
     *
     * @return {@code true} = 服务端真的把容器开出来了
     */
    public static boolean open(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        registerOnce();
        final int mode = ShanhaiLuckState.mode(player);
        final boolean ok = INSTANCE.openUI(new Holder(false, mode), player);
        ShanhaiMod.LOGGER.info("{} openUI ok={} player={} mode={} sampler={}",
                ShanhaiLuckEvents.PREFIX, ok, player.getName().getString(),
                mode, ShanhaiLuckState.hasSampler(player));
        return ok;
    }

    @Override
    protected ModularUI createUITemplate(Holder holder, Player player) {
        return new ModularUI(W, H, holder, player)
                .widget(new ShanhaiLuckPanel(holder, player));
    }

    @Override
    protected Holder readHolderFromSyncData(FriendlyByteBuf buf) {
        return new Holder(true, buf.readVarInt());
    }

    @Override
    protected void writeHolderToSyncData(FriendlyByteBuf buf, Holder holder) {
        // v1：只带模式号（页面本身由按钮与标签构成，没有别的跨端状态）。
        // ⚠️ 与 readHolderFromSyncData 必须【一对一】：多写一个字段而读端少读，
        //    剩下半个包被后面任何一次读拿走 → LDLib 那边会抛 "ReaderIndex out of range"。
        buf.writeVarInt(holder.mode());
    }

    /** 面板持有者（两侧各一份；{@code remote} 由构造现场决定，不查全局 dist）。 */
    public static final class Holder implements IUIHolder {

        private final boolean remote;
        private int mode;

        public Holder(boolean remote, int mode) {
            this.remote = remote;
            this.mode = ShanhaiLuckMode.clamp(mode);
        }

        public int mode() {
            return this.mode;
        }

        public void setMode(int mode) {
            this.mode = ShanhaiLuckMode.clamp(mode);
        }

        @Override
        public ModularUI createUI(Player player) {
            return new ModularUI(W, H, this, player).widget(new ShanhaiLuckPanel(this, player));
        }

        @Override
        public boolean isInvalid() {
            return false;
        }

        @Override
        public boolean isRemote() {
            return this.remote;
        }

        @Override
        public void markAsDirty() {
            // 面板上没有需要回写的脏字段：权威值在玩家的 persistentData 里
        }

        @Override
        public String toString() {
            return "ShanhaiLuckHolder[remote=" + this.remote + ", mode=" + this.mode + "]";
        }
    }

    /** 诊断：当前注册的工厂数（日志用）。 */
    public static String factoriesLine() {
        return "factories=" + UIFactory.FACTORIES.size() + " registered=" + UIFactory.FACTORIES.containsKey(ID);
    }
}
