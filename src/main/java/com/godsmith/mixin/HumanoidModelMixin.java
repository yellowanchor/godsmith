package com.godsmith.mixin;

import com.godsmith.client.HammerSwing;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第三人称锤打动画：在玩家模型算完姿势后，直接改写右臂的角度。
 * <p>
 * 为什么用 Mixin 而不是重写渲染器：手臂骨骼的姿势由 {@code HumanoidModel#setupAnim} 一次性算好，
 * 想插入自定义动作只能在它末尾改 {@code rightArm} 的旋转，否则要么整只模型重画、要么和原版挥手打架。
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {

    static {
        com.godsmith.Godsmith.LOGGER.info("[mixin] HumanoidModelMixin 已应用");
    }

    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void godsmith$hammerSwing(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                      float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof Player)) {
            return;
        }
        float progress = HammerSwing.strikeProgress(entity);
        if (progress < -0.5F) {
            return; // -1 表示当前没有在锤打
        }

        HumanoidModel<?> self = (HumanoidModel<?>) (Object) this;
        // progress: 负值=举锤、正值=砸下；乘系数得到手臂俯仰角，落锤一侧夹住防止手臂甩到背后
        float swing = Math.min(progress, 1.0F);
        self.rightArm.xRot = swing * 1.55F;
        self.rightArm.yRot = -0.18F + progress * 0.25F;
        self.rightArm.zRot = -0.08F;
        // 上半身跟着轻微前倾，砸下去时更用力
        self.body.xRot = Math.max(0.0F, swing) * 0.22F;
        self.head.xRot += Math.max(0.0F, swing) * 0.12F;
    }
}
