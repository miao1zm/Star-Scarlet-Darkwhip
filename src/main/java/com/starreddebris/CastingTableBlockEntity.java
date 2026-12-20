package com.starreddebris;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 铸造台的方块实体。
 *
 * 槽位：装备 / 材料 A / 材料 B / 产出 / 7 个升级槽（放生物头颅，每颗 +1 解锁位）。
 * 一轮锻造：装备 + 材料槽里的材料（各 1 个）+ 升级槽里的头颅（各 1 个）一起结算，
 * 材料锻进装备的副本、头颅提高解锁上限，然后装备整体挪进产出槽。
 */
public class CastingTableBlockEntity extends BlockEntity implements MenuProvider, Container {
    public static final int SLOT_EQUIPMENT = 0;
    public static final int SLOT_MATERIAL_A = 1;
    public static final int SLOT_MATERIAL_B = 2;
    public static final int SLOT_OUTPUT = 3;
    /** 4 个真实槽位；左边的 7 格只是展示（不放物品）。 */
    public static final int SLOT_COUNT = 4;

    /** ContainerData 索引（客户端界面按这几个下标读）。 */
    public static final int DATA_PROGRESS = 0;
    public static final int DATA_DURATION = 1;
    public static final int DATA_USED = 2;
    public static final int DATA_UNLOCKED = 3;
    public static final int DATA_COUNT = 4;

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            ItemStack weapon = weapon();
            return switch (index) {
                case DATA_PROGRESS -> progress;
                case DATA_DURATION -> duration;
                case DATA_USED -> Forging.usedSlots(weapon);
                case DATA_UNLOCKED -> Forging.unlockedSlots(weapon);
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case DATA_PROGRESS -> progress = value;
                case DATA_DURATION -> duration = value;
                default -> {
                }
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    private int progress;
    private int duration = Forging.baseDuration();

    public CastingTableBlockEntity(BlockPos pos, BlockState state) {
        super(StarRedDebris.CASTING_TABLE_BE.get(), pos, state);
    }

    public ContainerData data() {
        return data;
    }

    /** 界面左侧面板读这把武器：优先装备槽，其次产出槽。 */
    public ItemStack weapon() {
        ItemStack equipment = items.get(SLOT_EQUIPMENT);
        if (Forging.canForge(equipment)) {
            return equipment;
        }
        ItemStack output = items.get(SLOT_OUTPUT);
        return Forging.canForge(output) ? output : ItemStack.EMPTY;
    }

    public static boolean isHead(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ItemTags.SKULLS);
    }

    // ---- 计时 / 结算 ----

    public boolean isForging() {
        return progress > 0;
    }

    public int progress() {
        return progress;
    }

    public int duration() {
        return duration;
    }

    public void startForging(int ticks) {
        this.progress = 1;
        this.duration = Math.max(1, ticks);
        setChanged();
    }

    /** 服务端每 tick 调用（由方块的 ticker 驱动）。 */
    public void tick() {
        if (level == null || level.isClientSide() || progress <= 0) {
            return;
        }
        progress++;
        if (progress >= duration) {
            finishForging();
        }
        setChanged();
    }

    /** 结算：头颅（放在材料槽里）先加解锁位 → 材料锻进装备副本 → 装备挪进产出槽。 */
    private void finishForging() {
        progress = 0;
        duration = Forging.baseDuration();

        ItemStack equipment = items.get(SLOT_EQUIPMENT);
        List<Integer> materialSlots = new ArrayList<>(2);
        List<Integer> headSlots = new ArrayList<>(2);
        for (int slot = SLOT_MATERIAL_A; slot <= SLOT_MATERIAL_B; slot++) {
            ItemStack stack = items.get(slot);
            if (isHead(stack)) {
                headSlots.add(slot);
            } else if (Forging.materialOf(stack).isPresent() && Forging.materialAllowed(equipment, stack)) {
                // 护甲不吃攻击向材料：结算层再挡一次，材料留在槽里不消耗
                materialSlots.add(slot);
            }
        }
        if (!Forging.canForge(equipment) || (materialSlots.isEmpty() && headSlots.isEmpty())) {
            setChanged();
            return;
        }

        ItemStack forged = equipment.copy();
        if (!headSlots.isEmpty()) {
            Forging.addHeadSlots(forged, headSlots.size());
        }
        // 结算层二次校验：已锻过的同类材料直接跳过、不消耗（防止绕过菜单重复锻）
        List<Integer> consumedMaterialSlots = new ArrayList<>(materialSlots.size());
        List<ItemStack> materials = new ArrayList<>(materialSlots.size());
        for (int slot : materialSlots) {
            ItemStack stack = items.get(slot);
            if (Forging.hasMaterial(forged, stack)) {
                continue;
            }
            materials.add(stack.copy());
            consumedMaterialSlots.add(slot);
        }
        if (!consumedMaterialSlots.isEmpty() && level != null) {
            // 没材料也重算一次：让「槽位 n / m」和头颅解锁后的数字立刻刷新
            Forging.apply(forged, materials, level.registryAccess());
        }

        for (int slot : consumedMaterialSlots) {
            ItemStack stack = items.get(slot);
            stack.shrink(1);
            if (stack.isEmpty()) {
                items.set(slot, ItemStack.EMPTY);
            }
        }
        for (int slot : headSlots) {
            ItemStack stack = items.get(slot);
            stack.shrink(1);
            if (stack.isEmpty()) {
                items.set(slot, ItemStack.EMPTY);
            }
        }
        items.set(SLOT_EQUIPMENT, ItemStack.EMPTY);
        items.set(SLOT_OUTPUT, forged);
        // 成就：星红/黑暗血脉锻造升级（就近玩家发放）
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            com.starreddebris.crimson.advancement.CrimsonAdvancements.onForgingFinished(
                    serverLevel, worldPosition, forged, materials);
        }
        setChanged();
    }

    // ---- MenuProvider ----

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.starreddebris.casting_table");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new CastingTableMenu(containerId, playerInventory, this);
    }

    // ---- Container ----

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) {
            setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return level != null
                && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(worldPosition.getX() + 0.5,
                        worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) <= 64.0;
    }

    @Override
    public void clearContent() {
        items.clear();
        setChanged();
    }

    /** 方块被破坏时把槽位里的东西全部掉出来。 */
    public void dropContents() {
        if (level == null) {
            return;
        }
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                net.minecraft.world.Containers.dropItemStack(level,
                        worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                        stack);
            }
        }
        items.clear();
    }

    // ---- 持久化（26.3 用 ValueInput / ValueOutput）----

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("progress", progress);
        output.putInt("duration", duration);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ContainerHelper.loadAllItems(input, items);
        progress = input.getIntOr("progress", 0);
        duration = input.getIntOr("duration", Forging.baseDuration());
    }
}
