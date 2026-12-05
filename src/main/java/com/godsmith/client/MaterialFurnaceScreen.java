package com.godsmith.client;

import com.godsmith.menu.MaterialFurnaceMenu;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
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

    private Button modeButton;

    public MaterialFurnaceScreen(MaterialFurnaceMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = IMAGE_WIDTH;
        this.imageHeight = IMAGE_HEIGHT;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        // 模式按钮：面板底部左侧（玩家背包上方那条空白带），点一下切换熔炼/回炉
        this.modeButton = Button.builder(modeLabel(this.menu.getMode()), button ->
                        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, 0))
                .bounds(this.leftPos + 8, this.topPos + 66, 60, 14)
                .build();
        this.addRenderableWidget(this.modeButton);
    }

    private static Component modeLabel(int mode) {
        return Component.translatable(mode == 1 ? "gui.godsmith.furnace.mode.refine"
                                                : "gui.godsmith.furnace.mode.melt");
    }

    /** 箭头遮罩 sprite：箭头内部透明、外部是面板底色，盖在熔岩动画上就得到「箭头里的熔岩」。 */
    private static final int LAVA_MASK_U = 79;
    private static final int LAVA_MASK_V = 190;
    /** 原版熔岩的静态帧（它本身是动画图集 sprite，会自己动）。 */
    private static final ResourceLocation LAVA_SPRITE =
            ResourceLocation.withDefaultNamespace("block/lava_still");
    /** 进度条：槽画在底图 (79,182)、填充画在底图 (79,186)，界面上落在箭头正下方。 */
    private static final int BAR_X = 79;
    private static final int BAR_Y = 56;
    private static final int BAR_W = 24;
    private static final int BAR_H = 3;
    private static final int BAR_TRACK_V = 182;
    private static final int BAR_FILL_V = 186;

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, this.leftPos, this.topPos, 0, 0, IMAGE_WIDTH, IMAGE_HEIGHT);

        // 箭头只表达「有没有燃料源」这一件事：接上了就整支画岩浆，没接上留底图里的空箭头。
        // （旧版按进度裁剪橙色箭头，会在箭头前端留出一截反向小箭头，已经被去掉）
        if (this.menu.getFueled()) {
            // 直接借原版熔岩图集 sprite：它带 16 帧动画，玩家看到的是「真的在流动的岩浆」
            TextureAtlasSprite lava = this.minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(LAVA_SPRITE);
            graphics.blit(this.leftPos + ARROW_X, this.topPos + ARROW_Y, 0, ARROW_W, ARROW_H, lava);
            // 再把箭头形状的遮罩盖上去，把箭头外的熔岩遮掉
            graphics.blit(TEXTURE, this.leftPos + ARROW_X, this.topPos + ARROW_Y,
                    LAVA_MASK_U, LAVA_MASK_V, ARROW_W, ARROW_H);
        }

        // 进度改用箭头下方的细条，避免和「燃料源已就位」抢同一个视觉位置
        int total = this.menu.getTotalTicks();
        int progress = Math.min(total, this.menu.getProgress());
        int filled = total <= 0 ? 0 : Math.round((float) progress / total * BAR_W);
        graphics.blit(TEXTURE, this.leftPos + BAR_X, this.topPos + BAR_Y, BAR_X, BAR_TRACK_V, BAR_W, BAR_H);
        if (filled > 0) {
            graphics.blit(TEXTURE, this.leftPos + BAR_X, this.topPos + BAR_Y, BAR_X, BAR_FILL_V, filled, 2);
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
    protected void containerTick() {
        super.containerTick();
        // 服务端可能被别人切了模式：标签每刻跟一次（成本可忽略，只是一个字符串比较）
        if (this.modeButton != null) {
            Component label = modeLabel(this.menu.getMode());
            if (!label.equals(this.modeButton.getMessage())) {
                this.modeButton.setMessage(label);
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
