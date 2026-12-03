package com.dishanhai.gt_shanhai.common.culture;

import net.minecraft.resources.ResourceLocation;

/** One player's discovery or an administrator's presentation preview. Text values are translation keys. */
public record CultureNotice(ResourceLocation id, String category, String department, String rarity, int rarityRank,
                            String type, String title, String content, String icon, String animation, String sound,
                            int durationTicks, boolean dismissible, long count, long firstTick, long lastTick,
                            boolean preview) {}
