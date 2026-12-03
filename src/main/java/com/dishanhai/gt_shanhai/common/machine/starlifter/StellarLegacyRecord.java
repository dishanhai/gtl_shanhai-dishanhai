package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

record StellarLegacyRecord(UUID player, UUID event, ResourceLocation source, GlobalPos sourcePosition, GlobalPos controller,
                           UUID account, StellarLegacyReward.Tier tier, int previousStage, long beforeCap,
                           long afterCap, StellarLegacyReward.Grant grant, long gameTime, int dialogue, boolean claimed) {
    StellarLegacyRecord committed() {
        return new StellarLegacyRecord(player, event, source, sourcePosition, controller, account, tier, previousStage, beforeCap,
                afterCap, grant, gameTime, dialogue, true);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putInt("Schema", 1);
        tag.putBoolean("Claimed", claimed);
        tag.putUUID("Player", player);
        tag.putUUID("Event", event);
        tag.putString("Source", source.toString());
        tag.put("SourcePosition", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, sourcePosition).result().orElseThrow());
        tag.put("Controller", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, controller).result().orElseThrow());
        tag.putUUID("ControllerId", UUID.nameUUIDFromBytes((controller.dimension().location() + ":" + controller.pos().asLong())
                .getBytes(StandardCharsets.UTF_8)));
        tag.putUUID("Account", account);
        tag.putString("Tier", tier.name());
        tag.putInt("PreviousStage", previousStage);
        tag.putInt("Stage", grant.stage());
        tag.putLong("PreviousCap", beforeCap);
        tag.putLong("Cap", afterCap);
        var unlocked = new ListTag();
        grant.technologies().forEach(id -> unlocked.add(StringTag.valueOf(id)));
        tag.put("Technology", unlocked);
        tag.putString("Points", grant.points().toString());
        tag.putLong("GameTime", gameTime);
        tag.putInt("Dialogue", dialogue);
        return tag;
    }

    static StellarLegacyRecord load(CompoundTag tag) {
        if (tag.getInt("Schema") != 1) throw new IllegalArgumentException("Unknown stellar legacy record schema");
        var grant = new StellarLegacyReward.Grant(tag.getInt("Stage"),
                tag.getList("Technology", Tag.TAG_STRING).stream().map(Tag::getAsString).toList(),
                StellarEvolutionSavedData.parseSavedAmount(tag.getString("Points")));
        return new StellarLegacyRecord(tag.getUUID("Player"), tag.getUUID("Event"), new ResourceLocation(tag.getString("Source")),
                GlobalPos.CODEC.parse(NbtOps.INSTANCE, tag.get("SourcePosition")).result().orElseThrow(),
                GlobalPos.CODEC.parse(NbtOps.INSTANCE, tag.get("Controller")).result().orElseThrow(),
                tag.getUUID("Account"), StellarLegacyReward.Tier.valueOf(tag.getString("Tier")), tag.getInt("PreviousStage"),
                tag.getLong("PreviousCap"), tag.getLong("Cap"), grant, tag.getLong("GameTime"), tag.getInt("Dialogue"),
                tag.getBoolean("Claimed"));
    }
}
