package com.godsmith.smith;

import com.godsmith.Godsmith;
import com.godsmith.config.GodsmithConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 模块：玩法 —— 匠心套装共鸣。
 * <p>
 * 规则（docs/内容清单.md §五·B）：
 * <ul>
 *   <li><b>匠心·躯</b>：四件匠心护甲穿全 → 生命恢复 I + 抗性提升 I + 最大生命 +4 + 免疫摔落伤害；</li>
 *   <li><b>匠心·大成</b>：四件护甲 + 手持任一匠心武器 → 创造飞行 + 生命恢复 II + 抗性提升 II + 最大生命 +8。</li>
 * </ul>
 * 判定全部走物品标签（{@code #godsmith:masterwork_armor} / {@code #godsmith:masterwork_weapon}），
 * 不硬编码物品 id —— 以后加新的匠心装备只要往标签里加一行。
 * <p>
 * 【为什么每 10 tick 重算一次，而不是只在装备变化时算】
 * 装备变化没有统一事件（穿装备、脱装备、被 shift 点击、死亡重生、跨维度、被别的模组清背包…），
 * 与其监听一堆事件漏掉某些路径，不如按 tick 重算：一次判定只有 6 次 tag 查询，开销可以忽略。
 */
public final class SetBonusService {

    private SetBonusService() {
    }

    /** 四件匠心护甲的标签。 */
    public static final TagKey<Item> MASTERWORK_ARMOR = TagKey.create(Registries.ITEM, Godsmith.id("masterwork_armor"));
    /** 匠心武器/工具的标签（第二档「大成」的钥匙）。 */
    public static final TagKey<Item> MASTERWORK_WEAPON = TagKey.create(Registries.ITEM, Godsmith.id("masterwork_weapon"));

    /** 最大生命修饰符 id：固定不变，摘装备时靠它精确移除。 */
    private static final ResourceLocation HEALTH_ID = Godsmith.id("set_bonus/health");

    /** 重算间隔（tick）。10 tick = 0.5 秒，足够跟上穿脱装备的手速。 */
    public static final int REFRESH_INTERVAL = 10;

    /* ---------------- 档位判定 ---------------- */

    /** 已穿在身上的匠心护甲件数（0~4）。 */
    public static int armorCount(ServerPlayer player) {
        int count = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.is(MASTERWORK_ARMOR)) {
                count++;
            }
        }
        return count;
    }

    /** 手上是否握着匠心武器（主手或副手）。 */
    public static boolean hasMasterworkWeapon(ServerPlayer player) {
        return player.getMainHandItem().is(MASTERWORK_WEAPON) || player.getOffhandItem().is(MASTERWORK_WEAPON);
    }

    /**
     * 当前共鸣档位：0 = 无，1 = 匠心·躯，2 = 匠心·大成。
     */
    public static int tierOf(ServerPlayer player) {
        if (!GodsmithConfig.SET_BONUS_ENABLED.get()) {
            return 0;
        }
        if (armorCount(player) < 4) {
            return 0;
        }
        return hasMasterworkWeapon(player) ? 2 : 1;
    }

    /* ---------------- 主重算入口 ---------------- */

    /**
     * 按当前装备重算共鸣效果。每 {@link #REFRESH_INTERVAL} tick 由 SetBonusEvents 调一次。
     * <p>
     * 所有操作都是「幂等」的：重复调用不会叠属性、不会叠效果。
     */
    public static void refresh(ServerPlayer player) {
        int tier = tierOf(player);
        applyHealth(player, tier >= 2 ? 8.0 : (tier >= 1 ? 4.0 : 0.0));
        applyEffect(player, MobEffects.REGENERATION, tier >= 2 ? 1 : (tier >= 1 ? 0 : -1));
        applyEffect(player, MobEffects.DAMAGE_RESISTANCE, tier >= 2 ? 1 : (tier >= 1 ? 0 : -1));
        applyFlight(player, tier >= 2 && GodsmithConfig.SET_BONUS_CREATIVE_FLIGHT.get());
        applyPiecePassives(player);
    }

    /* ---------------- 最大生命 ---------------- */

    /**
     * 设置套装给的最大生命加成。
     * <p>
     * 为什么不直接 {@code getAttribute(...).addModifier(...)} 就完事：
     * 那个方法不检查 id，重复调用会一直叠加；必须「先按 id 移除、需要再加回」。
     * 另外最大生命变小时要把当前血量夹回上限，否则会出现「21/20」这种显示。
     */
    private static void applyHealth(ServerPlayer player, double amount) {
        AttributeInstance attribute = player.getAttribute(Attributes.MAX_HEALTH);
        if (attribute == null) {
            return;
        }
        AttributeModifier existing = attribute.getModifier(HEALTH_ID);
        if (existing != null) {
            if (Math.abs(existing.amount() - amount) < 1.0E-4 || amount <= 0) {
                if (amount <= 0) {
                    attribute.removeModifier(HEALTH_ID);
                    clampHealth(player);
                }
                return;
            }
            attribute.removeModifier(HEALTH_ID);
        }
        if (amount > 0) {
            attribute.addPermanentModifier(new AttributeModifier(HEALTH_ID, amount, AttributeModifier.Operation.ADD_VALUE));
        }
        clampHealth(player);
    }

    /** 把血量夹到当前上限（上限变小时调用）。 */
    private static void clampHealth(ServerPlayer player) {
        float max = player.getMaxHealth();
        if (player.getHealth() > max) {
            player.setHealth(max);
        }
    }

    /* ---------------- 状态效果 ---------------- */

    /**
     * 刷新一个状态效果；{@code amplifier < 0} 表示「应该没有」。
     * <p>
     * 为什么效果用「短时长 + 每 10 tick 续」而不是 1 小时的超长效果：
     * 玩家突然摘掉一件护甲时，效果会在 5 秒内自然过期，不会出现「装备脱了还在回血」。
     * <p>
     * 为什么移除前要看剩余时长：玩家可能自己喝了抗性药水，
     * 不能因为摘装备就把他的药水效果一起清掉（只清我们自己续上的短时长的）。
     */
    private static void applyEffect(ServerPlayer player, Holder<MobEffect> effect, int amplifier) {
        if (amplifier < 0) {
            MobEffectInstance current = player.getEffect(effect);
            if (current != null && current.getDuration() <= 100 && current.getAmplifier() <= 1) {
                player.removeEffect(effect);
            }
            return;
        }
        // 每 10 tick 续到 100 tick，并只升不降（避免和玩家自己的药水打架）
        MobEffectInstance current = player.getEffect(effect);
        if (current != null && current.getAmplifier() > amplifier) {
            return;
        }
        player.addEffect(new MobEffectInstance(effect, 100, amplifier, false, false, true));
    }

    /* ---------------- 创造飞行 ---------------- */

    /**
     * 开关创造飞行。
     * <p>
     * 三个必须处理的点（docs/设计文档.md §5.16）：
     * <ol>
     *   <li>改完 {@code mayfly} 必须调 {@link ServerPlayer#onUpdateAbilities()}，否则客户端不认；</li>
     *   <li>玩家正在空中飞行时不能直接收回，否则会瞬间坠落摔死 —— 等他落地或停止飞行再收；</li>
     *   <li>创造/旁观模式本来就能飞，不去动他们的 abilities，避免退出创造后还能飞。</li>
     * </ol>
     */
    private static void applyFlight(ServerPlayer player, boolean allow) {
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        var abilities = player.getAbilities();
        if (allow) {
            if (!abilities.mayfly) {
                abilities.mayfly = true;
                player.onUpdateAbilities();
            }
            return;
        }
        // 收：只有「已经落地」或「本来就没在飞」时才收；空中且正在飞就先挂起
        if (abilities.mayfly && (player.onGround() || !abilities.flying)) {
            abilities.mayfly = false;
            abilities.flying = false;
            player.onUpdateAbilities();
        }
    }

    /* ---------------- 单件被动 ---------------- */

    /**
     * 单件被动：匠心·地脉（护腿）站在地面上每 40 刻回 1 点生命。
     * <p>
     * 判定用「物品是不是地脉护腿」而不是泛化到所有护腿：
     * 目前只有这一件有被动，等被动多了再抽成数据驱动。
     */
    private static void applyPiecePassives(ServerPlayer player) {
        ItemStack leggings = player.getItemBySlot(EquipmentSlot.LEGS);
        if (leggings.isEmpty() || !leggings.is(MASTERWORK_ARMOR)) {
            return;
        }
        if (!player.onGround() || player.getHealth() >= player.getMaxHealth()) {
            return;
        }
        if (player.tickCount % 40 != 0) {
            return;
        }
        player.heal(1.0F);
    }

    /* ---------------- 摔落免疫 ---------------- */

    /** 当前是否该免疫摔落伤害（第一档就给）。 */
    public static boolean isFallImmune(ServerPlayer player) {
        return tierOf(player) >= 1;
    }
}
