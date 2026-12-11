package com.dishanhai.gt_shanhai.common.item;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.TextFormatParser;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.function.Predicate;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PackMigratedItems {
    record Entry(String path, Rarity rarity, int count, String styledName, String[] tooltip) {
        Entry(String path, Rarity rarity, int count, String... tooltip) { this(path, rarity, count, null, tooltip); }
        Entry(String path, String... tooltip) { this(path, Rarity.COMMON, 64, tooltip); }
        Item create() { return new MigratedItem(new Item.Properties().rarity(rarity).stacksTo(count), styledName); }
        ResourceLocation id() { return ResourceLocation.fromNamespaceAndPath("dishanhai", path); }
    }

    private static final Entry[] ITEMS = {
        new Entry("copper_coin",
                "{golden}铜GT币{/}",
                "{bodySilver}基础工业货币，铜材质，广泛流通{/}",
                "{bodySilver}价值最低但不可或缺{/}"),
        new Entry("cupronickel_coin",
                "{golden}白铜GT币{/}",
                "{bodySilver}以白铜合金铸造的货币，质地坚硬耐磨损{/}",
                "{bodySilver}用于格雷科技能量交易或多方块设备支付{/}"),
        new Entry("silver_coin",
                "{golden}银GT币{/}",
                "{bodySilver}银质货币，导电性优良{/}",
                "{bodySilver}常用于中等价值交易与特殊蓝图购买{/}"),
        new Entry("gold_coin",
                "{golden}金GT币{/}",
                "{bodySilver}金质货币，高价值标准通货{/}",
                "{bodySilver}多数高阶组件与稀有资源的交易媒介{/}"),
        new Entry("platinum_coin",
                "{golden}铂GT币{/}",
                "{bodySilver}铂系货币，耐腐蚀、高密度{/}",
                "{bodySilver}用于支付顶级设备或超维材料{/}"),
        new Entry("osmium_coin",
                "{golden}锇GT币{/}",
                "{bodySilver}锇质货币，硬度与密度兼具{/}",
                "{bodySilver}涉及时空扭曲或极高压工艺的交易用币{/}"),
        new Entry("naquadah_coin",
                "{golden}硅岩GT币{/}",
                "{bodySilver}以硅岩（Naquadah）铸成，蕴含异常能量{/}",
                "{bodySilver}极少流通，多见于跨维度商业或暗影秘会{/}"),
        new Entry("neutronium_coin",
                "{golden}中子GT币{/}",
                "{bodySilver}由中子简并态物质压缩而成，密度趋近理论极限{/}",
                "{bodySilver}用于终极交易——据说连重力都能买通{/}"),
        new Entry("gravitational_medium", Rarity.EPIC, 64,
                "{aurora}从时空涟漪中提取的纯粹引力能量凝聚体{/}",
                "{bodySilver}每一条引力波都是宇宙的呼吸，而我们将它的脉搏凝固成实体。{/}"),
        new Entry("gravitational_antenna", Rarity.RARE, 64,
                "{electric}基础引力波收发组件，用于定向发射与接收时空涟漪{/}",
                "{bodySilver}天线矩阵规模越大，可解析的引力波信号越精细。{/}"),
        new Entry("gravitational_vibration_string", Rarity.RARE, 64,
                "{magic}简并态物质弦，在极端引力梯度下保持共振{/}",
                "{bodySilver}它在时空中刻下的每一道振动，都是一条未被倾听的引力波。{/}"),
        new Entry("artificial_neutron_star", Rarity.EPIC, 64,
                "{fire}将恒星核心压缩至临界半径的人造致密天体{/}",
                "{bodySilver}每一颗人造中子星的诞生，都是对引力物理的一次完美复刻。{/}"),
        new Entry("strong_interaction_droplet", Rarity.EPIC, 16,
                "{ultimateRainbow}来自光年之外的绝对光滑曲面——在水滴面前，一切物质都只是松散聚合{/}",
                "{bodySilver}强相互作用力锁死了每一个原子的位置，镜面之下是宇宙中最坚硬的谎言。{/}"),
        new Entry("gravitational_lens", Rarity.COMMON, 64,
                "{ultimateRainbow}扭曲时空的透镜，引力波天线发射器的核心组件",
                "{white_blue}将引力聚焦为毁灭性的扭曲力场，撕裂空间本身",
                "{golden}——倒悬于大地之上的审判之钉的\"眼睛\"——"),
        new Entry("taixu_dust", Rarity.COMMON, 64, "&$body_silver-太虚尘埃", new String[]{"{bodySilver}虚空风化后的碎屑，触感冰凉。投入熔炼炉可替代任意基础燃料{/}"}),
        new Entry("taixu_crystal_core", Rarity.COMMON, 64, "&$electric-太虚晶核", new String[]{"{bodySilver}太虚尘埃在高压下结晶而成，内部偶尔闪过不属于当前维度的光。{/}", "{bodySilver}用于合成太虚熔炼炉的升级部件。{/}"}),
        new Entry("taixu_liquid_droplet", Rarity.COMMON, 64, "&$water-太虚液滴", new String[]{"{bodySilver}从虚空中冷凝出的流体，流动无声。{/}", "{bodySilver}可作为真空零点能发生器的增效燃料。{/}"})
    };

    private PackMigratedItems() {}

    /** Distinguishes native entries from legacy or custom items in the creative tab. */
    private static final class MigratedItem extends Item {
        private final String styledName;
        MigratedItem(Properties props, String styledName) {
            super(props);
            this.styledName = styledName;
        }

        @Override
        public Component getName(ItemStack stack) {
            return styledName == null ? super.getName(stack)
                    : TextFormatParser.normalizeFcsComponent(Component.literal(styledName));
        }
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            boolean kube = ModList.get().isLoaded("kubejs");
            // StartupEvents has recorded builders before Forge dispatches RegisterEvent.
            unclaimed(id -> (kube && Legacy.declares(id)) || ForgeRegistries.ITEMS.containsKey(id))
                    .forEach(entry -> {
                        helper.register(entry.id(), entry.create());
                        if (FMLEnvironment.dist == Dist.CLIENT) Client.registerTooltip(entry);
                    });
        });
    }

    static java.util.stream.Stream<Entry> unclaimed(Predicate<ResourceLocation> claimed) {
        return java.util.Arrays.stream(ITEMS).filter(entry -> !claimed.test(entry.id()));
    }

    private static final class Client {
        static void registerTooltip(Entry entry) {
            String id = entry.id().toString();
            if (entry.styledName() != null) {
                com.dishanhai.gt_shanhai.api.TooltipEffectAPI.register(id, entry.tooltip());
            } else {
                com.dishanhai.gt_shanhai.api.DShanhaiItemTooltipAPI.register(id, entry.tooltip());
            }
        }
    }

    private static final class Legacy {
        static boolean declares(ResourceLocation id) {
            var builder = dev.latvian.mods.kubejs.registry.RegistryInfo.ITEM.objects.get(id);
            return builder != null && !builder.dummyBuilder && (builder.getRegistryType().bypassServerOnly ||
                    !dev.latvian.mods.kubejs.CommonProperties.get().serverOnly);
        }
    }

    @SubscribeEvent
    public static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        var tab = event.getTabKey().location();
        var kubeTab = ResourceLocation.fromNamespaceAndPath("kubejs", "tab");
        var expected = BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(kubeTab)
                ? kubeTab : ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "machine");
        if (!tab.equals(expected)) return;
        for (int i = 0; i < ITEMS.length; i++) {
            Entry entry = ITEMS[i];
            if (!(ForgeRegistries.ITEMS.getValue(entry.id()) instanceof MigratedItem item)) continue;
            ItemStack anchor = tab.equals(kubeTab) && entry.styledName() != null ? findPackAnchor(event, i) : null;
            if (anchor == null) event.accept(item);
            else event.getEntries().putBefore(anchor, item.getDefaultInstance(), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    private static ItemStack findPackAnchor(BuildCreativeModeTabContentsEvent event, int index) {
        // Only use the actual entries present in the pack tab; never use a numeric position.
        // ideal_ashes follows the trio in the legacy startup script.
        var nextPackItem = ResourceLocation.fromNamespaceAndPath("dishanhai", "ideal_ashes");
        for (var existing : event.getEntries()) {
            var id = ForgeRegistries.ITEMS.getKey(existing.getKey().getItem());
            if (nextPackItem.equals(id)) return existing.getKey();
            for (int i = index + 1; i < ITEMS.length; i++) {
                if (ITEMS[i].id().equals(id)) return existing.getKey();
            }
        }
        return null;
    }
}
