package com.godsmith.smith;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

/**
 * 模块：锻造师体系 —— 装备品质与经验。
 * <p>
 * 8 档：劣质 / 普通 / 耐用 / 优品 / 精良 / 史诗 / 传说 / 匠心之作，
 * 锻造经验 1 / 5 / 50 / 100 / 200 / 500 / 1000 / 5000。
 * <p>
 * 怎么判定一件装备是哪档：暂时按「原版材料 + 稀有度」推导，不新增组件，
 * 这样任何模组装备也能算出一个合理的经验值；
 * 等以后做「锻造品质」系统时，只需要把这个推导换成读组件即可。
 */
public enum SmithQuality {
    POOR("poor", "劣质", 1, ChatFormatting.DARK_GRAY),
    COMMON("common", "普通", 5, ChatFormatting.GRAY),
    DURABLE("durable", "耐用", 50, ChatFormatting.WHITE),
    GOOD("good", "优品", 100, ChatFormatting.GREEN),
    FINE("fine", "精良", 200, ChatFormatting.BLUE),
    EPIC("epic", "史诗", 500, ChatFormatting.DARK_PURPLE),
    LEGENDARY("legendary", "传说", 1_000, ChatFormatting.GOLD),
    MASTERWORK("masterwork", "匠心之作", 5_000, ChatFormatting.RED);

    /** 存盘用（写 id 字符串而不是 ordinal，重排枚举也不会让老存档错位）。 */
    public static final com.mojang.serialization.Codec<SmithQuality> CODEC =
            com.mojang.serialization.Codec.STRING.xmap(
                    s -> {
                        for (SmithQuality q : values()) {
                            if (q.id.equals(s)) {
                                return q;
                            }
                        }
                        return COMMON;
                    },
                    SmithQuality::id);
    /** 网络同步用（VAR_INT 走 ordinal；枚举只会往后追加，不会再重排）。 */
    public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, SmithQuality> STREAM_CODEC =
            net.minecraft.network.codec.ByteBufCodecs.VAR_INT.map(
                    i -> values()[Math.floorMod(i, values().length)],
                    SmithQuality::ordinal);
    private final String id;
    private final String cnName;
    private final int exp;
    private final ChatFormatting color;

    SmithQuality(String id, String cnName, int exp, ChatFormatting color) {
        this.id = id;
        this.cnName = cnName;
        this.exp = exp;
        this.color = color;
    }

    public String id() {
        return this.id;
    }
    public String cnName() {
        return this.cnName;
    }

    public int exp() {
        return this.exp;
    }

    public ChatFormatting color() {
        return this.color;
    }

    public String translationKey() {
        return "quality.godsmith." + this.id;
    }

    /**
     * 按装备推导品质。
     * <p>
     * 顺序很重要：先判稀有度（史诗以上直接给高档），再判材料（下界合金 > 钻石 > 铁 > 其他）。
     */
    public static SmithQuality of(ItemStack stack) {
        if (stack.isEmpty()) {
            return POOR;
        }
        Rarity rarity = stack.getRarity();
        if (rarity == Rarity.EPIC) {
            return LEGENDARY;
        }
        if (rarity == Rarity.RARE) {
            return EPIC;
        }
        if (rarity == Rarity.UNCOMMON) {
            return FINE;
        }
        if (stack.is(Items.NETHERITE_SWORD) || stack.is(Items.NETHERITE_AXE)
                || stack.is(Items.NETHERITE_HELMET) || stack.is(Items.NETHERITE_CHESTPLATE)
                || stack.is(Items.NETHERITE_LEGGINGS) || stack.is(Items.NETHERITE_BOOTS)) {
            return EPIC;
        }
        if (stack.is(Items.DIAMOND_SWORD) || stack.is(Items.DIAMOND_AXE)
                || stack.is(Items.DIAMOND_HELMET) || stack.is(Items.DIAMOND_CHESTPLATE)
                || stack.is(Items.DIAMOND_LEGGINGS) || stack.is(Items.DIAMOND_BOOTS)
                || stack.is(Items.DIAMOND_PICKAXE) || stack.is(Items.DIAMOND_SHOVEL)) {
            return FINE;
        }
        if (stack.is(Items.IRON_SWORD) || stack.is(Items.IRON_AXE)
                || stack.is(Items.IRON_HELMET) || stack.is(Items.IRON_CHESTPLATE)
                || stack.is(Items.IRON_LEGGINGS) || stack.is(Items.IRON_BOOTS)
                || stack.is(Items.IRON_PICKAXE) || stack.is(Items.IRON_SHOVEL)) {
            return GOOD;
        }
        if (stack.is(Items.SHIELD) || stack.is(Items.BOW) || stack.is(Items.CROSSBOW)
                || stack.is(Items.TRIDENT) || stack.is(Items.MACE)) {
            return DURABLE;
        }
        return stack.isDamageableItem() ? COMMON : POOR;
    }
}
