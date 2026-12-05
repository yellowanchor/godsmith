package com.godsmith.client;

import com.godsmith.menu.MaterialFurnaceMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * 模块：界面 —— 材料熔炉 GUI。
 * <p>
 * 贴图按原版约定画在 **256×256** 画布上、面板只占左上 176×166：
 * {@code blit(texture, x, y, 0, 0, 176, 166)} 这个七参重载内部是按 256 换算 UV 的，
 * 如果 PNG 真是 176×166，整张图会被按 256 采样 —— 表现就是「背景整体错位」。
 */
public class MaterialFurnaceScreen extends AbstractContainerScreen<MaterialFurnaceMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("godsmith", "textures/gui/container/material_furnace.png");
    private static final int IMAGE_WIDTH = 176;
    private static final int IMAGE_HEIGHT = 166;

    /** 进度箭头在贴图里的位置与尺寸。 */
    private static final int ARROW_X = 79;
    private static final int ARROW_Y = 37;
    private static final int ARROW_W = 24;
    private static final int ARROW_H = 16;

    public MaterialFurnaceScreen(MaterialFurnaceMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = IMAGE_WIDTH;
        this.imageHeight = IMAGE_HEIGHT;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, this.leftPos, this.topPos, 0, 0, IMAGE_WIDTH, IMAGE_HEIGHT);

        // 进度箭头：底图是空槽，按进度从左往右盖一层橙色
        int total = this.menu.getTotalTicks();
        int progress = Math.min(total, this.menu.getProgress());
        int filled = total <= 0 ? 0 : (int) ((float) progress / total * ARROW_W);
        if (filled > 0) {
            graphics.blit(TEXTURE, this.leftPos + ARROW_X, this.topPos + ARROW_Y, ARROW_X, 166, filled, ARROW_H);
        }

        // 成型等级标在标题右边（0 表示没成型，界面本来也打不开）
        int tier = this.menu.getTier();
        if (tier > 0) {
            String label = "Lv." + tier;
            graphics.drawString(this.font, label,
                    this.leftPos + IMAGE_WIDTH - 12 - this.font.width(label), this.topPos + 6, 0x8B8B8B);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
