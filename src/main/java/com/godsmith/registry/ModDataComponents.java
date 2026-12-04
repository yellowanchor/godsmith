package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Supplier;

/**
 * 自定义数据组件（1.20.5+ 替代 NBT 的机制）。
 * <p>
 * 强化等级、词条列表都直接挂在物品栈上，随物品一起保存和联网同步，不需要额外的存档逻辑。
 */
public final class ModDataComponents {
    private ModDataComponents() {
    }

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Godsmith.MODID);

    /** 强化等级，0 表示未强化。 */
    public static final Supplier<DataComponentType<Integer>> REFINEMENT =
            DATA_COMPONENTS.registerComponentType("refinement",
                    builder -> builder.persistent(Codec.INT)
                            .networkSynchronized(ByteBufCodecs.VAR_INT)
                            .cacheEncoding());

    /** 词条 id 列表，按顺序显示在 tooltip 里。 */
    public static final Supplier<DataComponentType<List<ResourceLocation>>> AFFIXES =
            DATA_COMPONENTS.registerComponentType("affixes",
                    builder -> builder.persistent(ResourceLocation.CODEC.listOf())
                            .networkSynchronized(ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()))
                            .cacheEncoding());

    /**
     * 物品「原始」属性修饰符快照。
     * <p>
     * 强化和词条都会往 ATTRIBUTE_MODIFIERS 里加东西，为了能反复重算而不叠加，
     * 第一次修改前把原值存一份到这里，之后每次都从这份原始值重新构建。
     */
    public static final Supplier<DataComponentType<ItemAttributeModifiers>> BASE_ATTRIBUTES =
            DATA_COMPONENTS.registerComponentType("base_attributes",
                    builder -> builder.persistent(ItemAttributeModifiers.CODEC)
                            .networkSynchronized(ItemAttributeModifiers.STREAM_CODEC)
                            .cacheEncoding());

    /**
     * 待随机词条数量。锻造模板配方只写这个标记（结果确定），
     * 真正掷骰子放在物品被取出的那一刻由服务端完成，避免客户端预览和实际结果不一致。
     */
    public static final Supplier<DataComponentType<Integer>> PENDING_AFFIX_ROLL =
            DATA_COMPONENTS.registerComponentType("pending_affix_roll",
                    builder -> builder.persistent(Codec.INT)
                            .networkSynchronized(ByteBufCodecs.VAR_INT)
                            .cacheEncoding());
}
