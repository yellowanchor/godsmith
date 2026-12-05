package com.godsmith.smith;

/**
 * 模块：锻造师体系 —— 锻造材料等级。
 * <p>
 * 6 档：下品 / 中品 / 上品 / 极品 / 史诗 / 天地造物，
 * 锻造经验 5 / 50 / 200 / 500 / 1000 / 5000（天地造物按比例取 5000，等用户最终确认）。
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
    WORLD("world", "天地造物", 5_000);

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

    public String translationKey() {
        return "material.godsmith." + this.id;
    }
}
