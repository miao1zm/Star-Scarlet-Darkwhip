package com.starreddebris.worldgen;

import com.starreddebris.StarRedDebris;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * 星红之城：只有一个 NBT 模板的结构片段。
 *
 * <p>26.3 的模板目录是 <b>单数</b> {@code data/<ns>/structure/}（26.3 实测：原版模板就在
 * {@code data/minecraft/structure/} 下），所以 id 与文件都按单数走。</p>
 *
 * <p>片段实例会被序列化进区块存档（TPX/TPY/TPZ + Template 四个字段由
 * {@link TemplateStructurePiece} 负责），重载时按 Template 字符串重新取模板。</p>
 */
public class StarRedCityPiece extends TemplateStructurePiece {
    /** 模板 id：既是资源位置，也是写进存档的 Template 字符串。 */
    public static final String TEMPLATE_ID = StarRedDebris.MODID + ":star_red_city";

    /** 首次生成时用：直接给模板管理器和模板原点。 */
    public StarRedCityPiece(StructureTemplateManager templateManager, BlockPos origin) {
        super(StarRedDebris.STAR_RED_CITY_PIECE.get(), 0, templateManager,
                Identifier.parse(TEMPLATE_ID), TEMPLATE_ID, createPlaceSettings(), origin);
    }

    /** 从区块存档反序列化时用（StructurePieceType#load 的落地实现）。 */
    public StarRedCityPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(StarRedDebris.STAR_RED_CITY_PIECE.get(), tag, context.structureTemplateManager(),
                id -> createPlaceSettings());
    }

    private static StructurePlaceSettings createPlaceSettings() {
        return new StructurePlaceSettings()
                .setRotation(Rotation.NONE)
                .setMirror(Mirror.NONE)
                // 模板里有 0 个实体，但保留实体（以后要塞怪可以直接写进 NBT）
                .setIgnoreEntities(false);
    }

    /**
     * 模板里的 data marker（结构方块 data 模式）在放置后在这里落地。
     *
     * <p>结构内的特殊怪物就挂这个口子：按 marker 名字 new 实体 → moveTo → addFreshEntity。
     * 现在结构里还没有 marker，留空。</p>
     */
    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random,
                                    BoundingBox box) {
        // 预留：结构内特殊怪物（待做）
    }
}
