package com.dishanhai.gt_shanhai.common.item;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PackGtCoins {
    private record Coin(String path, String... tooltip) {
        ResourceLocation id() { return ResourceLocation.fromNamespaceAndPath("dishanhai", path); }
    }

    private static final Coin[] COINS = {
        new Coin("copper_coin",
                "{golden}铜GT币{/}",
                "{bodySilver}基础工业货币，铜材质，广泛流通{/}",
                "{bodySilver}价值最低但不可或缺{/}"),
        new Coin("cupronickel_coin",
                "{golden}白铜GT币{/}",
                "{bodySilver}以白铜合金铸造的货币，质地坚硬耐磨损{/}",
                "{bodySilver}用于格雷科技能量交易或多方块设备支付{/}"),
        new Coin("silver_coin",
                "{golden}银GT币{/}",
                "{bodySilver}银质货币，导电性优良{/}",
                "{bodySilver}常用于中等价值交易与特殊蓝图购买{/}"),
        new Coin("gold_coin",
                "{golden}金GT币{/}",
                "{bodySilver}金质货币，高价值标准通货{/}",
                "{bodySilver}多数高阶组件与稀有资源的交易媒介{/}"),
        new Coin("platinum_coin",
                "{golden}铂GT币{/}",
                "{bodySilver}铂系货币，耐腐蚀、高密度{/}",
                "{bodySilver}用于支付顶级设备或超维材料{/}"),
        new Coin("osmium_coin",
                "{golden}锇GT币{/}",
                "{bodySilver}锇质货币，硬度与密度兼具{/}",
                "{bodySilver}涉及时空扭曲或极高压工艺的交易用币{/}"),
        new Coin("naquadah_coin",
                "{golden}硅岩GT币{/}",
                "{bodySilver}以硅岩（Naquadah）铸成，蕴含异常能量{/}",
                "{bodySilver}极少流通，多见于跨维度商业或暗影秘会{/}"),
        new Coin("neutronium_coin",
                "{golden}中子GT币{/}",
                "{bodySilver}由中子简并态物质压缩而成，密度趋近理论极限{/}",
                "{bodySilver}用于终极交易——据说连重力都能买通{/}")
    };

    private PackGtCoins() {}

    /** Distinguishes native entries from legacy or custom items in the creative tab. */
    private static final class NativeCoin extends Item {
        NativeCoin() { super(new Item.Properties()); }
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            boolean kube = ModList.get().isLoaded("kubejs");
            // StartupEvents has recorded builders before Forge dispatches RegisterEvent.
            forEachUnclaimed(id -> (kube && Legacy.declares(id)) || ForgeRegistries.ITEMS.containsKey(id),
                    (id, lines) -> {
                        helper.register(id, new NativeCoin());
                        if (FMLEnvironment.dist == Dist.CLIENT) Client.registerTooltip(id, lines);
                    });
        });
    }

    static void forEachUnclaimed(Predicate<ResourceLocation> claimed, BiConsumer<ResourceLocation, String[]> register) {
        for (Coin coin : COINS) {
            ResourceLocation id = coin.id();
            if (!claimed.test(id)) register.accept(id, coin.tooltip());
        }
    }

    private static final class Client {
        static void registerTooltip(ResourceLocation id, String[] lines) {
            com.dishanhai.gt_shanhai.api.DShanhaiItemTooltipAPI.register(id.toString(), lines);
        }
    }

    private static final class Legacy {
        static boolean declares(ResourceLocation id) {
            return dev.latvian.mods.kubejs.registry.RegistryInfo.ITEM.objects.containsKey(id);
        }
    }

    @SubscribeEvent
    public static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        var tab = event.getTabKey().location();
        var expected = ModList.get().isLoaded("kubejs")
                ? ResourceLocation.fromNamespaceAndPath("kubejs", "tab") : ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "machine");
        if (!tab.equals(expected)) return;
        for (Coin coin : COINS) {
            if (ForgeRegistries.ITEMS.getValue(coin.id()) instanceof NativeCoin item) event.accept(item);
        }
    }
}
