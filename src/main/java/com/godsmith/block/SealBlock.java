package com.godsmith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * 封印块：竞技场封印。{@code locked=true} 时 boss 战斗被锁在这个场地里，
 * 破坏它或插钥匙（{@code keyhole}）就解除。
 * <p>
 * 本批（M2-B 批 6）只做「外观 + 状态」：破坏掉落钥匙、跟 boss 的联动都在 M2-C，
 * 但 <b>locked 属性现在就必须存在</b>——blockstate 的变体数写在资源里，
 * 等做玩法时再往方块里加一个 property，已经摆好的封印块全部会变成「非法状态」。
 * <p>
 * 两张贴图：上锁 = 亮紫色符文十字；解封 = 符文熄成一道灰色刻痕。
 */
public class SealBlock extends Block {

    /** 是否仍处于封印状态。默认 true：刚放下的封印块就是锁着的。 */
    public static final BooleanProperty LOCKED = BooleanProperty.create("locked");

    public SealBlock(Properties properties) {
        super(properties);
        // 默认状态必须在这里登记，否则放置时用的是 stateDefinition.any() 的裸状态（没有 locked），
        // 客户端拿到 locked 缺失/非法状态就会渲染成紫黑缺失模型。
        this.registerDefaultState(this.stateDefinition.any().setValue(LOCKED, Boolean.TRUE));
    }

    @Override
    protected MapCodec<? extends SealBlock> codec() {
        return simpleCodec(SealBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LOCKED);
    }
}
