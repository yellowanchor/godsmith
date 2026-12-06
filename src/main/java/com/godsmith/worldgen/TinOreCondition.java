package com.godsmith.worldgen;

import com.godsmith.config.GodsmithConfig;
import com.mojang.serialization.MapCodec;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.conditions.ICondition;

import java.util.List;

/**
 * 模块：世界生成条件 —— 决定「本模组的锡矿要不要加进世界」。
 * <p>
 * 为什么需要它：世界生成在建世界时就被烘进区块，**之后再也改不回来**；
 * 而整合包里常见的工业模组（热力、通用机械、沉浸工程、匠魂…）都自带锡矿，
 * 我们再刷一份就成了双份锡，破坏整合包平衡。
 * <p>
 * 三层判断（缺一层都会漏）：
 * <ol>
 *   <li>本条件（数据包层）：{@code data/godsmith/neoforge/biome_modifier/ore_tin.json} 的
 *       {@code neoforge:conditions} 里引用 {@code godsmith:tin_ore_worldgen}；</li>
 *   <li>配置层：{@code compat.tinOreWorldgen = auto | always | never}，给整合包作者一个开关；</li>
 *   <li>日志层：{@link TinCompatLog} 在服务端启动时打印「当前生效状态 + 检测到的外部锡来源」，
 *       免得玩家以为「装了没反应」。</li>
 * </ol>
 * 注意：这个条件只在**新建世界/重新加载数据包**时求值；已经生成过的区块不会因为改配置而补上锡矿。
 */
public record TinOreCondition() implements ICondition {

    /** 无字段的条件：JSON 里只写 {@code {"type": "godsmith:tin_ore_worldgen"}}。 */
    public static final MapCodec<TinOreCondition> CODEC = MapCodec.unit(TinOreCondition::new);

    /**
     * 已知自带锡的模组。判断用「模组 id 是否加载」，不用标签 ——
     * 数据包加载阶段 ICondition 拿到的上下文是 TAGS_INVALID，读标签会直接抛异常。
     */
    public static final List<String> TIN_MODS = List.of(
            "thermal",                 // 热力系列（thermal:tin_ingot）
            "mekanism",                // 通用机械
            "immersiveengineering",    // 沉浸工程
            "tconstruct",              // 匠魂
            "ic2",                     // 工业时代 2
            "galosphere"               // 星光物语（1.20+ 常见的锡来源）
    );

    @Override
    public boolean test(IContext context) {
        return decide(GodsmithConfig.TIN_ORE_WORLDGEN.get(), id -> ModList.get().isLoaded(id));
    }

    /**
     * 三态判定表抽成纯函数：不带世界、不读静态状态，自检才能把 ALWAYS / AUTO / NEVER 三种档位
     * 在**一次运行里**全部验证一遍（否则要改配置重启三次才能凑齐三行证据）。
     *
     * @param mode     配置档位
     * @param isLoaded 判断某个模组 id 是否加载（生产环境传 {@code ModList::isLoaded}，测试可传任意桩）
     */
    public static boolean decide(GodsmithConfig.TinOreMode mode, java.util.function.Predicate<String> isLoaded) {
        return switch (mode) {
            case ALWAYS -> true;                 // 整合包作者坚持要我们的锡矿
            case NEVER -> false;                 // 明确不要
            // auto：别人有锡就不生成；一个都没有才补上，避免「想做青铜却没有锡」
            case AUTO -> TIN_MODS.stream().noneMatch(isLoaded);
        };
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }

    @Override
    public String toString() {
        return "godsmith:tin_ore_worldgen(" + GodsmithConfig.TIN_ORE_WORLDGEN.get() + ")";
    }
}
