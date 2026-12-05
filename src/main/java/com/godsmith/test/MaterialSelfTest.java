package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * 模块：开发自检 —— 12 种材料物品与炼制配方是否真的进游戏了。
 * <p>
 * 为什么要写：材料走的是「脚本生成 JSON + Java 注册物品」两条独立路径，
 * 任一侧漏了都不会有编译错误，只会在游戏里表现为「配方里有、物品不存在」或反过来。
 * 这里在服务端启动时把两边都数一遍，并对每个配方做一次 `byKey` 查表。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class MaterialSelfTest {
    private MaterialSelfTest() {
    }

    private static final String[] MATERIALS = {
            "iron_billet", "copper_billet", "tin_ingot", "bronze_ingot", "steel_ingot",
            "refined_iron_ingot", "obsidian_ingot", "mithril_ingot", "netherite_billet",
            "starmetal_ingot", "orichalcum_ingot", "primordial_metal",
    };

    /** 有配方的材料（原初金属与锡锭按设计没有工作台配方）。 */
    private static final String[] WITH_RECIPE = {
            "iron_billet", "copper_billet", "bronze_ingot", "steel_ingot", "refined_iron_ingot",
            "obsidian_ingot", "mithril_ingot", "netherite_billet", "starmetal_ingot", "orichalcum_ingot",
    };

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!TestMode.isAutoSelfTest()) {
            return;
        }

        int registered = 0;
        for (String id : MATERIALS) {
            ResourceLocation key = Godsmith.id(id);
            if (BuiltInRegistries.ITEM.containsKey(key)) {
                registered++;
            } else {
                Godsmith.LOGGER.warn("[材料自检] 物品缺失：{}", key);
            }
        }

        var recipes = event.getServer().getRecipeManager();
        int found = 0;
        for (String id : WITH_RECIPE) {
            ResourceLocation key = Godsmith.id(id);
            boolean exists = recipes.byKey(key).isPresent();
            if (exists) {
                found++;
            } else {
                Godsmith.LOGGER.warn("[材料自检] 配方缺失：{}（json 未生成或产物 id 写错）", key);
            }
        }

        Godsmith.LOGGER.info("[材料自检] 材料物品 {}/{} 条，配方 {}/{} 条（原初金属与锡锭按设计无配方）",
                registered, MATERIALS.length, found, WITH_RECIPE.length);
    }
}
