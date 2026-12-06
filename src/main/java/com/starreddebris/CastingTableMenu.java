package com.starreddebris;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 铸造台界面：装备槽 + 材料 A + 材料 B → 产出槽，左边 7 个升级槽（放生物头颅解锁）。
 *
 * 准入规则（就是之前材料放不进去的地方）：
 *  - 装备槽：只收星红血脉（Forging.canForge）；
 *  - 材料槽：**不设任何限制**，什么都能放；只有 {@link Forging#isMaterial} 认得的东西会被结算消耗；
 *  - 产出槽：不能放，只能取；
 *  - 升级槽：**只是展示**（左边 7 格，不放物品）；头颅放在材料槽里锻，每颗 +1 解锁位。
 *
 * 布局常量同时被 CastingTableScreen 使用，改坐标要两处一起改。
 */
public class CastingTableMenu extends AbstractContainerMenu {
    // ---- 槽位下标 ----
    public static final int SLOT_EQUIPMENT = 0;
    public static final int SLOT_MATERIAL_A = 1;
    public static final int SLOT_MATERIAL_B = 2;
    public static final int SLOT_OUTPUT = 3;
    public static final int BLOCK_SLOTS = CastingTableBlockEntity.SLOT_COUNT;

    // ---- 界面尺寸与槽位坐标（像素）----
    public static final int IMAGE_WIDTH = 224;
    public static final int IMAGE_HEIGHT = 176;
    public static final int SLOT_ROW_Y = 40;
    public static final int EQUIPMENT_X = 101;
    public static final int MATERIAL_A_X = 130;
    public static final int MATERIAL_B_X = 159;
    public static final int OUTPUT_X = 199;
    public static final int CELL_ROW1_X = 10;
    public static final int CELL_ROW2_X = 21;
    public static final int CELL_X_STEP = 21;
    public static final int CELL_ROW1_Y = 34;
    public static final int CELL_ROW2_Y = 58;
    public static final int INVENTORY_X = 31;
    public static final int INVENTORY_Y = 92;
    public static final int HOTBAR_Y = 150;

    private final ContainerData data;
    private final CastingTableBlockEntity table;
    private final Player player;
    private final boolean clientSide;

    /** 服务端构造。 */
    public CastingTableMenu(int containerId, Inventory playerInventory, CastingTableBlockEntity table) {
        this(containerId, playerInventory, table, table.data(), table, false);
    }

    /** 客户端构造：方块实体在客户端同样存在（由方块创建），这里直接取它。 */
    public CastingTableMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, resolveClient(playerInventory, buf));
    }

    private CastingTableMenu(int containerId, Inventory playerInventory, ClientContext context) {
        this(containerId, playerInventory, context.container(),
                new SimpleContainerData(CastingTableBlockEntity.DATA_COUNT), context.table(), true);
    }

    private CastingTableMenu(int containerId, Inventory playerInventory, Container container,
                             ContainerData data, CastingTableBlockEntity table, boolean clientSide) {
        super(StarRedDebris.CASTING_TABLE_MENU.get(), containerId);
        this.data = data;
        this.table = table;
        this.player = playerInventory.player;
        this.clientSide = clientSide;

        // 装备槽
        this.addSlot(new Slot(container, SLOT_EQUIPMENT, EQUIPMENT_X, SLOT_ROW_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return Forging.canForge(stack);
            }

            @Override
            public boolean mayPickup(Player player) {
                return !isBusy();
            }
        });
        // 材料槽：不设限制
        this.addSlot(new Slot(container, SLOT_MATERIAL_A, MATERIAL_A_X, SLOT_ROW_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return !isBusy();
            }

            @Override
            public boolean mayPickup(Player player) {
                return !isBusy();
            }
        });
        this.addSlot(new Slot(container, SLOT_MATERIAL_B, MATERIAL_B_X, SLOT_ROW_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return !isBusy();
            }

            @Override
            public boolean mayPickup(Player player) {
                return !isBusy();
            }
        });
        // 产出槽：只能取
        this.addSlot(new Slot(container, SLOT_OUTPUT, OUTPUT_X, SLOT_ROW_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return !isBusy();
            }
        });
        // 7 个升级槽只是展示，不放物品；头颅放在上面两个材料槽里锻

        // 玩家背包
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9,
                        INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, HOTBAR_Y));
        }

        this.addDataSlots(data);
    }

    private record ClientContext(Container container, CastingTableBlockEntity table) {
    }

    private static ClientContext resolveClient(Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        if (playerInventory.player.level().getBlockEntity(pos) instanceof CastingTableBlockEntity table) {
            return new ClientContext(table, table);
        }
        return new ClientContext(new SimpleContainer(CastingTableBlockEntity.SLOT_COUNT), null);
    }

    /** 锻造中锁住所有输入槽（材料/装备/头颅）。 */
    private boolean isBusy() {
        return this.table != null && this.table.isForging();
    }

    private ItemStack weapon() {
        return this.table != null ? this.table.weapon() : ItemStack.EMPTY;
    }

    public int progress() {
        return this.data.get(CastingTableBlockEntity.DATA_PROGRESS);
    }

    public int duration() {
        return this.data.get(CastingTableBlockEntity.DATA_DURATION);
    }

    public int usedSlots() {
        return this.data.get(CastingTableBlockEntity.DATA_USED);
    }

    public int unlockedSlots() {
        return this.data.get(CastingTableBlockEntity.DATA_UNLOCKED);
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (this.clientSide || this.table == null) {
            return;
        }
        tryStartForging();
    }

    /**
     * 服务端每 tick：装备 + 至少一个材料/头颅 + 产出槽为空 + 槽位够 + 玩家有 1 级经验 → 开一轮。
     * 经验在起手时扣，进度走完自动结算。
     */
    private void tryStartForging() {
        CastingTableBlockEntity table = this.table;
        if (table.isForging() || !table.getItem(SLOT_OUTPUT).isEmpty()) {
            return;
        }
        ItemStack equipment = table.getItem(SLOT_EQUIPMENT);
        if (!Forging.canForge(equipment)) {
            return;
        }
        int materials = 0;
        int heads = 0;
        for (int slot = SLOT_MATERIAL_A; slot <= SLOT_MATERIAL_B; slot++) {
            ItemStack stack = table.getItem(slot);
            // 头颅唯一可以重复锻：每颗 +1 解锁位，不算材料、不参与「同名材料只能用一次」
            if (CastingTableBlockEntity.isHead(stack)) {
                heads++;
                continue;
            }
            if (!Forging.isMaterial(stack)) {
                continue;
            }
            // 护甲只吃白名单（终誓追随 / 金锭）：其余攻击向材料当成没放，不扣经验、不开工
            if (!Forging.materialAllowed(equipment, stack)) {
                continue;
            }
            // 每种材料只能锻一次：已经锻过就直接判定无效（不扣经验、不开工）
            if (Forging.hasMaterial(equipment, stack)) {
                return;
            }
            materials++;
        }
        if (materials == 0 && heads == 0) {
            return;
        }
        int used = Forging.usedSlots(equipment);
        int unlocked = Forging.unlockedSlots(equipment);
        if (materials > 0 && used + materials > unlocked) {
            return;
        }
        if (heads > 0 && unlocked >= Forging.MAX_SLOTS) {
            return;
        }
        boolean creative = this.player.isCreative();
        if (!creative) {
            if (this.player.experienceLevel < 1) {
                return;
            }
            this.player.giveExperienceLevels(-1);
        }
        table.startForging(Forging.durationFor(equipment));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack result = stack.copy();
        int playerStart = BLOCK_SLOTS;
        int playerEnd = this.slots.size();
        int mainStart = BLOCK_SLOTS;
        int mainEnd = BLOCK_SLOTS + 27;
        int hotbarStart = mainEnd;
        int hotbarEnd = playerEnd;

        if (index < BLOCK_SLOTS) {
            if (!this.moveItemStackTo(stack, playerStart, playerEnd, true)) {
                return ItemStack.EMPTY;
            }
        } else if (Forging.canForge(stack)) {
            if (!this.moveItemStackTo(stack, SLOT_EQUIPMENT, SLOT_EQUIPMENT + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (CastingTableBlockEntity.isHead(stack)) {
            if (!this.moveItemStackTo(stack, SLOT_MATERIAL_A, SLOT_MATERIAL_B + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (Forging.isMaterial(stack)) {
            if (!this.moveItemStackTo(stack, SLOT_MATERIAL_A, SLOT_MATERIAL_B + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (index >= hotbarStart) {
            if (!this.moveItemStackTo(stack, mainStart, mainEnd, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, hotbarStart, hotbarEnd, false)) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.table == null || this.table.stillValid(player);
    }
}
