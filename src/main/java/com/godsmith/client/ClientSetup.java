package com.godsmith.client;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModBlockEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** 客户端专用注册：方块实体渲染器。 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    /*
     * 【类说明】客户端注册入口。
     * 强化台已经改成纯交互（没有 GUI），所以这里不再注册界面，
     * 只把「方块实体 → 渲染器」接上，让放进去的装备、强化石和护符能悬浮显示出来。
     * 注意 value = Dist.CLIENT：这个类在专用服务端根本不会被加载。
     */

    /**
     * 第三人称锤打：在「即将渲染玩家模型」时改写右臂角度。
     * <p>
     * 比 Mixin 注入 {@code HumanoidModel#setupAnim} 更可靠：渲染器在 setupAnim 之后还会按装备/姿势
     * 再调一次手臂，事件发生在这些之后，改完立刻渲染，不会被覆盖。
     */
    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.player.Player player)) {
            return;
        }
        if (!HammerSwing.isSwinging(player)) {
            return;
        }
        float progress = HammerSwing.strikeProgress(player);
        var model = event.getRenderer().getModel();
        float swing = Math.min(progress, 1.0F);
        model.rightArm.xRot = swing * 1.55F;
        model.rightArm.yRot = -0.18F + swing * 0.25F;
        model.rightArm.zRot = -0.08F;
        model.body.xRot = Math.max(0.0F, swing) * 0.22F;
        model.head.xRot += Math.max(0.0F, swing) * 0.12F;
    }

    /** 每个客户端刻推进一次锤打动画状态机。 */
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        HammerSwing.tick();

        // 锻造师面板：默认 G 键，开/关都靠它。
        // 用边沿触发（isDown && !wasDown），并且**不能在界面打开时直接 return**，
        // 否则第一次打开后 G 就再也进不来，变成「只能开不能关」。
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) {
            wasGDown = false;
            return;
        }
        boolean down = com.mojang.blaze3d.platform.InputConstants.isKeyDown(
                mc.getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_KEY_G);
        boolean pressed = down && !wasGDown;
        wasGDown = down;
        if (!pressed) {
            return;
        }
        if (mc.screen instanceof SmithScreen) {
            mc.setScreen(null);       // 再按一次 G：关闭面板
        } else if (mc.screen == null) {
            mc.setScreen(new SmithScreen());  // 只有没开别的界面时才打开，避免顶掉箱子/聊天
        }
    }

    /** G 键上一刻是否按下（边沿触发用）。 */
    private static boolean wasGDown;

    /**
     * 第一人称锤打：在 RenderHandEvent 里改手中物品的姿势。
     * 负进度=举锤（手往上抬）、正进度=砸下（手往下压），和第三人称的手臂角度用同一条曲线。
     */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (!HammerSwing.isSwinging(mc.player)) {
            return;
        }
        float progress = HammerSwing.strikeProgress(mc.player);
        var pose = event.getPoseStack();
        pose.translate(0.0F, progress * 0.18F, progress * 0.10F);
        pose.mulPose(Axis.XP.rotation(progress * 1.25F));
        pose.mulPose(Axis.ZP.rotation(-progress * 0.18F));
    }

    /** 材料熔炉界面：菜单类型 → Screen。 */
    @SubscribeEvent
    public static void onRegisterScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(com.godsmith.registry.ModMenus.MATERIAL_FURNACE.get(), MaterialFurnaceScreen::new);
        Godsmith.LOGGER.info("[client] 材料熔炉界面已注册");
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.ENHANCEMENT_TABLE.get(), EnhancementTableRenderer::new);
        Godsmith.LOGGER.info("[client] 强化台渲染器已注册");
    }

    /**
     * 流体外观：真火熔岩自己一套贴图，不用原版岩浆那套。
     * <p>
     * NeoForge 的流体外观是「按 FluidType 注册的客户端扩展」，不是写在 FluidType 里的字段
     * —— 这样 FluidType 才能在服务端安全存在（服务端不能加载 TextureAtlasSprite 相关类）。
     * <p>
     * 两张贴图都是 8 帧动画，各自带 .mcmeta；tint 给纯白就用贴图原色，不给会有默认染色。
     */
    @SubscribeEvent
    public static void onRegisterClientExtensions(
            net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions() {
            private static final net.minecraft.resources.ResourceLocation STILL =
                    Godsmith.id("block/true_fire_lava_still");
            private static final net.minecraft.resources.ResourceLocation FLOWING =
                    Godsmith.id("block/true_fire_lava_flow");

            @Override
            public net.minecraft.resources.ResourceLocation getStillTexture() {
                return STILL;
            }

            @Override
            public net.minecraft.resources.ResourceLocation getFlowingTexture() {
                return FLOWING;
            }

            @Override
            public int getTintColor() {
                // 纯白 = 不染色，直接显示贴图原色（熔岩橙）
                return 0xFFFFFFFF;
            }

            @Override
            public org.joml.Vector3f modifyFogColor(
                    net.minecraft.client.Camera camera,
                    float partialTick,
                    net.minecraft.client.multiplayer.ClientLevel level,
                    int renderDistance,
                    float darkenWorldAmount,
                    org.joml.Vector3f fluidFogColor) {
                // 雾用暗橙，跳进去满屏橙色（1.21.1 的签名是 Vector3f，不是 int）
                return new org.joml.Vector3f(0.69F, 0.23F, 0.0F);
            }
        }, com.godsmith.registry.ModFluids.TRUE_FIRE_LAVA_TYPE);
        Godsmith.LOGGER.info("[client] 真火熔岩流体外观已注册");
    }
}
