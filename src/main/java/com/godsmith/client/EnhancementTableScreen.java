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
    private static final int BUTTON_X = 124;
    private static final int BUTTON_Y = 58;
    private static final int BUTTON_W = 44;
    private static final int BUTTON_H = 16;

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

    /** 读条画在箭头位置（95,32 起，27x8），正好盖住原版箭头。 */
/** 读条画在箭头上，填满表示读条完成、成品已出。 */
    private void renderProgressBar(GuiGraphics graphics) {
        int x = this.leftPos + 95;
        int y = this.topPos + 32;
        int width = 27;
        int height = 8;
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xFF373737);
        graphics.fill(x, y, x + width, y + height, 0xFF2B2B2B);
        int filled = this.menu.getProgress() * width / Math.max(1, this.menu.getProgressMax());
        if (filled > 0) {
            graphics.fill(x, y, x + filled, y + height, 0xFF4FE0E0);
        }
        if (this.menu.isReady()) {
            graphics.fill(x, y, x + width, y + 1, 0xFFFFFFFF);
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
     * 把上一次强化的结果直接写在按钮下方，不用再去聊天栏找提示。
     * 成功=绿色 +n，失败=红色成功率，碎裂=深红，护符=金色。
     */
    private void renderStatusText(GuiGraphics graphics) {
        int status = this.menu.getStatus();
        if (status == EnhancementTableBlockEntity.STATUS_NONE) {
            return;
        }
        int level = this.menu.getStatusLevel();
        Component text;
        int color;
        switch (status) {
            case EnhancementTableBlockEntity.STATUS_SUCCESS -> {
                text = Component.translatable("gui.godsmith.status.success", level);
                color = 0xFF55FF55;
            }
            case EnhancementTableBlockEntity.STATUS_FAILED -> {
                text = Component.translatable("gui.godsmith.status.failed", level);
                color = 0xFFFF5555;
            }
            case EnhancementTableBlockEntity.STATUS_BROKEN -> {
                text = Component.translatable("gui.godsmith.status.broken");
                color = 0xFFAA0000;
            }
            case EnhancementTableBlockEntity.STATUS_CHARM -> {
                text = Component.translatable("gui.godsmith.status.charm");
                color = 0xFFD8AE3C;
            }
            default -> {
                return;
            }
        }
        graphics.drawCenteredString(this.font, text, this.leftPos + 88, this.topPos + 78, color);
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
