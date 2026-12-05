package com.godsmith.registry;

import com.godsmith.Godsmith;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 模块：流体注册表 —— 真火熔岩。
 * <p>
 * 【为什么流体要分两个注册表】
 * <ul>
 *   <li>{@code Registry.FLUID}：游戏逻辑用的「流体」，分 source（源头方块）与 flowing（流动）两份，
 *       Minecraft 的流体系统要求它们各占一个 id；</li>
 *   <li>{@code NeoForgeRegistries.FLUID_TYPES}：NeoForge 加的一层「物理属性」（密度、粘稠度、温度、能否熄灭火焰），
 *       一个 FluidType 可以被多个 Fluid 共用。</li>
 * </ul>
 * 客户端贴图不在这里注册（那是纯客户端代码），而在 {@code client/ClientSetup} 里通过
 * {@code RegisterClientExtensionsEvent} 挂到 {@code IClientFluidTypeExtensions} 上。
 *
 * <p>【参数为什么这么填】真火熔岩是「岩浆 + 真火」的强化版：
 * <ul>
 *   <li>density 3000 / viscosity 6000：比水（1000/1000）稠、和岩浆（3000/6000）一致，流得慢；</li>
 *   <li>temperature 1500：岩浆是 1300，这里更烫（只影响少量原版逻辑，比如温度相关的换算）；</li>
 *   <li>{@code canExtinguish(false)}：跳进去不会把身上的火浇灭 —— 这是「真火」的直观表现；</li>
 *   <li>{@code lightLevel(15)}：流到哪儿都自带满亮度。</li>
 * </ul>
 */
public final class ModFluids {

    /** 流体类型（物理属性）。 */
    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Godsmith.MODID);

    /** 流体本体（source + flowing）。 */
    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(Registries.FLUID, Godsmith.MODID);

    /** 真火熔岩的物理属性。 */
    public static final DeferredHolder<FluidType, FluidType> TRUE_FIRE_LAVA_TYPE =
            FLUID_TYPES.register("true_fire_lava", () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid_type.godsmith.true_fire_lava")
                    .density(3000)
                    .viscosity(6000)
                    .temperature(1500)
                    .lightLevel(15)
                    .canExtinguish(false)
                    .canConvertToSource(false)
                    .supportsBoating(false)));

    /** 源头方块对应的流体。 */
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> TRUE_FIRE_LAVA =
            FLUIDS.register("true_fire_lava", () -> new BaseFlowingFluid.Source(properties()));

    /** 流动状态的流体。 */
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_TRUE_FIRE_LAVA =
            FLUIDS.register("flowing_true_fire_lava", () -> new BaseFlowingFluid.Flowing(properties()));

    private ModFluids() {
    }

    /**
     * 流体的行为参数。
     * <p>
     * 注意 block() / bucket() 传的是 **lambda**，不是字段本身：
     * {@code ModBlocks} 里的岩浆方块又要反过来引用本类的流体，直接在类初始化阶段互相取字段
     * 会撞上「另一个类还在初始化中」拿到 null。传 lambda 就把这个读取推迟到真正需要时。
     */
    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(TRUE_FIRE_LAVA_TYPE, TRUE_FIRE_LAVA, FLOWING_TRUE_FIRE_LAVA)
                .block(() -> (net.minecraft.world.level.block.LiquidBlock) ModBlocks.TRUE_FIRE_LAVA_BLOCK.get())
                .bucket(ModItems.TRUE_FIRE_LAVA_BUCKET)
                .slopeFindDistance(4)
                .levelDecreasePerBlock(1)
                .tickRate(10)
                .explosionResistance(100.0F);
    }
}
