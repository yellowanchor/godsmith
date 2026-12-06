package com.godsmith;

import com.godsmith.registry.ModBlockEntities;
import com.godsmith.registry.ModBlocks;
import com.godsmith.registry.ModCreativeTabs;
import com.godsmith.registry.ModDataComponents;
import com.godsmith.registry.ModItems;
import com.godsmith.registry.ModRecipes;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 神匠（Godsmith）主类。
 * <p>
 * 所有注册表都在这里挂到 mod 事件总线上。注意顺序：先注册方块（方块物品会顺便注册进 ITEMS），
 * 再注册物品，否则方块物品不会被注册。
 */
@Mod(Godsmith.MODID)
public class Godsmith {
    /*
     * 【这个类是干什么的】
     * 模组入口。Forge/NeoForge 只认这一个带 @Mod 的类，构造方法在游戏启动时被调用一次，
     * 我们把所有 DeferredRegister 挂到 mod 事件总线上，之后注册表才会真正往游戏里写东西。
     *
     * 【为什么顺序重要】
     * 先 BLOCKS 再 ITEMS：注册方块时 Neoforge 会顺手生成对应的 BlockItem，
     * 如果顺序反了，方块物品就会漏注册（表现为「方块放得下但物品栏里没有」）。
     */

    public static final String MODID = "godsmith";
    public static final Logger LOGGER = LoggerFactory.getLogger("Godsmith");

    /** 模组构造：每个 DeferredRegister 都要在这里 register 一次，否则整个模块的物品/方块都不会出现。 */

    public Godsmith(IEventBus modBus, ModContainer container) {
        // 配置文件：config/godsmith-common.toml，玩家改完重启生效
        container.registerConfig(ModConfig.Type.COMMON, com.godsmith.config.GodsmithConfig.SPEC);
        // 流体类型要在流体本体之前注册（流体本体构造时会读自己的类型）
        com.godsmith.registry.ModFluids.FLUID_TYPES.register(modBus);
        com.godsmith.registry.ModFluids.FLUIDS.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        com.godsmith.registry.ModAttachments.ATTACHMENT_TYPES.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModDataComponents.DATA_COMPONENTS.register(modBus);
        ModRecipes.SERIALIZERS.register(modBus);
        com.godsmith.registry.ModMenus.MENUS.register(modBus);
        // 配方「类型」必须单独注册：只注册序列化器的话，数据包解析会报
        // "Trying to access unbound value: ResourceKey[minecraft:recipe_type / godsmith:xxx]"
        com.godsmith.registry.ModRecipeTypes.RECIPE_TYPES.register(modBus);
        ModCreativeTabs.TABS.register(modBus);
        // 世界生成条件（锡矿兼容）：数据包里的 biome_modifier 会引用它，漏注册会导致数据包加载失败
        com.godsmith.worldgen.ModWorldgenConditions.CONDITIONS.register(modBus);

        LOGGER.info("神匠 Godsmith 已加载");
    }

    /*
     * 拼 id 的小工具。写死 "godsmith:" 前缀很容易打错，统一走这里：
     * Godsmith.id("affix/sharp") → godsmith:affix/sharp
     */

    /** 拼一个本 mod 的命名空间 id，例如 id("affix/sharp")。 */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
