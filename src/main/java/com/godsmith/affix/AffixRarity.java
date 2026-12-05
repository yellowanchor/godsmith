package com.godsmith.affix;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * 词条稀有度（六档，2026-12-05 定稿）。
 * <p>
 * 顺序 = 档位高低，**只能往后追加**：{@link #STREAM_CODEC} 用 {@code ordinal()} 走网络与存档，
 * 在中间插值会让老存档里的词条档位整体错乱。
 * <p>
 * weight 决定随机掷骰时的权重：数值越大越常见。想调平衡直接改这里的常量。
 */
public enum AffixRarity implements StringRepresentable {
    COMMON("common", 0xFFFFFF, 100),
    RARE("rare", 0x55FFFF, 35),
    EPIC("epic", 0xCC66FF, 6),
    PRECIOUS("precious", 0x00E0A0, 15),
    LEGENDARY("legendary", 0xFFAA00, 2),
    SPECIAL("special", 0xFF5555, 1);

    /*
     * 【类说明】词条稀有度六档。
     * COMMON 100 / RARE 35 / PRECIOUS 15 / EPIC 6 / LEGENDARY_ 2 / SPECIAL 1（SPECIAL 不进常规掷骰池）。
     * 注意 EPIC 权重从 10 下调到 6（六档后史诗不该比珍稀更常见），JSON 里的 id 仍是 "epic"。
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
