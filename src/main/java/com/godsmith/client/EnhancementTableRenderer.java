package com.godsmith.client;

import com.godsmith.block.EnhancementTableBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 强化台的方块实体渲染：把放进格子里的东西「悬浮」在台面上，玩家一眼能看出放了什么。
 * <p>
 * 装备悬在正中并缓慢自转，强化石在它左后方小一点，护符在右后方。
 * 锤击时（{@link EnhancementTableBlockEntity#getHits()} 变化）轻微上下抖动，配合音效做出敲击感。
 */
public class EnhancementTableRenderer implements BlockEntityRenderer<EnhancementTableBlockEntity> {
    private final ItemRenderer itemRenderer;

    public EnhancementTableRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(EnhancementTableBlockEntity table, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        int hits = table.getHits();
        // 刚敲过的一帧抬高一点点，制造「被砸了一下」的弹跳
        float bounce = hits > 0 ? Mth.sin((table.getLevel() == null ? 0 : table.getLevel().getGameTime() + partialTick) * 0.9F) * 0.02F : 0.0F;

        renderItem(table.getItem(EnhancementTableBlockEntity.SLOT_EQUIPMENT),
                pose, buffer, packedLight, packedOverlay, 0.5F, 1.12F + bounce, 0.5F, 0.85F, 0.0F);

        renderItem(table.getItem(EnhancementTableBlockEntity.SLOT_STONE),
                pose, buffer, packedLight, packedOverlay, 0.30F, 1.03F, 0.36F, 0.45F, 35.0F);

        renderItem(table.getItem(EnhancementTableBlockEntity.SLOT_CHARM),
                pose, buffer, packedLight, packedOverlay, 0.70F, 1.03F, 0.36F, 0.45F, -35.0F);
    }

    private void renderItem(ItemStack stack, PoseStack pose, MultiBufferSource buffer,
                            int packedLight, int packedOverlay,
                            float x, float y, float z, float scale, float yaw) {
        if (stack.isEmpty()) {
            return;
        }
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(yaw + (yaw == 0.0F ? 25.0F : 0.0F)));
        pose.scale(scale, scale, scale);
        this.itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                pose, buffer, Minecraft.getInstance().level, 0);
        pose.popPose();
    }
}
