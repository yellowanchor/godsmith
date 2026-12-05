package com.godsmith.client;

import com.godsmith.block.EnhancementTableBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.godsmith.Godsmith;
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
    /** 排查渲染问题用：打开后每 2 秒打一行日志。 */
    private static final boolean DEBUG = Boolean.parseBoolean(System.getProperty("godsmith.debugTable", "true"));

    private final ItemRenderer itemRenderer;

    public EnhancementTableRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(EnhancementTableBlockEntity table, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        long time = table.getLevel() == null ? 0L : table.getLevel().getGameTime() + (long) partialTick;
        int hits = table.getHits();
        // 刚敲过的一帧抬高一点点，制造「被砸了一下」的弹跳
        float bounce = hits > 0 ? Mth.sin(time * 0.9F) * 0.02F : 0.0F;
        float spin = time * 0.8F;

        ItemStack equipment = table.getItem(EnhancementTableBlockEntity.SLOT_EQUIPMENT);
        ItemStack stone = table.getItem(EnhancementTableBlockEntity.SLOT_STONE);
        ItemStack charm = table.getItem(EnhancementTableBlockEntity.SLOT_CHARM);

        if (!equipment.isEmpty()) {
            renderItem(equipment, pose, buffer, packedLight, packedOverlay,
                    0.5F, 1.16F + bounce, 0.5F, 0.75F, spin);
        }
        if (!stone.isEmpty()) {
            // 强化石堆叠：一颗居中，多颗往两侧散开，看起来像一小堆
            int count = Math.min(stone.getCount(), 4);
            for (int i = 0; i < count; i++) {
                float dx = count == 1 ? 0.0F : (i - (count - 1) / 2.0F) * 0.13F;
                renderItem(stone, pose, buffer, packedLight, packedOverlay,
                        0.32F + dx, 1.04F + i * 0.015F, 0.34F, 0.4F, spin * 1.5F + i * 20.0F);
            }
        }
        if (!charm.isEmpty()) {
            renderItem(charm, pose, buffer, packedLight, packedOverlay,
                    0.68F, 1.04F, 0.34F, 0.4F, -spin);
        }

        if (DEBUG && !equipment.isEmpty() && time % 40 == 0) {
            Godsmith.LOGGER.info("[table] 渲染 装备={} 石头={} 护符={}", equipment, stone, charm);
        }
    }

    private void renderItem(ItemStack stack, PoseStack pose, MultiBufferSource buffer,
                            int packedLight, int packedOverlay,
                            float x, float y, float z, float scale, float yawDeg) {
        if (stack.isEmpty()) {
            return;
        }
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
        pose.scale(scale, scale, scale);
        this.itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                pose, buffer, Minecraft.getInstance().level, 0);
        pose.popPose();
    }
}
