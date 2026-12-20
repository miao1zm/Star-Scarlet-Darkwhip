package com.starreddebris.worldgen;

import com.mojang.serialization.MapCodec;
import com.starreddebris.StarRedDebris;
import com.starreddebris.monster.ServerTasks;
import com.starreddebris.monster.TalismanKeeper;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/**
 * 星红之城（{@code starreddebris:star_red_city}）— 冰刺平原的地表建筑。
 *
 * <p>生成节奏在数据包：{@code random_spread} + spacing 256 / separation 40。</p>
 *
 * <p>结构生成完毕后（{@link #afterPlace}）：</p>
 * <ul>
 *   <li>遍历本区块范围，把木桶 / 箱子套上末地城战利品表</li>
 *   <li>把护符者的投放排到主线程（世界生成线程里 addFreshEntity 会被丢掉）</li>
 * </ul>
 */
public class StarRedCityStructure extends Structure {
    public static final MapCodec<StarRedCityStructure> CODEC = Structure.simpleCodec(StarRedCityStructure::new);

    /** 模板水平尺寸（模板实测 size = 32 × 17 × 32），只用来把建筑居中到区块中心。 */
    private static final int WIDTH = 32;
    private static final int DEPTH = 32;

    /** 每座城投放的护符者数量（已大幅削减，避免扎堆）。 */
    private static final int KEEPERS_PER_CITY = 1;

    public StarRedCityStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        // onTopOfChunkCenter 内含生物群系校验（不是冰刺平原直接返回 empty），
        // 高度取区块中心柱的地表首空 y。
        return onTopOfChunkCenter(context, Heightmap.Types.WORLD_SURFACE_WG,
                pieces -> addPieces(context, pieces));
    }

    /** 放 Piece 的逻辑。可见性为 {@code protected}：暗红维度版
     *  {@code com.starreddebris.crimson.worldgen.CrimsonCityStructure} 复用同一模板与 Piece，
     *  冰刺平原的行为完全不变。 */
    protected static void addPieces(GenerationContext context, StructurePiecesBuilder pieces) {
        ChunkPos chunkPos = context.chunkPos();
        int centerX = chunkPos.getMiddleBlockX();
        int centerZ = chunkPos.getMiddleBlockZ();
        int y = context.chunkGenerator().getFirstFreeHeight(centerX, centerZ,
                Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
        // 模板原点在西北角，往回退半个尺寸才能让建筑居中在区块中心上。
        BlockPos origin = new BlockPos(centerX - WIDTH / 2, y, centerZ - DEPTH / 2);
        pieces.addPiece(new StarRedCityPiece(context.structureTemplateManager(), origin));
    }

    /**
     * 结构放置完毕后的收尾。<b>每个覆盖到的区块调用一次</b>，传进来的 boundingBox 就是
     * 该区块的范围，所以只管扫自己这一块：同一格容器不会被扫两次，整片区域也不会漏。
     */
    @Override
    public void afterPlace(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                           RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, PiecesContainer pieces) {
        if (pieces.pieces().isEmpty()) {
            return;
        }
        BoundingBox structureBox = StructurePiece.createBoundingBox(pieces.pieces().stream());
        int minX = Math.max(chunkBox.minX(), structureBox.minX());
        int maxX = Math.min(chunkBox.maxX(), structureBox.maxX());
        int minY = Math.max(chunkBox.minY(), structureBox.minY());
        int maxY = Math.min(chunkBox.maxY(), structureBox.maxY());
        int minZ = Math.max(chunkBox.minZ(), structureBox.minZ());
        int maxZ = Math.min(chunkBox.maxZ(), structureBox.maxZ());

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    applyEndCityLoot(level, new BlockPos(x, y, z));
                }
            }
        }
        scheduleKeepers(level, structureBox, chunkPos, random);
    }

    /**
     * 木桶 / 箱子 → 清空原有内容（模板里若写了硬编码物品），换成末地城战利品表。
     *
     * <p>容器内容是开箱时才结算的（{@code unpackLootTable}），所以这里只写 key + 打脏标记，
     * 首次打开时按玩家抽取。</p>
     */
    private static void applyEndCityLoot(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.BARREL) && !state.is(Blocks.CHEST) && !state.is(Blocks.TRAPPED_CHEST)) {
            return;
        }
        // 世界生成期方块实体走 WorldGenRegion 的 DUMMY 占位，getBlockEntity 会把它实体化，
        // 返回的就是随后晋升进 LevelChunk 的那个对象，改动会跟着区块存下去。
        if (!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container)) {
            return;
        }
        container.clearContent();
        container.setLootTable(BuiltInLootTables.END_CITY_TREASURE);
        container.setChanged();
    }

    /**
     * 把护符者投放排到主线程。
     *
     * <p>世界生成线程里 {@code addFreshEntity} 会被丢掉，并且会刷
     * {@code Detected unsafe terrain read during worldgen}（实测），所以这里只排任务。</p>
     *
     * <p>{@code afterPlace} 每覆盖一个区块调一次，用"锚点区块"判断保证只排一次。</p>
     */
    private static void scheduleKeepers(WorldGenLevel level, BoundingBox box, ChunkPos chunkPos, RandomSource random) {
        BlockPos center = box.getCenter();
        int anchorX = center.getX() >> 4;
        int anchorZ = center.getZ() >> 4;
        if (chunkPos.x() != anchorX || chunkPos.z() != anchorZ) {
            return;
        }
        ServerLevel server = level.getLevel();
        if (server == null) {
            return;
        }
        // 用独立随机源，别把世界生成的 RandomSource 带出线程
        RandomSource spawnRandom = RandomSource.create(random.nextLong());
        retryKeepers(server, box, spawnRandom, anchorX, anchorZ, 0);
    }

    private static void retryKeepers(ServerLevel server, BoundingBox box, RandomSource random,
                                     int anchorX, int anchorZ, int attempt) {
        ServerTasks.schedule(() -> {
            if (attempt > 60) {
                return;
            }
            if (!server.hasChunk(anchorX, anchorZ)) {
                retryKeepers(server, box, random, anchorX, anchorZ, attempt + 1);
                return;
            }
            placeKeepers(server, box, random);
        }, attempt == 0 ? 40 : 20);
    }

    /** 主线程执行：在城里找平地放下护符者。 */
    public static void placeKeepers(ServerLevel server, BoundingBox box, RandomSource random) {
        int spawned = 0;
        for (int i = 0; i < KEEPERS_PER_CITY; i++) {
            for (int attempt = 0; attempt < 16; attempt++) {
                int x = box.minX() + random.nextInt(Math.max(1, box.getXSpan()));
                int z = box.minZ() + random.nextInt(Math.max(1, box.getZSpan()));
                BlockPos pos = new BlockPos(x, box.maxY(), z);
                while (pos.getY() > box.minY() && !server.getBlockState(pos).isSolid()) {
                    pos = pos.below();
                }
                pos = pos.above();
                if (server.getBlockState(pos).isSolid() || !server.getBlockState(pos.below()).isSolid()) {
                    continue;
                }
                TalismanKeeper keeper = StarRedDebris.TALISMAN_KEEPER.get()
                        .create(server, net.minecraft.world.entity.EntitySpawnReason.STRUCTURE);
                if (keeper == null) {
                    return;
                }
                keeper.setCityBox(box);
                keeper.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                        random.nextFloat() * 360.0F, 0.0F);
                server.addFreshEntity(keeper);
                spawned++;
                break;
            }
        }
        StarRedDebris.log("星红之城：投放护符者 " + spawned + " 只 @ " + box.getCenter());
    }

    @Override
    public StructureType<?> type() {
        return StarRedDebris.STAR_RED_CITY_STRUCTURE_TYPE.get();
    }
}
