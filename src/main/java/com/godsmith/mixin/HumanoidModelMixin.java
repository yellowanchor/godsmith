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

    /** 诊断日志节流（临时，动画确认后删）。 */
    private static long DIAG_LAST_MS;

    static {
        com.godsmith.Godsmith.LOGGER.info("[mixin] HumanoidModelMixin 已应用");
    }

    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void godsmith$hammerSwing(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                      float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof Player)) {
            return;
        }
        if (!HammerSwing.isSwinging(entity)) {
            return;
        }
        float progress = HammerSwing.strikeProgress(entity);

        HumanoidModel<?> self = (HumanoidModel<?>) (Object) this;
        // 只改右臂：负 progress=抬锤（手臂向后上方翻起），正 progress=落锤（砸向台面）。
        // 不动 body/head——之前让躯干前倾，玩家会看到「半边身子也在动」。
        // 注意方向：xRot 为正 = 手臂向后上方翻起（举到肩后），为负 = 向前下方砸。
        // 之前写成负值抬锤，手臂是往前抬的，从背后看几乎看不到动作。
        float swing = Math.max(-1.0F, Math.min(progress, 1.0F));
        // 原版语义（HumanoidModel 的 BOW_AND_ARROW / SPEAR 姿态可佐证）：
        //   xRot = -π/2 手臂水平朝前，越负越往上抬（-2.3 约等于举过头顶），
        //   0 是自然下垂。所以「抬锤」要给更负的值、「落锤」收回到 -0.55 左右。
        // swing = -0.9（举到最高）→ xRot = -2.30；swing = +1.0（砸到最低）→ xRot = -0.55。
        self.rightArm.xRot = -1.47F + swing * 0.92F;
        self.rightArm.yRot = -0.12F - swing * 0.10F;
        self.rightArm.zRot = -0.18F + swing * 0.12F;

        // 临时诊断：每 4 帧打一条，确认注入真的改到了手臂角度
        long now = System.currentTimeMillis();
        if (now - DIAG_LAST_MS > 400L) {
            DIAG_LAST_MS = now;
            com.godsmith.Godsmith.LOGGER.info("[mixin-pose] progress={} xRot={}",
                    String.format("%.2f", progress), String.format("%.2f", self.rightArm.xRot));
        }
    }
}
