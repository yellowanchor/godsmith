package com.godsmith.smith;

import com.godsmith.affix.AffixManager;
import com.godsmith.config.GodsmithConfig;
import com.godsmith.registry.ModDataComponents;
import net.minecraft.core.HolderLookup;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 模块：锻造 —— 铁砧结算（敲满 5 下之后发生什么）。
 * <p>
 * 规则来自《内容清单》§二·C（用户 2026-12-05 定稿）：
 * <pre>
 * 保底档 = 主料材料档位的基础保底 + 匹配添加剂份数 ×1（封顶传说）
 * 实际档 = min(传说, 保底档 + 随机上浮 0/1/2)   // 默认 70% / 25% / 5%
 * 成功率 = 基础 90% + (共享≥2 家族 ? +5 : 0) − (完全不匹配 ? −10 : 0)
 * </pre>
 * 两个必须守住的约束：
 * 1. **随机只在服务端掷一次**，掷完立刻写进物品，否则客户端自己再算一次必然对不上；
 * 2. 品质写 `godsmith:quality` 组件，此后 tooltip、词条条数都从这里读，不再「按材料猜」。
 */
public final class ForgeAnvilService {
    /** 结算结果：成功率掷骰 + 品质 + 用来给玩家看的中间量。 */
    public record Result(boolean success, SmithQuality quality, String floorText, int chance, int matched, int mismatched) {
    }

    private ForgeAnvilService() {
    }

    /**
     * 掷一次锻造结果。调用方负责消耗材料。
     *
     * @param main       主料（要被改成成品的那个 ItemStack 的副本）
     * @param additives  铁砧上另外两格（添加剂）
     * @param registries 用于刷新属性（需要注册表访问）
     */
    public static Result forge(ItemStack main, List<ItemStack> additives, RandomSource random,
                               HolderLookup.Provider registries) {
        // 保底从「主料本身的品质」起算：
        // - 主料是装备时，SmithQuality.of 已经按它用什么料做的推出来了（钻石剑=精良）；
        // - 主料是材料时（玩家把锭直接放上去），按材料档位换算（下品→劣质…天地造物→传说）。
        MaterialQuality mainMaterial = MaterialQualityTable.qualityOf(main, registries);
        SmithQuality floor = mainMaterial != null ? MaterialQualityTable.floorOf(mainMaterial) : SmithQuality.of(main);

        // ① 数一数匹配/错配的添加剂。只算 maxAdditives 份，多放的不生效（
        //    「多放几份就能堆保底」是最容易出的漏洞，必须在读配置时就截断）。
        int limit = GodsmithConfig.FORGE_MAX_ADDITIVES.get();
        int matched = 0;
        int mismatched = 0;
        boolean doubleMatch = false;
        for (int i = 0; i < additives.size() && i < limit; i++) {
            ItemStack additive = additives.get(i);
            if (additive.isEmpty()) {
                continue;
            }
            // 「匹配」= 特性对得上 **且** 档位不低于主料。两条缺一不可：
            //   只有特性对得上、档位更低的（比如往铁坯里塞皮革）帮不上忙，算错配；
            //   只有档位高、特性完全无关的（比如往铁坯里塞蓝冰）同样是错配。
            // 主料是成品装备时没有 MaterialQuality，用它的品质反推一个基准档。
            int shared = MaterialQualityTable.sharedTraits(main, additive, registries);
            MaterialQuality additiveMaterial = MaterialQualityTable.qualityOf(additive, registries);
            MaterialQuality baseline = mainMaterial != null
                    ? mainMaterial
                    : MaterialQualityTable.fromSmithQuality(floor);
            boolean gradeOk = additiveMaterial != null && additiveMaterial.ordinal() >= baseline.ordinal();
            boolean traitsOk = shared >= 1 || mainMaterial == null;
            if (gradeOk && traitsOk) {
                matched++;
                if (shared >= 2) {
                    doubleMatch = true;
                }
            } else {
                mismatched++;
            }
        }

        // ② 保底：主料保底 + 匹配份数，封顶「传说」（匠心之作只能靠 boss 模具，不在这里出）。
        int floorIndex = Math.min(floor.ordinal() + matched, SmithQuality.LEGENDARY.ordinal());
        SmithQuality guaranteed = SmithQuality.values()[floorIndex];

        // ③ 成功率。
        int chance = GodsmithConfig.FORGE_ANVIL_CHANCE.get();
        if (doubleMatch) {
            chance += GodsmithConfig.FORGE_DOUBLE_MATCH_BONUS.get();
        }
        chance -= mismatched * GodsmithConfig.FORGE_MISMATCH_PENALTY.get();
        chance = Math.max(5, Math.min(100, chance));

        // ④ 先掷成败，再掷上浮——顺序不能反：失败时不该消耗随机数去算上浮，
        //    否则同样的种子在两种顺序下会给出不同结果，调试时极难复现。
        if (random.nextInt(100) >= chance) {
            return new Result(false, null, guaranteed.cnName(), chance, matched, mismatched);
        }

        int roll = random.nextInt(100);
        int up2 = GodsmithConfig.FORGE_FLOOR_UP_2.get();
        int up1 = GodsmithConfig.FORGE_FLOOR_UP_1.get();
        int up = roll < up2 ? 2 : (roll < up2 + up1 ? 1 : 0);
        int finalIndex = Math.min(floorIndex + up, SmithQuality.LEGENDARY.ordinal());
        SmithQuality quality = SmithQuality.values()[finalIndex];

        // ⑤ 写组件 + 按该品质掷词条 + 刷新属性（词条会改 ATTRIBUTE_MODIFIERS，必须最后刷）。
        main.set(ModDataComponents.QUALITY.get(), quality);
        List<net.minecraft.resources.ResourceLocation> affixes = AffixManager.rollAffixes(
                main, registries, random, Math.max(0, AffixManager.affixCountFor(quality, random)));
        AffixManager.setAffixes(main, affixes);
        AffixManager.refreshAttributes(main, registries);
        return new Result(true, quality, guaranteed.cnName(), chance, matched, mismatched);
    }

    /** 把主料 + 添加剂的展示用名字拼成一行，给聊天栏提示用。 */
    public static List<ItemStack> collectAdditives(ItemStack... slots) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack stack : slots) {
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }
}
