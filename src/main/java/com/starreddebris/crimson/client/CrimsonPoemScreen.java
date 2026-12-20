package com.starreddebris.crimson.client;

import com.starreddebris.crimson.CrimsonDimension;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 终末之诗风格剧情屏幕：文本自下而上连续滚动（不再分页硬切）。
 *
 * <p>滚动速度用 {@link CrimsonDimension#POEM_SCROLL_SPEED}（像素/秒），
 * Y 偏移按 {@code (now - openedAt) / 1000.0 * SPEED} 连续计算；滚完后在底部提示 Esc 关闭。</p>
 */
public class CrimsonPoemScreen extends Screen {
    private static final int LINE_HEIGHT = 12;
    private static final int TEXT_COLOR = 0xFFE8E8E8;
    private static final int TITLE_COLOR = 0xFFFFCC66;
    private static final int HINT_COLOR = 0xFF9A9A9A;
    private static final int BACKGROUND = 0xE0000000;
    private static final int MAX_CHARS_PER_LINE = 36;
    private static final int LEFT = 30;

    private final long openedAt = System.currentTimeMillis();
    private final List<String> lines = new ArrayList<>();

    public CrimsonPoemScreen(Component title) {
        super(title);
    }

    /** 由客户端事件 / 网络层调用。 */
    public static void open() {
        Minecraft.getInstance().gui.setScreen(
                new CrimsonPoemScreen(Component.translatable("gui.starreddebris.poem.title")));
    }

    /** 全屏黑底。 */
    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fill(0, 0, this.width, this.height, BACKGROUND);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
        if (this.lines.isEmpty()) {
            this.buildLines();
        }
        Component title = Component.translatable("gui.starreddebris.poem.title");
        extractor.text(this.font, title, (this.width - this.font.width(title.getString())) / 2,
                16, TITLE_COLOR, true);

        // 连续滚动：时间 → Y 偏移（自下而上）
        long elapsedMs = System.currentTimeMillis() - this.openedAt;
        double scrolled = (elapsedMs / 1000.0D) * CrimsonDimension.POEM_SCROLL_SPEED;
        double startY = this.height + 8.0D - scrolled;
        int y = (int) Math.round(startY);
        for (String line : this.lines) {
            if (y > -LINE_HEIGHT && y < this.height) {
                extractor.text(this.font, Component.literal(line), LEFT, y, TEXT_COLOR, false);
            }
            y += LINE_HEIGHT;
        }
        // 滚完提示关闭
        if (scrolled > this.lines.size() * LINE_HEIGHT + this.height) {
            Component hint = Component.translatable("gui.starreddebris.poem.close");
            extractor.text(this.font, hint, (this.width - this.font.width(hint.getString())) / 2,
                    this.height - 24, HINT_COLOR, false);
        }
    }

    /** 逐字文本（PLAN §15）→ 按字符数硬换行 + 段间空行。 */
    private void buildLines() {
        String playerName = Minecraft.getInstance().player == null
                ? ""
                : Minecraft.getInstance().player.getName().getString();
        List<String> paragraphs = new ArrayList<>();
        paragraphs.add(Component.translatable("starreddebris.poem.1", playerName).getString());
        for (int i = 2; i <= 7; i++) {
            paragraphs.add(Component.translatable("starreddebris.poem." + i).getString());
        }
        for (String text : paragraphs) {
            for (int start = 0; start < text.length(); start += MAX_CHARS_PER_LINE) {
                this.lines.add(text.substring(start, Math.min(text.length(), start + MAX_CHARS_PER_LINE)));
            }
            this.lines.add("");
        }
    }

    /** 不计入暂停（单人模式不锁死）。 */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
