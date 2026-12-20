package com.starreddebris.crimson.advancement;

import com.starreddebris.StarRedDebris;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 成就图标物品（仅作为 Advancement 的 icon 载体，不进创造标签）。
 *
 * <p>贴图在 {@code assets/starreddebris/textures/advancement/<name>.png}，
 * 物品模型在 {@code assets/starreddebris/models/item/<name>.json}，
 * 物品定义在 {@code assets/starreddebris/items/<name>.json}。</p>
 */
public final class CrimsonAdvancementIcons {
    private CrimsonAdvancementIcons() {
    }

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(StarRedDebris.MODID);

    public static final DeferredItem<Item> EYE = ITEMS.registerSimpleItem("adv_eye");
    public static final DeferredItem<Item> STAR_UPGRADE = ITEMS.registerSimpleItem("adv_star_upgrade");
    public static final DeferredItem<Item> DARK_SUPREMACY = ITEMS.registerSimpleItem("adv_dark_supremacy");
    public static final DeferredItem<Item> SWALLOW_STARLIGHT = ITEMS.registerSimpleItem("adv_swallow_starlight");
    public static final DeferredItem<Item> DARK_MIGHTY = ITEMS.registerSimpleItem("adv_dark_mighty");
    public static final DeferredItem<Item> DARK_STRONGER = ITEMS.registerSimpleItem("adv_dark_stronger");
    public static final DeferredItem<Item> SUN_BIRD = ITEMS.registerSimpleItem("adv_sun_bird");
    public static final DeferredItem<Item> TRIO = ITEMS.registerSimpleItem("adv_trio");
    public static final DeferredItem<Item> MOD_SERIOUS = ITEMS.registerSimpleItem("adv_mod_serious");
    public static final DeferredItem<Item> REDSHIFT = ITEMS.registerSimpleItem("adv_redshift");
    public static final DeferredItem<Item> BLUESHIFT = ITEMS.registerSimpleItem("adv_blueshift");
    public static final DeferredItem<Item> NIGHT_SKY = ITEMS.registerSimpleItem("adv_night_sky");
    public static final DeferredItem<Item> RESONANCE = ITEMS.registerSimpleItem("adv_resonance");
    public static final DeferredItem<Item> DARK_BOSS = ITEMS.registerSimpleItem("adv_dark_boss");
    public static final DeferredItem<Item> FANGS = ITEMS.registerSimpleItem("adv_fangs");

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
