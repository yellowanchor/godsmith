package com.godsmith.affix;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;

/**
 * 词条适用的装备类别。
 * <p>
 * 存在的理由：不加限制时「守护（+3 护甲）」会被掷到剑上，看着就很怪。
 * 写数据包时用 "target": "armor" / "weapon"，不写默认 any。
 */
public enum AffixTarget implements StringRepresentable {
    /** 任何可附词条的物品。 */
    ANY("any"),
    /** 只给护甲类（头盔/胸甲/护腿/靴子）。 */
    ARMOR("armor"),
    /** 只给非护甲（剑/斧/镐/锹/锄……）。 */
    WEAPON("weapon");

    /** 枚举的编解码器：JSON 里写 "any" / "armor" / "weapon" 就能对应上。 */

    public static final Codec<AffixTarget> CODEC = StringRepresentable.fromEnum(AffixTarget::values);

    private final String name;

    AffixTarget(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }

    /** 这个词条能不能落在该物品上。 */
    public boolean matches(ItemStack stack) {
        return switch (this) {
            case ANY -> true;
            case ARMOR -> AffixManager.isArmor(stack);
            case WEAPON -> !AffixManager.isArmor(stack);
        };
    }
}
