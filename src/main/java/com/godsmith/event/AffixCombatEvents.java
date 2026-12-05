package com.godsmith.event;

import com.godsmith.Godsmith;
import com.godsmith.affix.Affix;
import com.godsmith.affix.AffixEffect;
import com.godsmith.affix.AffixManager;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 行为型词条的战斗结算：吸血 / 暴击 / 破甲 / 斩杀 / 点燃 / 霜噬 / 连锁闪电。
 * <p>
 * 为什么单独一个类：属性型词条（+2 攻击力）由数据组件的 modifier 自动生效，不需要代码；
 * 而这几条要「在伤害发生时做判断」，只能挂事件。全部逻辑在服务端跑，客户端不参与，
 * 这样不会出现「客户端显示暴击、服务端没暴击」的分裂。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class AffixCombatEvents {
    /** 已经警告过的未知效果类型：同一个错别字只刷一次日志，不刷屏。 */
    private static final Set<String> WARNED_ONCE = ConcurrentHashMap.newKeySet();

    /** 连锁闪电重入保护：闪电造成的二次伤害不能再触发连锁，否则会无限递归。 */
    private static boolean resolvingChain = false;

    private AffixCombatEvents() {
    }

    /**
     * 伤害还没算护甲之前：暴击、破甲、斩杀在这里改数值。
     * <p>
     * 用 LivingIncomingDamageEvent（而不是 LivingDamageEvent.Pre）是因为它最早，
     * 护甲与药水减伤都还没结算，改多少就是最终生效多少。
     */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        LivingEntity attacker = attackerOf(event.getSource());
        if (attacker == null) {
            return;
        }
        RandomSource random = target.getRandom();
        // 先存一份原始伤害：暴击要用它乘倍率，而不是在已经被别的词条改过的数值上再乘
        float base = event.getAmount();
        for (AffixEffect effect : effectsOf(attacker)) {
            switch (effect.type()) {
                // 暴击：chance% 概率造成 multiplier 倍伤害
                case "crit" -> {
                    if (random.nextFloat() * 100.0F < effect.param("chance", 15.0D)) {
                        event.setAmount(base * (float) effect.param("multiplier", 2.0D));
                    }
                }
                // 破甲：按比例削掉「护甲减伤」这一项，pierce=0.3 表示无视 30% 护甲
                case "armor_pierce" -> {
                    float pierce = (float) effect.param("pierce", 0.3D);
                    event.addReductionModifier(DamageContainer.Reduction.ARMOR,
                            (container, reductionIn) -> reductionIn * (1.0F - pierce));
                }
                // 斩杀：目标血量低于阈值比例时直接打死（给足伤害，避开各种减伤）
                case "execute" -> {
                    double threshold = effect.param("threshold", 0.04D);
                    if (target.getHealth() / target.getMaxHealth() <= threshold) {
                        event.setAmount(target.getHealth() + 1000.0F);
                    }
                }
                default -> warnOnce(effect.type());
            }
        }
    }

    /**
     * 伤害真正扣血之后：吸血、点燃、霜噬、连锁闪电在这里做「附加效果」。
     * <p>
     * 放 Post 是因为吸血要按「实际打掉的血」回血，而不是按面板伤害。
     */
    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        LivingEntity attacker = attackerOf(event.getSource());
        if (attacker == null || !target.isAlive()) {
            return;
        }
        RandomSource random = target.getRandom();
        // 实际造成的伤害（已经过护甲、抗性等），吸血按它算才不会「打 2 点回 6 点」
        float dealt = event.getNewDamage();
        for (AffixEffect effect : effectsOf(attacker)) {
            switch (effect.type()) {
                // 吸血：造成伤害的 ratio 比例回血
                case "lifesteal" -> {
                    float heal = dealt * (float) effect.param("ratio", 0.05D);
                    if (heal > 0.0F) {
                        attacker.heal(heal);
                    }
                }
                // 点燃：命中后让目标着火 seconds 秒
                case "ignite" -> {
                    if (random.nextFloat() * 100.0F < effect.param("chance", 100.0D)) {
                        target.igniteForSeconds((float) effect.param("seconds", 4.0D));
                    }
                }
                // 霜噬：给缓慢效果（amplifier 2 ≈ 45% 减速，接近设计里的 40%）
                case "frostbite" -> {
                    if (random.nextFloat() * 100.0F < effect.param("chance", 100.0D)) {
                        int ticks = (int) effect.param("ticks", 40.0D);
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 2, false, true, true), attacker);
                    }
                }
                // 连锁闪电：概率弹到附近的其他生物
                case "chain_lightning" -> chainLightning(target, attacker, effect, random);
                default -> warnOnce(effect.type());
            }
        }
    }

    /**
     * 连锁闪电：以被打中的目标为中心，弹最多 maxTargets 个 4 格内的其他生物。
     */
    private static void chainLightning(LivingEntity target, LivingEntity attacker, AffixEffect effect, RandomSource random) {
        if (random.nextFloat() * 100.0F >= effect.param("chance", 30.0D)) {
            return;
        }
        if (resolvingChain || !(target.level() instanceof ServerLevel level)) {
            return;
        }
        int maxTargets = (int) effect.param("maxTargets", 2.0D);
        double radius = effect.param("radius", 4.0D);
        float ratio = (float) effect.param("ratio", 0.3D);
        float share = (float) (attacker.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * ratio);
        if (share <= 0.0F) {
            return;
        }
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class,
                        target.getBoundingBox().inflate(radius),
                        other -> other != target && other != attacker && other.isAlive() && !other.isAlliedTo(attacker))
                .stream()
                .limit(Math.max(0, maxTargets))
                .toList();
        resolvingChain = true;            // 打出去之前先上锁，避免闪电伤害再触发连锁
        try {
            for (LivingEntity other : nearby) {
                other.hurt(level.damageSources().lightningBolt(), share);
            }
        } finally {
            resolvingChain = false;       // 一定要在 finally 解锁，否则一次异常会让连锁永久失效
        }
    }

    /**
     * 从伤害来源里取出「真正的攻击者」。
     * <p>
     * 箭、三叉戟的 {@code getEntity()} 是投射物本身，真正的主人是 {@code getOwner()}，
     * 所以这里要顺着 owner 往上找一层。
     */
    private static LivingEntity attackerOf(net.minecraft.world.damagesource.DamageSource source) {
        Entity direct = source.getEntity();
        if (direct instanceof LivingEntity living) {
            return living;
        }
        if (direct != null && direct.getControllingPassenger() instanceof LivingEntity rider) {
            return rider;
        }
        Entity owner = source.getDirectEntity();
        if (owner instanceof net.minecraft.world.entity.projectile.Projectile projectile
                && projectile.getOwner() instanceof LivingEntity ownerLiving) {
            return ownerLiving;
        }
        return null;
    }

    /**
     * 收集一个生物身上所有「行为型词条」效果：主手 + 四件护甲。
     */
    private static List<AffixEffect> effectsOf(LivingEntity entity) {
        Level level = entity.level();
        HolderLookup.Provider registries = level.registryAccess();
        List<AffixEffect> out = new ArrayList<>(4);
        collectEffects(entity.getMainHandItem(), registries, out);
        for (ItemStack armor : entity.getArmorSlots()) {
            collectEffects(armor, registries, out);
        }
        return out;
    }

    /** 把一件装备上所有词条的 effects 追加进结果列表。 */
    private static void collectEffects(ItemStack stack, HolderLookup.Provider registries, List<AffixEffect> out) {
        if (stack.isEmpty()) {
            return;
        }
        List<ResourceLocation> ids = AffixManager.getAffixes(stack);
        if (ids.isEmpty()) {
            return;
        }
        HolderLookup.RegistryLookup<Affix> lookup = registries.lookupOrThrow(AffixManager.REGISTRY_KEY);
        for (ResourceLocation id : ids) {
            Affix affix = lookup.get(ResourceKey.create(AffixManager.REGISTRY_KEY, id))
                    .map(Holder.Reference::value)
                    .orElse(null);
            if (affix == null || affix.effects().isEmpty()) {
                continue;
            }
            // 词条等级：1 级 ×1.0、2 级 ×1.5、3 级 ×2.0。
            // 只放大「数值型」参数（ratio / threshold / chance 之类），
            // 时长类参数（秒、刻）不放大 —— 3 级吸血应该是「回得更多」，
            // 而不是「着火 12 秒」，否则等级一高就把战场点燃成一片火海。
            int level = AffixManager.getAffixLevel(stack, id);
            double scale = 1.0D + 0.5D * (level - 1);
            for (AffixEffect effect : affix.effects()) {
                out.add(scale > 1.0D ? effect.scaled(scale) : effect);
            }
        }
    }

    /**
     * 未知效果类型只警告一次。
     * <p>
     * 为什么不能抛异常：数据包解析在服务端启动期跑，
     * 一条写错 type 的词条如果抛出去，整个词条注册表都会加载失败（玩家的装备词条全没了）。
     */
    private static void warnOnce(String type) {
        if (WARNED_ONCE.add(type)) {
            Godsmith.LOGGER.warn("[词条] 未知的行为效果类型 «{}»，已忽略；可用类型：crit/armor_pierce/execute/lifesteal/ignite/frostbite/chain_lightning", type);
        }
    }
}
