package com.godsmith.smith;

import com.mojang.serialization.Codec;

/**
 * 模块：锻造师体系 —— 锻造材料等级。
 * <p>
 * 7 档：下品 / 中品 / 上品 / 极品 / 史诗 / 传说 / 天地造物，
 * 锻造经验 5 / 50 / 200 / 500 / 1000 / 2000 / 5000。
 * <p>
 * 顺序即「档位高低」：传说（山铜）可以炼制得到，天地造物只能世界生成 / boss / 稀有战利品。
 * <p>
 * 目前「材料」还没有对应物品（材料炼制玩法未做），这个枚举先把等级与经验定下来，
 * 以后 {@code MaterialItem} 注册时按档位引用即可。
 */
public enum MaterialQuality {
    INFERIOR("inferior", "下品", 5),
    COMMON("common", "中品", 50),
    SUPERIOR("superior", "上品", 200),
    EXQUISITE("exquisite", "极品", 500),
    EPIC("epic", "史诗", 1_000),
    LEGENDARY("legendary", "传说", 2_000),
    WORLD("world", "天地造物", 5_000);

    /** JSON 里写的字符串（inferior / common / …），也是 langs 键 {@code material.godsmith.<id>} 的后半段。 */
    private final String id;
    private final String cnName;
    private final int exp;

    MaterialQuality(String id, String cnName, int exp) {
        this.id = id;
        this.cnName = cnName;
        this.exp = exp;
    }

    public String cnName() {
        return this.cnName;
    }

    public int exp() {
        return this.exp;
    }

    /**
     * tooltip 里「品级」用什么颜色。
     * 与装备品质（SmithQuality）的配色思路一致：越低越灰、越高越亮，天地造物用红金以示超规格。
     */
    public int tooltipColor() {
        return switch (this) {
            case INFERIOR -> 0x9E9E9E;
            case COMMON -> 0xFFFFFF;
            case SUPERIOR -> 0x55FF55;
            case EXQUISITE -> 0x55FFFF;
            case EPIC -> 0xCC66FF;
            case LEGENDARY -> 0xFFAA00;
            case WORLD -> 0xFF5555;
        };
    }

    public String translationKey() {
        return "material.godsmith." + this.id;
    }

    /** JSON / 网络里用的字符串 id。 */
    public String id() {
        return this.id;
    }

    /**
     * 数据包用：按 id 字符串解析材料档位。
     * <p>
     * 不用 ordinal：档位顺序将来若要插一档，ordinal 会让老存档/老数据包整体错位
     * （词条 {@code AffixRarity} 踩过这个坑，见 docs/踩坑记录.md）。
     */
    public static final Codec<MaterialQuality> CODEC = Codec.STRING.xmap(MaterialQuality::byId, MaterialQuality::id);

    /** 按 id 找档位；写错直接抛（数据包是开发期产物，早报错比静默降级好查）。 */
    public static MaterialQuality byId(String id) {
        for (MaterialQuality quality : values()) {
            if (quality.id.equals(id)) {
                return quality;
            }
        }
        throw new IllegalArgumentException("Unknown material quality: " + id);
    }
}
