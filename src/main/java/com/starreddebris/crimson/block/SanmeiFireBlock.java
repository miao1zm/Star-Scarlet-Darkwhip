package com.starreddebris.crimson.block;

import com.starreddebris.StarRedDebris;
import com.starreddebris.crimson.CrimsonDimension;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 三昧真火（{@code starreddebris:sanmei_fire}）。
 *
 * <p>26.3 签名（javap 核对 {@code BlockBehaviour} / {@code BaseFireBlock}）：</p>
 * <ul>
 *   <li>{@code protected boolean canSurvive(BlockState, LevelReader, BlockPos)}</li>
 *   <li>{@code protected BlockState updateShape(BlockState, LevelReader, ScheduledTickAccess, BlockPos,
 *       Direction, BlockPos, BlockState, RandomSource)}</li>
 *   <li>{@code protected void entityInside(BlockState, Level, BlockPos, Entity, InsideBlockEffectApplier, boolean)}</li>
 * </ul>
 *
 * <p>规则：下方是空气就烧不起来（{@link #canSurvive} 返回 false，邻居更新时 {@link #updateShape}
 * 直接给空气，方块被移除）；护甲耐久每 <b>100 tick（5 秒）</b>结算一次；
 * 粒子用 {@link ParticleTypes#DUST} + 紫色 RGB（{@link DustParticleOptions}）配
 * {@link ParticleTypes#SOUL_FIRE_FLAME}，不用原版橙色火焰凑数。</p>
 */
public class SanmeiFireBlock extends BaseFireBlock {
    /** 每次受击的火焰伤害（原版火 1.0、灵魂火 2.0）。 */
    public static final float FIRE_DAMAGE = 1.5F;

    /** 紫火免疫标签（默认空表）。 */
    public static final TagKey<Item> SANMEI_FIRE_IMMUNE =
            TagKey.create(Registries.ITEM, CrimsonDimension.id("sanmei_fire_immune"));

    /** 护甲结算间隔：5 秒。 */
    public static final int ARMOR_INTERVAL_TICKS = 100;

    /** 紫色粉尘（0xRRGGBB + 缩放）。 */
    private static final DustParticleOptions PURPLE_DUST = new DustParticleOptions(0x8A2BE2, 1.6F);
    /** 内核偏亮的一层。 */
    private static final DustParticleOptions CORE_DUST = new DustParticleOptions(0xC46BFF, 0.9F);

    /** 掉落物在火里被烧毁前需要停留的 tick 数（PLAN §9.5：40 tick）。 */
    private static final int ITEM_BURN_TICKS = 40;

    /** 掉落物在火里累计停留 tick（弱引用，实体销毁后自动回收）。 */
    private static final Map<net.minecraft.world.entity.item.ItemEntity, Integer> ITEM_FIRE_TICKS = new WeakHashMap<>();

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** 同一 tick 内可能同时踩到多个紫火方块，只结算一次。 */
    private static final Map<LivingEntity, Integer> LAST_ARMOR_TICK = new WeakHashMap<>();

    public SanmeiFireBlock(Properties properties) {
        super(properties, FIRE_DAMAGE);
    }

    /** 不蔓延：紫火不会点燃周围方块。 */
    @Override
    protected boolean canBurn(BlockState state) {
        return false;
    }

    /**
     * 严格支撑判定：下方必须是「有实体碰撞面」的方块。
     * 空气、水/岩浆、原版火、三昧真火自身都不算支撑 —— 不许叠火、不许点水面。
     */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos belowPos = pos.below();
        BlockState below = level.getBlockState(belowPos);
        if (below.isAir() || !below.getFluidState().isEmpty()) {
            return false;
        }
        if (below.is(Blocks.FIRE) || below.is(Blocks.SOUL_FIRE) || below.is(this)) {
            return false;
        }
        return below.isFaceSturdy(level, belowPos, Direction.UP);
    }

    /** 支撑消失或邻居更新 → 立刻变空气（这就是“不能烧空气”的落地点）。 */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighborState,
                                     RandomSource random) {
        if (!this.canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighborState, random);
    }

    /**
     * 放置前的硬校验（射线 / 陨石 / 打火石 / 鸟蛋共用）。
     *
     * <p>目标格必须是纯空气（水、已有火、任何方块都不行），
     * 且下方满足 {@link #canSurvive} 的实体支撑条件。</p>
     */
    public static boolean canPlaceAt(BlockGetter level, BlockPos pos) {
        BlockState target = level.getBlockState(pos);
        if (!target.isAir() || !target.getFluidState().isEmpty()) {
            return false;
        }
        BlockPos belowPos = pos.below();
        BlockState below = level.getBlockState(belowPos);
        if (below.isAir() || !below.getFluidState().isEmpty()) {
            return false;
        }
        if (below.is(Blocks.FIRE) || below.is(Blocks.SOUL_FIRE)) {
            return false;
        }
        if (below.is(StarRedDebris.SANMEI_FIRE.get())) {
            return false;
        }
        return below.isFaceSturdy(level, belowPos, Direction.UP);
    }

    // ---- 蔓延与烧毁（需求：三昧真火在木头等可燃方块上会蔓延、烧毁）----

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel server) {
            server.scheduleTick(pos, this, 5 + server.getRandom().nextInt(5));
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.tick(state, level, pos, random);
        if (!this.canSurvive(state, level, pos)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            return;
        }
        spread(level, pos, random);
        // 只有周围还有可燃方块才继续调度，避免无主火区永久占用定时 tick
        if (hasFlammableNeighbor(level, pos)) {
            level.scheduleTick(pos, this, 10 + random.nextInt(10));
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos,
                                  net.minecraft.world.level.block.Block neighborBlock,
                                  net.minecraft.world.level.redstone.Orientation orientation, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, orientation, movedByPiston);
        if (level instanceof ServerLevel server && hasFlammableNeighbor(server, pos)) {
            server.scheduleTick(pos, this, 5 + server.getRandom().nextInt(5));
        }
    }

    private static boolean hasFlammableNeighbor(ServerLevel level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            if (isFlammableForSanmei(level.getBlockState(pos.relative(dir)))) {
                return true;
            }
        }
        return false;
    }

    /** 每 10~20 tick 向相邻可燃方块蔓延：烧掉目标方块并尽量在原位点起三昧真火。 */
    private void spread(ServerLevel level, BlockPos pos, RandomSource random) {
        java.util.UUID owner = com.starreddebris.crimson.advancement.CrimsonAdvancements.fireOwner(level, pos);
        for (Direction dir : Direction.values()) {
            BlockPos target = pos.relative(dir);
            BlockState state = level.getBlockState(target);
            if (!isFlammableForSanmei(state) || random.nextFloat() > 0.5F) {
                continue;
            }
            boolean bamboo = state.is(Blocks.BAMBOO_PLANKS);
            BlockPos below = target.below();
            BlockState belowState = level.getBlockState(below);
            boolean canHoldFire = belowState.isFaceSturdy(level, below, Direction.UP)
                    && !belowState.is(this) && !belowState.is(Blocks.FIRE) && !belowState.is(Blocks.SOUL_FIRE);
            if (canHoldFire) {
                level.setBlock(target, this.defaultBlockState(), 3);
                if (owner != null) {
                    com.starreddebris.crimson.advancement.CrimsonAdvancements.setFireOwner(level, target, owner);
                }
                level.scheduleTick(target, this, 5 + random.nextInt(5));
            } else {
                level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);
            }
            // 只有 setBlock 真正执行后才记录；归属沿火链传播
            if (bamboo) {
                com.starreddebris.crimson.advancement.CrimsonAdvancements.recordBambooBurned(level, target, owner);
            }
        }
    }

    /** 可被三昧真火蔓延烧毁的方块：木板/原木/树叶/羊毛/竹制品等。 */
    public static boolean isFlammableForSanmei(BlockState state) {
        return state.is(net.minecraft.tags.BlockTags.PLANKS)
                || state.is(net.minecraft.tags.BlockTags.LOGS)
                || state.is(net.minecraft.tags.BlockTags.LEAVES)
                || state.is(net.minecraft.tags.BlockTags.WOOL)
                || state.is(net.minecraft.tags.BlockTags.WOOL_CARPETS)
                || state.is(net.minecraft.tags.BlockTags.WOODEN_SLABS)
                || state.is(net.minecraft.tags.BlockTags.WOODEN_STAIRS)
                || state.is(net.minecraft.tags.BlockTags.WOODEN_FENCES)
                || state.is(net.minecraft.tags.BlockTags.WOODEN_DOORS)
                || state.is(net.minecraft.tags.BlockTags.WOODEN_TRAPDOORS)
                || state.is(net.minecraft.tags.BlockTags.WOODEN_BUTTONS)
                || state.is(net.minecraft.tags.BlockTags.WOODEN_PRESSURE_PLATES)
                || state.is(net.minecraft.tags.BlockTags.BAMBOO_BLOCKS)
                || state.is(Blocks.BAMBOO)
                || state.is(Blocks.BAMBOO_PLANKS)
                || state.is(Blocks.SCAFFOLDING)
                || state.is(Blocks.BOOKSHELF)
                || state.is(Blocks.CRAFTING_TABLE)
                || state.is(Blocks.CHEST)
                || state.is(Blocks.TRAPPED_CHEST)
                || state.is(Blocks.HAY_BLOCK);
    }

    /** 紫色火焰：每 tick 两层尘 + 灵魂火苗，带随机速度。 */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        for (int i = 0; i < 2; i++) {
            level.addParticle(PURPLE_DUST,
                    pos.getX() + 0.25 + random.nextDouble() * 0.5,
                    pos.getY() + 0.15 + random.nextDouble() * 0.5,
                    pos.getZ() + 0.25 + random.nextDouble() * 0.5,
                    (random.nextDouble() - 0.5) * 0.04,
                    0.02 + random.nextDouble() * 0.03,
                    (random.nextDouble() - 0.5) * 0.04);
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(CORE_DUST,
                    pos.getX() + 0.2 + random.nextDouble() * 0.6,
                    pos.getY() + 0.1 + random.nextDouble() * 0.4,
                    pos.getZ() + 0.2 + random.nextDouble() * 0.6,
                    0.0, 0.01, 0.0);
        }
        if (random.nextInt(2) == 0) {
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5,
                    (random.nextDouble() - 0.5) * 0.02, 0.03, (random.nextDouble() - 0.5) * 0.02);
        }
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
                                InsideBlockEffectApplier applier, boolean isInside) {
        // 创造/旁观玩家不吃三昧真火（也不烧甲）：必须在 super 之前返回，否则基类火焰伤害照打
        if (!level.isClientSide() && entity instanceof net.minecraft.world.entity.player.Player player
                && (player.isCreative() || player.isSpectator())) {
            return;
        }
        super.entityInside(state, level, pos, entity, applier, isInside);
        if (level.isClientSide()) {
            return;
        }
        // PLAN §9.5：掉落物在火里 40 tick 内烧毁
        if (entity instanceof net.minecraft.world.entity.item.ItemEntity item) {
            int burned = ITEM_FIRE_TICKS.getOrDefault(item, 0) + 1;
            if (burned >= ITEM_BURN_TICKS) {
                ITEM_FIRE_TICKS.remove(item);
                item.discard();
            } else {
                ITEM_FIRE_TICKS.put(item, burned);
            }
            return;
        }
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        // 同一 tick 多块紫火只结算一次
        Integer last = LAST_ARMOR_TICK.get(living);
        if (last != null && last == living.tickCount) {
            return;
        }
        LAST_ARMOR_TICK.put(living, living.tickCount);
        // 5 秒一跳（100 tick），不是每 tick 扣
        if (living.tickCount % ARMOR_INTERVAL_TICKS != 0) {
            return;
        }
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack armor = living.getItemBySlot(slot);
            if (armor.isEmpty() || armor.is(SANMEI_FIRE_IMMUNE)) {
                continue;
            }
            int max = armor.getMaxDamage();
            if (max <= 0) {
                continue;
            }
            int damage = armor.getOrDefault(DataComponents.DAMAGE, 0);
            // 一次 5 秒结算 max/10 + 10 点：约 5 次 25 秒内烧穿一件满耐久护甲
            int next = damage + Math.max(10, max / 10);
            if (next >= max || living.getRandom().nextFloat() < 0.05F) {
                living.setItemSlot(slot, ItemStack.EMPTY);
                server.playSound(null, living.blockPosition(), SoundEvents.ITEM_BREAK.value(),
                        SoundSource.PLAYERS, 1.0F, 1.0F);
            } else {
                armor.set(DataComponents.DAMAGE, next);
                living.setItemSlot(slot, armor);
            }
        }
    }
}
