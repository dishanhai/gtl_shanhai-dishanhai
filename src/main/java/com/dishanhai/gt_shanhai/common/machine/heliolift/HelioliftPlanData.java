package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialTotals.*;

/** Optional, versioned station extension. The outer registry requires exact NBT round trips. */
final class HelioliftPlanData {
    private HelioliftPlanData() {}

    static CompoundTag write(HelioliftIndustry state) {
        var tag = new CompoundTag();
        tag.putInt("Schema", 1);
        tag.putInt("Selected", state.selected());
        tag.putString("Mode", state.mode().name());
        tag.putInt("Cursor", state.cursor);
        tag.putIntArray("Work", state.work.clone());
        tag.put("Costs", state.totals.save());
        tag.put("Received", amounts(state.received));
        tag.put("Returned", amounts(state.returned));
        tag.put("Delivered", amounts(state.delivered));
        tag.put("Held", amounts(state.inputs));
        tag.put("Pending", amounts(state.outputs));
        var plans = new ListTag();
        state.plans.forEach((slot, plan) -> {
            var entry = new CompoundTag();
            entry.putInt("Slot", slot);
            entry.putString("Name", plan.name());
            entry.putLongArray("Completed", state.counts.get(slot).clone());
            var orders = new ListTag();
            for (var order : plan.orders()) {
                var row = new CompoundTag();
                row.putString("Recipe", order.recipe());
                row.putString("Policy", order.policy().name());
                row.putInt("Product", order.product());
                row.putLong("Target", order.target());
                row.putIntArray("Groups", order.groups().stream().mapToInt(g -> g.layer() << 8 | g.mask()).toArray());
                orders.add(row);
            }
            entry.put("Orders", orders);
            plans.add(entry);
        });
        tag.put("Plans", plans);
        return tag;
    }

    static HelioliftIndustry read(HelioliftTariff price, CompoundTag tag) {
        var state = new HelioliftIndustry(price);
        require(tag.getInt("Schema") == 1);
        var plans = tag.getList("Plans", Tag.TAG_COMPOUND);
        require(!plans.isEmpty() && plans.size() <= 8);
        for (int i = 0; i < plans.size(); i++) {
            var entry = plans.getCompound(i);
            int slot = entry.getInt("Slot");
            require(slot >= 0 && slot < 8 && !state.plans.containsKey(slot));
            var elements = entry.getList("Orders", Tag.TAG_COMPOUND);
            var orders = new ArrayList<Order>();
            require(!elements.isEmpty() && elements.size() <= price.getSlots());
            int remaining = price.getSlots();
            for (int j = 0; j < elements.size(); j++) {
                var row = elements.getCompound(j);
                var codes = row.getIntArray("Groups");
                require(codes.length > 0 && codes.length <= remaining);
                remaining -= codes.length;
                var groups = new ArrayList<Group>();
                for (int code : codes) groups.add(new Group(code >>> 8, code & 0xff));
                orders.add(new Order(row.getString("Recipe"), groups, Policy.valueOf(row.getString("Policy")),
                        row.getInt("Product"), row.getLong("Target")));
            }
            var plan = new Plan(entry.getString("Name"), orders);
            require(HelioliftProgram.valid(plan, price.getTier(), price.getSlots()));
            var done = entry.getLongArray("Completed");
            require(done.length == orders.size());
            state.plans.put(slot, plan);
            state.counts.put(slot, done.clone());
        }
        int selected = tag.getInt("Selected");
        require(selected == -1 || state.plans.containsKey(selected));
        state.restore(selected, Mode.valueOf(tag.getString("Mode")), tag.getInt("Cursor"));
        var work = tag.getIntArray("Work");
        require(work.length == state.work.length);
        System.arraycopy(work, 0, state.work, 0, work.length);
        state.totals.read(tag.getCompound("Costs"));
        readAmounts(tag.getCompound("Received"), state.received, false);
        readAmounts(tag.getCompound("Returned"), state.returned, false);
        readAmounts(tag.getCompound("Delivered"), state.delivered, false);
        readAmounts(tag.getCompound("Held"), state.inputs, false);
        readAmounts(tag.getCompound("Pending"), state.outputs, false);
        return state;
    }
}
