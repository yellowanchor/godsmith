package com.godsmith.test;

import com.godsmith.Godsmith;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 模块：开发自检 —— 动画贴图是否真的被客户端当成动画加载。
 * <p>
 * 为什么需要它：动画贴图（PNG 竖排多帧 + 同名 .mcmeta）如果不生效，
 * 客户端不会报错，只是安静地显示第一帧 —— 看起来就像「贴图没做动画」。
 * 这里直接从图集里取 sprite，打印帧数与尺寸，比肉眼盯着物品栏颜色变化可靠。
 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class AnimatedTextureProbe {
    private static final String[] ITEM_TARGETS = {
            "starmetal_ingot", "orichalcum_ingot", "primordial_metal", "true_fire_shard",
    };
    /** 方块贴图同理：真火岩浆块是 8 帧的忽明忽暗，靠这张表确认它真的在烧。 */
    private static final String[] BLOCK_TARGETS = {
            "truefire_magma_block",
    };
    private static boolean done;
    private static int ticks;

    private AnimatedTextureProbe() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        // 这个探针以前只判 done，导致每次启动都刷 5 行「[动画贴图] …」
        // ——用户看到的「一进游戏就自动跑自检」就是它。门控必须和其他自检一致。
        if (!TestMode.isAutoSelfTest()) {
            return;
        }
        if (done) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ticks++;
        if (minecraft.player == null || minecraft.level == null || ticks < 120) {
            return;
        }
        done = true;
        for (String name : ITEM_TARGETS) {
            check(minecraft, name, Godsmith.id("item/" + name));
        }
        for (String name : BLOCK_TARGETS) {
            check(minecraft, name, Godsmith.id("block/" + name));
        }
    }

    private static void check(Minecraft minecraft, String name, ResourceLocation id) {
        {
            try {
                // 1.21.1 这里拿到的不是 TextureAtlas 对象，而是一个「按 id 取 sprite」的函数
                java.util.function.Function<ResourceLocation, TextureAtlasSprite> atlas =
                        minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
                TextureAtlasSprite sprite = atlas.apply(id);
                var contents = sprite.contents();
                // 有 .mcmeta 动画时唯一帧数 = 帧数（16）；静态贴图恒为 1
                long frames = contents.getUniqueFrames().count();
                Godsmith.LOGGER.info("[动画贴图] {} 帧尺寸={}x{} 帧数={} 动画={}",
                        name, contents.width(), contents.height(), frames, frames > 1);
            } catch (Exception exception) {
                Godsmith.LOGGER.warn("[动画贴图] {} 读取失败：{}", name, exception.toString());
            }
        }
    }
}
