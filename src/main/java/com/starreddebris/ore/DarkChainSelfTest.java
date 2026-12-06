package com.starreddebris.ore;

import com.starreddebris.Forging;
import com.starreddebris.StarRedDebris;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.AnvilUpdateEvent;

/**
 * 黑暗系列（黑暗矿石 → 黑暗血脉 → 铁砧）的断言，挂在 /starreddebris selftest 里。
 *
 * <p>诚实说明：这里只断言「注册 / 数值 / 铁砧配方 / 进度注册」这些静态可查的东西。
 * 区块生成（{@link DarkOreRetrogen}）和战利品表（精准采集 / 时运）依赖真实世界生成，
 * 无法在命令里静态断言，需要进游戏挖矿验证 —— 这里只打印一行 NOTE，不冒充通过。
 */
public final class DarkChainSelfTest {
    private DarkChainSelfTest() {
    }

    public static List<String> run(RegistryAccess registries) {
        List<String> out = new ArrayList<>();
        out.add("NOTE dark.gen: 区块生成(retrogen)与战利品表无法静态断言，需进游戏挖矿验证");

        check(out, "dark.items", item("dark_orb") && item("shadow_star") && item("black_heart")
                        && item("shadow_of_darkness") && item("dark_grip") && item("dark_bloodline"),
                "6 个物品注册");
        check(out, "dark.blocks", block("dark_ore") && block("deepslate_dark_ore"), "2 个矿石方块注册");

        ItemStack bloodline = new ItemStack(DarkChain.DARK_BLOODLINE.get());
        check(out, "dark.durability", bloodline.getOrDefault(DataComponents.MAX_DAMAGE, 0) == 987,
                "maxDamage=" + bloodline.getOrDefault(DataComponents.MAX_DAMAGE, 0));
        check(out, "dark.attributes", bloodline.has(DataComponents.ATTRIBUTE_MODIFIERS),
                "ATTRIBUTE_MODIFIERS 组件存在");

        check(out, "dark.forgeWhitelist",
                Forging.canForge(bloodline)
                        && Forging.canForge(new ItemStack(StarRedDebris.STAR_RED_BLOODLINE.get()))
                        && !Forging.canForge(new ItemStack(Items.DIRT)),
                "canForge(dark)=true canForge(star)=true canForge(dirt)=false");

        ItemStack dye = new ItemStack(Items.DYE.black());
        check(out, "dark.anvil.grip_forward",
                anvil(new ItemStack(StarRedDebris.STAR_RED_BLOODLINE.get()), dye, DarkChain.DARK_GRIP.get()),
                "星红血脉 + 黑染料 → 黑暗握把（正放）");
        check(out, "dark.anvil.grip_reverse",
                anvil(dye, new ItemStack(StarRedDebris.STAR_RED_BLOODLINE.get()), DarkChain.DARK_GRIP.get()),
                "黑染料 + 星红血脉 → 黑暗握把（反放）");
        check(out, "dark.anvil.bloodline_forward",
                anvil(new ItemStack(DarkChain.DARK_GRIP.get()), new ItemStack(DarkChain.SHADOW_OF_DARKNESS.get()),
                        DarkChain.DARK_BLOODLINE.get()),
                "黑暗握把 + 黑暗之影 → 黑暗血脉（正放）");
        check(out, "dark.anvil.bloodline_reverse",
                anvil(new ItemStack(DarkChain.SHADOW_OF_DARKNESS.get()), new ItemStack(DarkChain.DARK_GRIP.get()),
                        DarkChain.DARK_BLOODLINE.get()),
                "黑暗之影 + 黑暗握把 → 黑暗血脉（反放）");

        check(out, "dark.advancement", advancement(registries, "recipes/misc/dark_orb")
                        && advancement(registries, "recipes/misc/black_heart")
                        && advancement(registries, "recipes/misc/shadow_of_darkness"),
                "3 个进度已注册");
        out.add("NOTE dark.recipes: 配方由 RecipeManager 加载，命令内不做静态断言（进游戏看配方书）");
        check(out, "dark.lavaModifierRegistered",
                DarkOre.LAVA_ABOVE_BOOST != null && DarkOre.LAVA_ABOVE_BOOST.get() != null,
                "starreddebris:lava_above_boost 放置修饰符已注册（当前 JSON 未引用）");
        return out;
    }

    private static boolean item(String id) {
        return BuiltInRegistries.ITEM.containsKey(Identifier.fromNamespaceAndPath(StarRedDebris.MODID, id));
    }

    private static boolean block(String id) {
        return BuiltInRegistries.BLOCK.containsKey(Identifier.fromNamespaceAndPath(StarRedDebris.MODID, id));
    }

    private static boolean anvil(ItemStack left, ItemStack right, net.minecraft.world.item.Item expected) {
        try {
            AnvilUpdateEvent event = new AnvilUpdateEvent(left, right, "", ItemStack.EMPTY, 0, 0, null);
            DarkChain.onAnvilUpdate(event);
            return event.getOutput().is(expected) && event.getXpCost() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean advancement(RegistryAccess registries, String path) {
        try {
            return registries.lookupOrThrow(Registries.ADVANCEMENT)
                    .get(net.minecraft.resources.ResourceKey.create(Registries.ADVANCEMENT,
                            Identifier.fromNamespaceAndPath(StarRedDebris.MODID, path)))
                    .isPresent();
        } catch (Throwable t) {
            return false;
        }
    }

    private static void check(List<String> out, String name, boolean ok, String detail) {
        out.add((ok ? "PASS " : "FAIL ") + name + " (" + detail + ")");
    }
}
