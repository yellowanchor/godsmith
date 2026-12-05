package com.godsmith.client;

import com.godsmith.block.EnhancementTableBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.godsmith.Godsmith;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.LightTexture;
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
    private static final boolean DEBUG = Boolean.parseBoolean(System.getProperty("godsmith.debugTable", "false"));

    private final ItemRenderer itemRenderer;

    public EnhancementTableRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(EnhancementTableBlockEntity table, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        long time = table.getLevel() == null ? 0L : table.getLevel().getGameTime();
        // 不自转、不浮动：躺放就是稳稳贴在台面上（之前上下浮动是敲击弹跳引起的）
        float bounce = 0.0F;

        ItemStack equipment = table.getItem(EnhancementTableBlockEntity.SLOT_EQUIPMENT);
        ItemStack stone = table.getItem(EnhancementTableBlockEntity.SLOT_STONE);
        ItemStack charm = table.getItem(EnhancementTableBlockEntity.SLOT_CHARM);

        // 全部「躺放」在台面上：绕 X 轴转 90° 让模型贴平，再给一点偏航让轮廓好看
        if (!equipment.isEmpty()) {
            renderItem(equipment, pose, buffer, packedLight, packedOverlay,
                    0.5F, 0.55F + bounce, 0.52F, 0.8F, -90.0F, -20.0F);
        }
        if (!stone.isEmpty()) {
            int count = Math.min(stone.getCount(), 4);
            for (int i = 0; i < count; i++) {
                float dx = count == 1 ? 0.0F : (i - (count - 1) / 2.0F) * 0.14F;
                float dz = count == 1 ? 0.0F : ((i % 2 == 0) ? -0.05F : 0.06F);
                renderItem(stone, pose, buffer, packedLight, packedOverlay,
                        0.30F + dx, 0.53F + i * 0.012F, 0.34F + dz, 0.42F, -90.0F, 15.0F + i * 35.0F);
            }
        }
        if (!charm.isEmpty()) {
            renderItem(charm, pose, buffer, packedLight, packedOverlay,
                    0.70F, 0.53F, 0.34F, 0.42F, -90.0F, -15.0F);
        }

        if (DEBUG && !equipment.isEmpty() && time % 40 == 0) {
            Godsmith.LOGGER.info("[table] 渲染 装备={} 石头={} 护符={}", equipment, stone, charm);
        }
    }

    private void renderItem(ItemStack stack, PoseStack pose, MultiBufferSource buffer,
                            int packedLight, int packedOverlay,
                            float x, float y, float z, float scale, float pitchDeg, float yawDeg) {
        if (stack.isEmpty()) {
            return;
        }
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
        pose.mulPose(Axis.XP.rotationDegrees(pitchDeg));
        pose.scale(scale, scale, scale);
        // 用全亮光照渲染：台面上的物品如果跟随方块光照，在暗处会黑成一团，看不出材质
        this.itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, packedOverlay,
                pose, buffer, Minecraft.getInstance().level, 0);
        pose.popPose();
    }
}
