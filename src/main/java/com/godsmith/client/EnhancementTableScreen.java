package com.godsmith.client;

import com.godsmith.Godsmith;
import com.godsmith.block.EnhancementTableBlockEntity;
import com.godsmith.menu.EnhancementMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * 强化台界面。
 * <p>
 * 画三样东西：
 * <ul>
 *   <li>槽位下方的小标签（护符 / 装备 / 强化石 / 成品），解决「不知道哪格放什么」；</li>
 *   <li>箭头位置的 5 秒读条；</li>
 *   <li>成品下方的「开始强化」按钮。</li>
 * </ul>
 */
public class EnhancementTableScreen extends AbstractContainerScreen<EnhancementMenu> {
    private static final ResourceLocation TEXTURE =
            Godsmith.id("textures/gui/container/enhancement_table.png");

    /** 按钮：成品槽下方。 */
/** 「开始强化」按钮在界面内的位置与尺寸（相对 leftPos/topPos）。 */
    private static final int BUTTON_X = 121;
    private static final int BUTTON_Y = 58;
    private static final int BUTTON_W = 44;
    private static final int BUTTON_H = 16;

    /** 状态浮现提示画在界面顶部空出的位置（原来放标题下面那一行）。 */
    /** 读条在界面内的位置与尺寸（底图已预留同一块区域）。 */
    private static final int PROGRESS_X = 95;
    private static final int PROGRESS_Y = 34;
    private static final int PROGRESS_W = 27;
    private static final int PROGRESS_H = 8;

    private static final int TOAST_X = 85;
    private static final int TOAST_Y = 17;
    /** 显示 20 tick（正好 1 秒），最后 8 tick 淡出。 */
    private static final int TOAST_TICKS = 20;
    private static final int TOAST_FADE = 8;

    /** 上一次看到的状态序号，用来判断「又结算了一次」。 */
    private int lastStatusSeq = -1;
    private Component toastText;
    private int toastColor = 0xFFFFFF;
    /** 提示消失的绝对 gameTime（tick）。 */
    private long toastEndTick;

/** 客户端创建界面实例（由 ClientSetup 的菜单工厂调用）。 */
    public EnhancementTableScreen(EnhancementMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = this.imageHeight - 94;
        // 打开界面时把「已经发生过的强化结果」当成基线：上次的提示不该在这里重播一遍
        this.lastStatusSeq = this.menu.getStatusSeq();
        this.toastText = null;
        this.toastEndTick = 0L;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderSlotLabels(graphics);
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
/** 画底图、读条、开始按钮，再画每个槽位的小字标签。 */
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);
        this.renderProgressBar(graphics);
        this.renderStartButton(graphics, mouseX, mouseY);
        this.renderStatusText(graphics);
    }

    /** 槽位标签：直接写在槽位下方，比 tooltip 更直观。 */
/** 在每个槽位上方画一行小字，说明这里放什么（护符/装备/强化石/成品）。 */
    private void renderSlotLabels(GuiGraphics graphics) {
        int y = this.topPos + 47;
        label(graphics, "gui.godsmith.slot.charm", 17, y);
        label(graphics, "gui.godsmith.slot.equipment", 44, y);
        label(graphics, "gui.godsmith.slot.stone", 71, y);
        label(graphics, "gui.godsmith.slot.result", 134, y);
    }

    private void label(GuiGraphics graphics, String key, int x, int y) {
        Component text = Component.translatable(key);
        graphics.drawString(this.font, text, this.leftPos + x, y, 0xFF404040, false);
    }

    /** 读条：底图在 (95,34)-(122,42) 预留了一条空带，这里 1:1 填进去。 */
/** 读条画在箭头上，填满表示读条完成、成品已出。 */
    private void renderProgressBar(GuiGraphics graphics) {
        int x = this.leftPos + PROGRESS_X;
        int y = this.topPos + PROGRESS_Y;
        // 只画在底图预留的那条带子里，绝不外扩，避免压到槽位或盖出多余白边
        graphics.fill(x, y, x + PROGRESS_W, y + PROGRESS_H, 0xFF2B2B2B);
        int max = Math.max(1, this.menu.getProgressMax());
        int progress = Math.min(this.menu.getProgress(), max);
        int filled = progress * (PROGRESS_W - 2) / max;
        if (filled > 0) {
            int color = this.menu.isReady() ? 0xFF7FF2F2 : 0xFF4FE0E0;
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + PROGRESS_H - 1, color);
        }
    }

    /** 「开始强化」按钮：可用时绿底，不可用时灰底。 */
/** 画「开始强化」按钮；正在读条时显示「强化中…」并变暗。 */
    private void renderStartButton(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = this.leftPos + BUTTON_X;
        int y = this.topPos + BUTTON_Y;
        boolean active = this.menu.canStart();
        boolean hover = mouseX >= x && mouseX < x + BUTTON_W && mouseY >= y && mouseY < y + BUTTON_H;

        int fill = !active ? 0xFF6E6E6E : (hover ? 0xFF5FA85F : 0xFF4E8B4E);
        graphics.fill(x, y, x + BUTTON_W, y + BUTTON_H, 0xFF2B2B2B);
        graphics.fill(x + 1, y + 1, x + BUTTON_W - 1, y + BUTTON_H - 1, fill);
        graphics.fill(x + 1, y + 1, x + BUTTON_W - 1, y + 2, 0x66FFFFFF);

        Component text = this.menu.isRefining()
                ? Component.translatable("gui.godsmith.refining")
                : Component.translatable("gui.godsmith.start");
        graphics.drawCenteredString(this.font, text, x + BUTTON_W / 2, y + 4,
                active || this.menu.isRefining() ? 0xFFFFFF : 0xBFBFBF);
    }

    /**
     * 把上一次强化的结果做成一闪而过的提示，画在界面顶部（原标题下方那块空白）。
     * 成功=绿色 +n，失败=红色成功率，碎裂=深红，护符=金色；约 1 秒后淡出消失。
     */
    private void renderStatusText(GuiGraphics graphics) {
        // 界面上没有新结果时才让这次提示继续倒计时
        int seq = this.menu.getStatusSeq();
        if (seq != this.lastStatusSeq) {
            this.lastStatusSeq = seq;
            int status = this.menu.getStatus();
            if (status != EnhancementTableBlockEntity.STATUS_NONE) {
                this.toastText = this.buildStatusText(status);
                this.toastColor = this.statusColor(status);
                this.toastEndTick = (this.minecraft.level == null ? 0L
                        : this.minecraft.level.getGameTime()) + TOAST_TICKS;
            }
        }
        long now = this.minecraft.level == null ? 0L : this.minecraft.level.getGameTime();
        long remain = this.toastEndTick - now;
        if (remain <= 0 || this.toastText == null) {
            this.toastText = null;
            return;
        }
        // 最后 8 tick 线性淡出
        int alpha = remain >= TOAST_FADE ? 255 : (int) Math.max(0, 255 * remain / TOAST_FADE);
        int color = (alpha << 24) | (this.toastColor & 0xFFFFFF);
        graphics.drawCenteredString(this.font, this.toastText,
                this.leftPos + TOAST_X, this.topPos + TOAST_Y, color);
    }

    /** 把状态码翻成要显示的那一行字。 */
    private Component buildStatusText(int status) {
        int level = this.menu.getStatusLevel();
        return switch (status) {
            case EnhancementTableBlockEntity.STATUS_SUCCESS ->
                    Component.translatable("gui.godsmith.status.success", level);
            case EnhancementTableBlockEntity.STATUS_FAILED ->
                    Component.translatable("gui.godsmith.status.failed", level);
            case EnhancementTableBlockEntity.STATUS_BROKEN ->
                    Component.translatable("gui.godsmith.status.broken");
            case EnhancementTableBlockEntity.STATUS_CHARM ->
                    Component.translatable("gui.godsmith.status.charm");
            default -> Component.empty();
        };
    }

    /** 成功绿、失败红、碎裂深红、护符金。 */
    private int statusColor(int status) {
        return switch (status) {
            case EnhancementTableBlockEntity.STATUS_SUCCESS -> 0x55FF55;
            case EnhancementTableBlockEntity.STATUS_FAILED -> 0xFF5555;
            case EnhancementTableBlockEntity.STATUS_BROKEN -> 0xAA0000;
            case EnhancementTableBlockEntity.STATUS_CHARM -> 0xD8AE3C;
            default -> 0xFFFFFF;
        };
    }


    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = this.leftPos + BUTTON_X;
        int y = this.topPos + BUTTON_Y;
        if (button == 0 && mouseX >= x && mouseX < x + BUTTON_W && mouseY >= y && mouseY < y + BUTTON_H) {
            // 不在客户端用 canStart() 拦：本地缓存可能还没同步到，直接发按钮包，让服务端判定
            if (this.minecraft != null && this.minecraft.gameMode != null) {
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId,
                        EnhancementMenu.BUTTON_START);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
