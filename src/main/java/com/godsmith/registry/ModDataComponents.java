package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.HashMap;
import com.godsmith.smith.SmithQuality;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 自定义数据组件（1.20.5+ 替代 NBT 的机制）。
 * <p>
 * 强化等级、词条列表都直接挂在物品栈上，随物品一起保存和联网同步，不需要额外的存档逻辑。
 */
public final class ModDataComponents {

    private ModDataComponents() {
    }

    /*
     * 【类说明】自定义数据组件。
     * 1.20.5 之后物品不再用 NBT 存自定义数据，改成「组件」：每个组件有类型、编解码器和同步方式。
     * 这里定义的 6 个组件就是本模组全部的物品状态，全部随物品保存/同步/掉落。
     */

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Godsmith.MODID);

    /**
     * 锻造锤等级（0..6，对应 {@link com.godsmith.item.HammerTier}）。
     */
    public static final Supplier<DataComponentType<Integer>> HAMMER_TIER =
            DATA_COMPONENTS.register("hammer_tier",
                    () -> DataComponentType.<Integer>builder()
                            .persistent(Codec.INT)
                            .networkSynchronized(ByteBufCodecs.VAR_INT)
                            .build());

    /** 锻造锤外形（0=方头战锤 / 1=圆头锤 / 2=巨锤）。 */
    public static final Supplier<DataComponentType<Integer>> HAMMER_STYLE =
            DATA_COMPONENTS.register("hammer_style",
                    () -> DataComponentType.<Integer>builder()
                            .persistent(Codec.INT)
                            .networkSynchronized(ByteBufCodecs.VAR_INT)
                            .build());

    /**
     * 锻造锤灵魂绑定：记录主人 UUID。死亡、掉地都会凭这个 UUID 回到主人背包。
     */
    public static final Supplier<DataComponentType<String>> HAMMER_OWNER =
            DATA_COMPONENTS.register("hammer_owner",
                    () -> DataComponentType.<String>builder()
                            .persistent(Codec.STRING)
                            .networkSynchronized(ByteBufCodecs.STRING_UTF8)
                            .build());

    /**
     * 锻造锤外观主题（0..7 = 铁/钢/青铜/苍绿/湛蓝/紫电/神金/赤炎）。
     * <p>
     * 没有这个组件 = 跟随档位配色（默认）；
     * 有 = 玩家在「外观库」里自己选的主题，优先于档位。
     */
    public static final Supplier<DataComponentType<Integer>> HAMMER_THEME =
            DATA_COMPONENTS.register("hammer_theme",
                    () -> DataComponentType.<Integer>builder()
                            .persistent(Codec.INT)
                            .networkSynchronized(ByteBufCodecs.VAR_INT)
                            .build());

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
     * 词条等级：{@code 词条 id → 1~3}，只有「特殊」档词条能升。
     * <p>
     * 【为什么不塞进 AFFIXES 的列表里】
     * 词条列表是「有哪些词条」，等级是「这条词条几级」，两者的生命周期不同
     * （卸词条、重铸都只动列表）。拆成两个组件后，重铸逻辑完全不用改。
     * 没出现的 id 默认 1 级，所以老物品不需要迁移。
     */
    public static final Supplier<DataComponentType<Map<ResourceLocation, Integer>>> AFFIX_LEVELS =
            DATA_COMPONENTS.registerComponentType("affix_levels",
                    builder -> builder.persistent(Codec.unboundedMap(ResourceLocation.CODEC, Codec.intRange(1, 3)))
                            .networkSynchronized(ByteBufCodecs.map(HashMap::new,
                                    ResourceLocation.STREAM_CODEC, ByteBufCodecs.VAR_INT))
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
     * 物品的原始名字（强化前）。
     * <p>
     * 强化后会把 {@code custom_name} 改成「原名 +N」并按等级染色；把原名存一份在这里，
     * 才能反复重写而不会变成「钻石剑 +2 +3 +4」这种套娃。
     */
    public static final Supplier<DataComponentType<Component>> BASE_NAME =
            DATA_COMPONENTS.registerComponentType("base_name",
                    builder -> builder.persistent(ComponentSerialization.CODEC)
                            .networkSynchronized(ComponentSerialization.STREAM_CODEC)
                            .cacheEncoding());

    /**
     * 词条重铸前的备份。锻造台重铸失败时用它把原词条还回去，
     * 避免「失败 = 词条被清空」这种过于惩罚的结果。
     */
    public static final Supplier<DataComponentType<List<ResourceLocation>>> AFFIX_BACKUP =
            DATA_COMPONENTS.registerComponentType("affix_backup",
                    builder -> builder.persistent(ResourceLocation.CODEC.listOf())
                            .networkSynchronized(ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()))
                            .cacheEncoding());

    /**
     * 「进背包自动附词条」是否已经处理过。
     * <p>
     * 没有这个标记的话，抽到 0 条词条的物品下次扫描还会再试，等于每 tick 重掷，词条会越滚越多。
     */
    /** 通用装备的品质（劣质~传说）。没有这个组件的物品＝没锻造过，按材料猜。 */
    public static final Supplier<DataComponentType<SmithQuality>> QUALITY =
            DATA_COMPONENTS.registerComponentType("quality",
                    builder -> builder
                            .persistent(SmithQuality.CODEC)
                            .networkSynchronized(SmithQuality.STREAM_CODEC));
    public static final Supplier<DataComponentType<Boolean>> AFFIX_SCANNED =
            DATA_COMPONENTS.registerComponentType("affix_scanned",
                    builder -> builder.persistent(Codec.BOOL)
                            .networkSynchronized(ByteBufCodecs.BOOL)
                            .cacheEncoding());

    /**
     * 「等待服务端掷骰」标记。
     * <p>
     * 锻造台配方在客户端也会被调用（算预览），但客户端没有可靠随机数，
     * 所以配方只打这个标记，真正的掷骰推迟到物品进入玩家背包时执行。
     */

    public static final Supplier<DataComponentType<Integer>> PENDING_AFFIX_ROLL =
            DATA_COMPONENTS.registerComponentType("pending_affix_roll",
                    builder -> builder.persistent(Codec.INT)
                            .networkSynchronized(ByteBufCodecs.VAR_INT)
                            .cacheEncoding());
}
