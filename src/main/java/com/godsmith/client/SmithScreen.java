package com.godsmith.client;

import com.godsmith.network.SmithStatsPayload;
import com.godsmith.smith.SmithRank;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 锻造师面板（默认按 G 打开）。
 * <p>
 * 纯展示界面，没有容器/槽位，所以不需要 Menu + MenuType：
 * 打开时向服务端要一次数据（{@link com.godsmith.network.SmithStatsRequestPayload}），
 * 服务端回 {@link SmithStatsPayload}，这里只负责画。
 * <p>
 * 之所以做成 Screen 而不是 HUD 覆盖层：需要鼠标点击关闭、需要 ESC 退出，
 * Screen 自带这些交互，比自己处理键盘事件省事。
 */
public class SmithScreen extends Screen {
    private static SmithScreen openScreen;

    private int equipmentForged;
    private int materialForged;
    private int enhanceTotal;
    private int enhanceSuccess;
    private int enhanceFail;
    private int exp;
    /** 是否已经发过锻造锤（一生一把）。 */
    private boolean hammerGranted;

    /** 面板尺寸：宽 220、高 150，居中显示。 */
    private static final int PANEL_W = 220;
    private static final int PANEL_H = 150;

    public SmithScreen() {
        super(Component.translatable("gui.godsmith.smith.title"));
        openScreen = this;
        // 打开即请求：先显示 0，收到包后自动刷新
        PacketDistributor.sendToServer(new com.godsmith.network.SmithStatsRequestPayload());
    }

    /** 收到服务端数据：如果面板还开着就刷新。 */
    public static void receive(SmithStatsPayload payload) {
        if (openScreen == null) {
            return;
        }
        int[] v = payload.values();
        if (v.length < 7) {
            return;
        }
        openScreen.equipmentForged = v[0];
        openScreen.materialForged = v[1];
        openScreen.enhanceTotal = v[2];
        openScreen.enhanceSuccess = v[3];
        openScreen.enhanceFail = v[4];
        openScreen.exp = v[5];
        openScreen.hammerGranted = v[6] != 0;
    }

    @Override
    public void removed() {
        super.removed();
        if (openScreen == this) {
            openScreen = null;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);

        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        // 背板：深色半透明 + 一圈金边，和原版 GUI 的观感一致
        graphics.fill(left - 1, top - 1, left + PANEL_W + 1, top + PANEL_H + 1, 0xFFD8AE3C);
        graphics.fill(left, top, left + PANEL_W, top + PANEL_H, 0xE6202028);

        // 等级由经验直接推导：服务端只发经验，避免两端各存一份等级而不同步
        SmithRank rank = SmithRank.rankFor(this.exp);
        int nextThreshold = rank.nextThreshold();
        int progress = rank.levelProgress(this.exp);

        graphics.drawCenteredString(this.font, this.title, left + PANEL_W / 2, top + 8, 0xFFFFFFFF);

        // 等级行（带颜色，和物品名染色保持一致的观感）
        graphics.drawString(this.font,
                Component.translatable("gui.godsmith.smith.rank", rank.displayName()),
                left + 12, top + 26, 0xFFFFD75E);

        // 等级加成：让玩家一眼看到「练级有什么用」
        graphics.drawString(this.font,
                Component.translatable("gui.godsmith.smith.bonus",
                        rank.enhanceBonus(), rank.affixBonus(), rank.forgeBonus()),
                left + 12, top + 14, 0xFF8FD0FF);

        // 经验条：底槽 + 进度 + 数字
        int barX = left + 12;
        int barY = top + 40;
        int barW = PANEL_W - 24;
        graphics.fill(barX, barY, barX + barW, barY + 6, 0xFF3A3A44);
        int filled = Math.min(barW, (int) ((long) barW * progress / rank.levelSpan()));
        graphics.fill(barX, barY, barX + filled, barY + 6, 0xFF4FE0E0);
        graphics.drawString(this.font,
                Component.translatable("gui.godsmith.smith.exp", this.exp, nextThreshold),
                barX, barY + 9, 0xFFB0B0BC);

        int y = top + 58;
        y = line(graphics, left, y, "gui.godsmith.smith.equipment_forged", this.equipmentForged);
        y = line(graphics, left, y, "gui.godsmith.smith.material_forged", this.materialForged);
        y = line(graphics, left, y, "gui.godsmith.smith.enhance_total", this.enhanceTotal);
        y = line(graphics, left, y, "gui.godsmith.smith.enhance_success", this.enhanceSuccess);
        y = line(graphics, left, y, "gui.godsmith.smith.enhance_fail", this.enhanceFail);

        graphics.drawCenteredString(this.font,
                Component.translatable("gui.godsmith.smith.hint"),
                left + PANEL_W / 2, top + PANEL_H - 14, 0xFF808090);
    }

    /** 画一行「标签：数值」，返回下一行的 y。 */
    private int line(GuiGraphics graphics, int left, int y, String key, int value) {
        graphics.drawString(this.font, Component.translatable(key), left + 12, y, 0xFFC8C8D4);
        String text = String.valueOf(value);
        graphics.drawString(this.font, text,
                left + PANEL_W - 12 - this.font.width(text), y, 0xFFFFFFFF);
        return y + 14;
    }

    /** 供按键钩子调用：已经在面板里就不重复打开。 */
    public static boolean isOpen() {
        return Minecraft.getInstance().screen instanceof SmithScreen;
    }
}
