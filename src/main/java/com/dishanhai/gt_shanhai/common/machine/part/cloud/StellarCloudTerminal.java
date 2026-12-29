package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.helpers.WirelessTerminalMenuHost;
import appeng.menu.implementations.PatternAccessTermMenu;
import appeng.parts.AEBasePart;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.lowdragmc.lowdraglib.gui.factory.UIFactory;
import com.lowdragmc.lowdraglib.gui.modular.IUIHolder;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import de.mari_023.ae2wtlib.terminal.WTMenuHost;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

/** 樣板管理終端只提供網路入口，原件、租約及操作回執仍由原庫的 Session 管理。 */
public final class StellarCloudTerminal extends UIFactory<StellarCloudTerminal.Holder> {
    private static final StellarCloudTerminal INSTANCE = new StellarCloudTerminal();

    private StellarCloudTerminal() {
        super(new ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_cloud_terminal"));
    }

    public static void register() {
        UIFactory.register(INSTANCE);
    }

    public static void open(ServerPlayer player, PatternAccessTermMenu menu) {
        if (player.containerMenu != menu || menu.getPlayer() != player || !menu.stillValid(player)
                || player.isSpectator() || !player.serverLevel().getServer().isSameThread()
                || !(menu.getTarget() instanceof IActionHost host)) return;
        var node = host.getActionableNode();
        var target = StellarCloudLibraryMachine.terminalLibrary(player, node);
        if (target == null || node == null) return;
        var holder = new Holder(target, new Connection(player, host, node.getGrid()));
        if (holder.isInvalid() || !INSTANCE.openUI(holder, player)) {
            player.displayClientMessage(Component.translatable("gt_shanhai.cloud.status.denied"), true);
        }
    }

    @Override protected ModularUI createUITemplate(Holder holder, Player player) {
        return holder.createUI(player);
    }

    @Override protected void writeHolderToSyncData(FriendlyByteBuf buffer, Holder holder) {
        // 客戶端不接收庫座標、網路節點或任何可回傳的操作憑證。
    }

    @Override @OnlyIn(Dist.CLIENT)
    protected Holder readHolderFromSyncData(FriendlyByteBuf buffer) {
        var definition = DShanhaiMachines.CLOUD_PATTERN_LIBRARY;
        var mirror = definition.getBlockEntityType().create(BlockPos.ZERO, definition.getBlock().defaultBlockState());
        if (mirror instanceof IMachineBlockEntity entity && entity.getMetaMachine() instanceof StellarCloudLibraryMachine machine) {
            return new Holder(machine, null);
        }
        throw new IllegalStateException("Missing cloud pattern library client mirror");
    }

    static final class Holder implements IUIHolder {
        private final StellarCloudLibraryMachine target;
        private final @Nullable Connection connection;

        private Holder(StellarCloudLibraryMachine target, @Nullable Connection connection) {
            this.target = target;
            this.connection = connection;
        }

        @Override public ModularUI createUI(Player player) {
            if (connection == null) target.getHolder().getSelf().setLevel(player.level());
            return target.createLibraryUI(player, this);
        }

        boolean permits(ServerPlayer player, StellarCloudLibraryMachine machine) {
            return connection != null && connection.player == player && target == machine && !isInvalid();
        }

        @Override public boolean isInvalid() {
            return connection != null && !connection.valid(target);
        }

        @Override public boolean isRemote() { return connection == null; }
        @Override public void markAsDirty() { if (connection != null) target.markDirty(); }
    }

    /** 僅存在於伺服器。目標和網路在開啟時固定，不因分網或成員變化而切換到另一台主機。 */
    private static final class Connection {
        private final ServerPlayer player;
        private final IActionHost host;
        private final IGrid grid;
        private long checkedTick = Long.MIN_VALUE;
        private @Nullable IGridNode wirelessNode;

        Connection(ServerPlayer player, IActionHost host, IGrid grid) {
            this.player = player;
            this.host = host;
            this.grid = grid;
        }

        boolean valid(StellarCloudLibraryMachine target) {
            if (player.isSpectator() || !player.isAlive()) return false;
            var node = currentNode();
            return node != null && node.isActive() && node.getGrid() == grid && target.permitsTerminal(player, grid);
        }

        private @Nullable IGridNode currentNode() {
            if (host instanceof WirelessTerminalMenuHost wireless) {
                if (wireless.getPlayer() != player || !present(wireless)) return null;
                // LDLib 在一刻內多次讀取格子和控件狀態；AE2 的範圍檢查和扣電只推進一次。
                long tick = player.serverLevel().getServer().getTickCount();
                if (checkedTick != tick) {
                    checkedTick = tick;
                    wirelessNode = wireless.onBroadcastChanges(player.containerMenu) ? wireless.getActionableNode() : null;
                }
                return wirelessNode;
            }
            if (host instanceof AEBasePart part) {
                var cable = part.getHost();
                if (cable == null || !cable.isInWorld() || cable.getPart(part.getSide()) != part
                        || !reachable(cable.getBlockEntity())) return null;
            } else if (!(host instanceof BlockEntity block) || !reachable(block)) {
                return null;
            }
            return host.getActionableNode();
        }

        private boolean present(WirelessTerminalMenuHost wireless) {
            if (wireless.getItemStack().isEmpty()) return false;
            Integer slot = wireless.getSlot();
            if (slot != null) return player.getInventory().getItem(slot) == wireless.getItemStack();
            return player.getMainHandItem() == wireless.getItemStack() || player.getOffhandItem() == wireless.getItemStack()
                    || wireless instanceof WTMenuHost wearable && wearable.stillValid();
        }

        private boolean reachable(BlockEntity block) {
            var level = player.serverLevel();
            if (block == null || block.getLevel() != level || block.isRemoved()) return false;
            var pos = block.getBlockPos();
            return player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 64
                    && level.hasChunkAt(pos) && level.getBlockEntity(pos) == block && level.mayInteract(player, pos);
        }
    }
}
