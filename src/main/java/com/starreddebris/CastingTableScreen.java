package com.starreddebris;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * 铸造台界面 —— 原版灰底风格，全部用 fill 画，不依赖任何自定义贴图。
 *
 * 26.3 的坑：
 *  - Slot 不再自动画凹槽（extractSlot 只画物品），凹槽要自己画；色值采自原版
 *    textures/gui/sprites/container/slot.png：1px #373737 上/左、16x16 #8B8B8B、1px #FFFFFF 下/右。
 *  - 面板照原版 container：黑框 + #C6C6C6 + 上/左 #FFFFFF、下/右 #555555。
 *  - blit(Identifier...) 的 Identifier 是完整资源路径（"textures/gui/xxx.png"），本类不贴图。
 */
public class CastingTableScreen extends AbstractContainerScreen<CastingTableMenu> {
    private static final int PANEL_BORDER = 0xFF000000;
    private static final int PANEL_FILL = 0xFFC6C6C6;
    private static final int PANEL_HIGHLIGHT = 0xFFFFFFFF;
    private static final int PANEL_SHADOW = 0xFF555555;

    private static final int SLOT_DARK = 0xFF373737;
    private static final int SLOT_FILL = 0xFF8B8B8B;
    private static final int SLOT_HIGHLIGHT = 0xFFFFFFFF;

    private static final int TEXT_DARK = 0xFF404040;
    private static final int TEXT_SOFT = 0xFF555555;
    private static final int XP_GREEN = 0xFF80FF20;
    private static final int XP_GREEN_LIGHT = 0xFFC8FF8A;
    private static final int CELL_USED_TINT = 0x5580FF20;
    private static final int CELL_LOCKED_TINT = 0x66000000;
    private static final int LOCK_COLOR = 0xFF9A9A9A;

    /** 左侧「槽位」分组框。 */
    private static final int GROUP_X = 6;
    private static final int GROUP_Y = 22;
    private static final int GROUP_W = 90;
    private static final int GROUP_H = 56;

    /** 进度条内槽（外框在 extractBackground 里画）。 */
    private static final int BAR_X = 100;
    private static final int BAR_Y = 25;
    private static final int BAR_WIDTH = 116;
    private static final int BAR_HEIGHT = 7;

    private static final int PLUS_1_X = 123;
    private static final int PLUS_2_X = 152;
    private static final int PLUS_Y = 47;
    private static final int ARROW_X = 179;
    private static final int ARROW_Y = 47;
    private static final int COST_Y = 60;

    public CastingTableScreen(CastingTableMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, CastingTableMenu.IMAGE_WIDTH, CastingTableMenu.IMAGE_HEIGHT);
        this.inventoryLabelX = CastingTableMenu.INVENTORY_X;
        this.inventoryLabelY = 82;
    }

    /** 原版菜单底色 + 灰底面板 + 所有槽位凹槽 + 左侧分组框 / 加号 / 箭头（都早于物品绘制）。 */
    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(extractor, mouseX, mouseY, partialTick);

        int x = this.leftPos;
        int y = this.topPos;
        int w = CastingTableMenu.IMAGE_WIDTH;
        int h = CastingTableMenu.IMAGE_HEIGHT;

        drawPanel(extractor, x, y, w, h);
        drawGroup(extractor, x, y);

        for (Slot slot : this.menu.slots) {
            drawSlotWell(extractor, x + slot.x - 1, y + slot.y - 1);
        }
        drawCellStates(extractor, x, y);
        drawBarFrame(extractor, x, y);
        drawPlus(extractor, x + PLUS_1_X, y + PLUS_Y);
        drawPlus(extractor, x + PLUS_2_X, y + PLUS_Y);
        drawArrow(extractor, x + ARROW_X, y + ARROW_Y);
    }

    @Override
    public void extractContents(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractContents(extractor, mouseX, mouseY, partialTick);
        int x = this.leftPos;
        int y = this.topPos;

        drawProgress(extractor, x, y);

        extractor.text(this.font, Component.translatable("gui.starreddebris.casting_table.slots"),
                x + 10, y + 24, TEXT_DARK, false);
        extractor.text(this.font, Component.translatable("gui.starreddebris.casting_table.cost"),
                x + CastingTableMenu.EQUIPMENT_X - 1, y + COST_Y, TEXT_SOFT, false);
    }

    private void drawPanel(GuiGraphicsExtractor extractor, int x, int y, int w, int h) {
        extractor.fill(x, y, x + w, y + h, PANEL_BORDER);
        extractor.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_FILL);
        extractor.fill(x + 1, y + 1, x + w - 1, y + 2, PANEL_HIGHLIGHT);
        extractor.fill(x + 1, y + 1, x + 2, y + h - 1, PANEL_HIGHLIGHT);
        extractor.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, PANEL_SHADOW);
        extractor.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, PANEL_SHADOW);
    }

    private void drawGroup(GuiGraphicsExtractor extractor, int x, int y) {
        int gx = x + GROUP_X;
        int gy = y + GROUP_Y;
        extractor.fill(gx, gy, gx + GROUP_W, gy + GROUP_H, PANEL_SHADOW);
        extractor.fill(gx + 1, gy + 1, gx + GROUP_W - 1, gy + GROUP_H - 1, 0xFFADADAD);
    }

    /** 原版 18x18 槽位图案（色值采自 container/slot.png）。 */
    private void drawSlotWell(GuiGraphicsExtractor extractor, int wx, int wy) {
        extractor.fill(wx, wy, wx + 18, wy + 18, SLOT_DARK);
        extractor.fill(wx + 1, wy + 1, wx + 17, wy + 17, SLOT_FILL);
        extractor.fill(wx + 17, wy + 1, wx + 18, wy + 17, SLOT_HIGHLIGHT);
        extractor.fill(wx + 1, wy + 17, wx + 18, wy + 18, SLOT_HIGHLIGHT);
        extractor.fill(wx + 17, wy, wx + 18, wy + 1, SLOT_FILL);
        extractor.fill(wx, wy + 17, wx + 1, wy + 18, SLOT_FILL);
    }

    /** 升级槽展示：先画凹槽，再按状态叠色（已用=绿、未解锁=压暗+小锁）+ 头颅物品之后会盖在上面。 */
    private void drawCellStates(GuiGraphicsExtractor extractor, int x, int y) {
        int used = this.menu.usedSlots();
        int unlocked = this.menu.unlockedSlots();
        for (int i = 0; i < Forging.MAX_SLOTS; i++) {
            int cx = x + (i < 4
                    ? CastingTableMenu.CELL_ROW1_X + i * CastingTableMenu.CELL_X_STEP
                    : CastingTableMenu.CELL_ROW2_X + (i - 4) * CastingTableMenu.CELL_X_STEP);
            int cy = y + (i < 4 ? CastingTableMenu.CELL_ROW1_Y : CastingTableMenu.CELL_ROW2_Y);

            drawSlotWell(extractor, cx - 1, cy - 1);
            if (i < used) {
                extractor.fill(cx, cy, cx + 16, cy + 16, CELL_USED_TINT);
            } else if (i >= unlocked) {
                extractor.fill(cx, cy, cx + 16, cy + 16, CELL_LOCKED_TINT);
                drawLock(extractor, cx + 2, cy + 2);
            }
        }
    }

    private void drawBarFrame(GuiGraphicsExtractor extractor, int x, int y) {
        extractor.fill(x + BAR_X, y + BAR_Y, x + BAR_X + BAR_WIDTH, y + BAR_Y + BAR_HEIGHT, PANEL_BORDER);
        extractor.fill(x + BAR_X + 1, y + BAR_Y + 1,
                x + BAR_X + BAR_WIDTH - 1, y + BAR_Y + BAR_HEIGHT - 1, SLOT_DARK);
    }

    /** 进度条：走完 = 满；产物已就绪时也画满，提示可以取走。 */
    private void drawProgress(GuiGraphicsExtractor extractor, int x, int y) {
        int total = Math.max(1, this.menu.duration());
        int done = Mth.clamp(this.menu.progress(), 0, total);
        boolean ready = done <= 0 && this.menu.getSlot(CastingTableMenu.SLOT_OUTPUT).hasItem();
        if (ready) {
            done = total;
        }
        if (done <= 0) {
            return;
        }
        int inner = BAR_WIDTH - 2;
        int filled = Math.max(1, Math.round(inner * done / (float) total));
        int left = x + BAR_X + 1;
        int top = y + BAR_Y + 1;
        extractor.fill(left, top, left + filled, top + BAR_HEIGHT - 2, XP_GREEN);
        extractor.fill(left, top, left + filled, top + 1, XP_GREEN_LIGHT);
    }

    private void drawPlus(GuiGraphicsExtractor extractor, int cx, int cy) {
        extractor.fill(cx - 3, cy, cx + 4, cy + 1, TEXT_SOFT);
        extractor.fill(cx, cy - 3, cx + 1, cy + 4, TEXT_SOFT);
    }

    private void drawArrow(GuiGraphicsExtractor extractor, int ax, int ay) {
        extractor.fill(ax, ay, ax + 12, ay + 1, TEXT_SOFT);
        for (int i = 0; i < 5; i++) {
            extractor.fill(ax + 11 + i, ay - i, ax + 12 + i, ay + 1 + i, TEXT_SOFT);
        }
    }

    /** 12x12 里的小锁：锁钩 + 锁体 + 锁孔。 */
    private void drawLock(GuiGraphicsExtractor extractor, int cx, int cy) {
        // 锁钩
        extractor.fill(cx + 4, cy + 3, cx + 5, cy + 6, LOCK_COLOR);
        extractor.fill(cx + 7, cy + 3, cx + 8, cy + 6, LOCK_COLOR);
        extractor.fill(cx + 4, cy + 3, cx + 8, cy + 4, LOCK_COLOR);
        // 锁体
        extractor.fill(cx + 3, cy + 6, cx + 9, cy + 10, LOCK_COLOR);
        extractor.fill(cx + 3, cy + 9, cx + 9, cy + 10, 0xFF6A6A6A);
        // 锁孔
        extractor.fill(cx + 5, cy + 7, cx + 7, cy + 9, 0xFF3A3A3A);
    }
}
