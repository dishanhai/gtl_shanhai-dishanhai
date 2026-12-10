package com.dishanhai.gt_shanhai.network;

import appeng.api.stacks.AEKey;

import com.dishanhai.gt_shanhai.common.ae2.quantum.PatternSourceLookupHelper;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 客户端 -> 服务端：合成状态详情页请求"这些物品分别是哪个样板总成在供"。
 * 只发未缓存过的 AEKey，服务端在玩家当前打开的合成状态菜单绑定的量子CPU所在网络内查找。
 */
public class PatternSourceRequestPacket {

    public static final int MAX_ENTRIES = 128;

    private final long requestId;
    private final int containerId;
    private final int cpuSerial;
    private final List<AEKey> keys;

    public PatternSourceRequestPacket(long requestId, int containerId, int cpuSerial, List<AEKey> keys) {
        this.requestId = requestId;
        this.containerId = containerId;
        this.cpuSerial = cpuSerial;
        this.keys = keys;
    }

    public static void encode(PatternSourceRequestPacket msg, FriendlyByteBuf buf) {
        buf.writeVarLong(msg.requestId);
        buf.writeVarInt(msg.containerId);
        buf.writeVarInt(msg.cpuSerial);
        buf.writeVarInt(msg.keys.size());
        for (AEKey key : msg.keys) {
            AEKey.writeKey(buf, key);
        }
    }

    public static PatternSourceRequestPacket decode(FriendlyByteBuf buf) {
        long requestId = buf.readVarLong();
        int containerId = buf.readVarInt();
        int cpuSerial = buf.readVarInt();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) {
            throw new io.netty.handler.codec.DecoderException("PatternSourceRequestPacket entry count out of range: " + count);
        }
        List<AEKey> keys = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            AEKey key = AEKey.readKey(buf);
            if (key != null) keys.add(key);
        }
        return new PatternSourceRequestPacket(requestId, containerId, cpuSerial, keys);
    }

    public static void handle(PatternSourceRequestPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().enqueueWork(() -> {
            if (player == null || msg.keys.isEmpty()) return;
            PatternSourceLookupHelper.resolveAndReply(player, msg.requestId, msg.containerId, msg.cpuSerial, msg.keys);
        });
        ctx.get().setPacketHandled(true);
    }
}
