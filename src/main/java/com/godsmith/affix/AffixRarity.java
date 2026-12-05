package com.godsmith.affix;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * 词条稀有度。
 * <p>
 * weight 决定随机掷骰时的权重：数值越大越常见。想调平衡直接改这里的常量。
 */
public enum AffixRarity implements StringRepresentable {
    COMMON("common", 0xFFFFFF, 100),
    RARE("rare", 0x55FFFF, 35),
    EPIC("epic", 0xCC66FF, 10);

    /*
     * 【类说明】词条稀有度。
     * 三个枚举值自带上限权重（COMMON 100 / RARE 35 / EPIC 10），
     * 掷词条时按权重加权抽取，改数值就能调平衡，不用改代码逻辑。
     */

    public static final Codec<AffixRarity> CODEC = StringRepresentable.fromEnum(AffixRarity::values);
    public static final StreamCodec<ByteBuf, AffixRarity> STREAM_CODEC = ByteBufCodecs.VAR_INT
            .map(id -> values()[Math.floorMod(id, values().length)], AffixRarity::ordinal);

    private final String name;
    private final int color;
    private final int weight;

    AffixRarity(String name, int color, int weight) {
        this.name = name;
        this.color = color;
        this.weight = weight;
    }

    /** 词条文本的颜色，写 JSON 时对应 "rarity": "rare"。 */
    public int color() {
        return this.color;
    }

    /** 随机权重，越大越容易抽到。 */
    public int weight() {
        return this.weight;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }
}
