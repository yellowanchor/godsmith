package com.godsmith;

import com.godsmith.registry.ModBlockEntities;
import com.godsmith.registry.ModBlocks;
import com.godsmith.registry.ModCreativeTabs;
import com.godsmith.registry.ModDataComponents;
import com.godsmith.registry.ModItems;
import com.godsmith.registry.ModMenus;
import com.godsmith.registry.ModRecipes;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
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
    public static final String MODID = "godsmith";
    public static final Logger LOGGER = LoggerFactory.getLogger("Godsmith");

    public Godsmith(IEventBus modBus, ModContainer container) {
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModMenus.MENUS.register(modBus);
        ModDataComponents.DATA_COMPONENTS.register(modBus);
        ModRecipes.SERIALIZERS.register(modBus);
        ModCreativeTabs.TABS.register(modBus);

        LOGGER.info("神匠 Godsmith 已加载");
    }

    /** 拼一个本 mod 的命名空间 id，例如 id("affix/sharp")。 */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
