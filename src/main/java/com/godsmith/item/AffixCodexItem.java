package com.godsmith.item;

import com.godsmith.affix.AffixManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 书灵：一个词条的「实物化」，右键把它打进副手的那件装备。
 * <p>
 * 【为什么是一个物品类而不是 32 个类】
 * 32 个书灵除了「写进哪条词条」完全一样，所以用一个类 + 构造时传词条 id，
 * 注册时循环注册 32 个 id（见 {@code ModItems#registerAffixCodexes}）。
 * 这样加一条词条只要在表里加一行，不用再写类。
 * <p>
 * 【为什么用副手】
 * 主手拿着书灵右键时，唯一「明确指向一件物品」的方式就是副手。
 * 做成「右键空气 → 弹 GUI 选物品」要多写一个菜单和一个界面，收益与成本不成比例。
 */
public class AffixCodexItem extends Item {

    /** 这本书记载的词条 id，例如 {@code godsmith:lifesteal}。 */
    private final ResourceLocation affixId;

    /** 书灵的稀有度（决定贴图与名字颜色），与词条自身的稀有度保持一致。 */
    private final int tintColor;

    public AffixCodexItem(ResourceLocation affixId, int tintColor, Properties properties) {
        super(properties);
        this.affixId = affixId;
        this.tintColor = tintColor;
    }

    public ResourceLocation affixId() {
        return this.affixId;
    }

    /**
     * 右键：把词条写进副手物品。
     * <p>
     * 所有判断都在服务端做（客户端只负责挥手的动画），
     * 因为「背包里有什么」是服务端权威数据，客户端判断会和服端不一致。
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            // 客户端：返回 SUCCESS 才会播放「使用物品」的手臂摆动
            return InteractionResultHolder.success(player.getItemInHand(hand));
        }

        ItemStack codex = player.getItemInHand(hand);
        ItemStack target = player.getOffhandItem();

        // 1) 副手必须拿着东西
        if (target.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.godsmith.codex.no_target")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.consume(codex);
        }
        // 2) 只能打在有耐久、且在 affixable 标签里的装备上
        if (!AffixManager.isAffixable(target)) {
            player.displayClientMessage(Component.translatable("message.godsmith.codex.not_affixable")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.consume(codex);
        }
        // 3) 同一条词条不能重复打
        if (AffixManager.hasAffix(target, this.affixId)) {
            player.displayClientMessage(Component.translatable("message.godsmith.codex.duplicate")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.consume(codex);
        }
        // 4) 词条位满了
        if (AffixManager.getAffixes(target).size() >= AffixManager.MAX_AFFIXES) {
            player.displayClientMessage(Component.translatable("message.godsmith.codex.full")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.consume(codex);
        }

        // 5) 写入词条 + 立刻按「原始属性 + 强化 + 词条」重建属性组件
        AffixManager.addAffix(target, this.affixId);
        AffixManager.refreshAttributes(target, level.registryAccess());

        // 6) 消耗一本；创造模式不消耗，方便调试
        if (!player.getAbilities().instabuild) {
            codex.shrink(1);
        }
        player.displayClientMessage(Component.translatable("message.godsmith.codex.applied",
                Component.translatable("affix.godsmith." + this.affixId.getPath())
                        .withStyle(style -> style.withColor(this.tintColor))), true);
        return InteractionResultHolder.consume(codex);
    }

    /**
     * 书灵的 tooltip：①这条词条做什么（与装备上那行深灰解释同一套文案）；②怎么用。
     * <p>
     * 【为什么直接拼翻译键、不查词条注册表】
     * 词条是数据包注册表，客户端在「注册表还没同步」的时刻（比如刚进世界的物品栏渲染）查不到，
     * 而翻译键 {@code affix.godsmith.<id>.desc} 与 {@code .name} 在 lang 里总是存在的，
     * 拼键永远不会因为注册表为空而显示成一串 key。数据包删掉某条词条时最多显示成键名，不会崩。
     */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        // ① 词条名（按档位染色，和装备上看到的颜色一致）
        tooltip.add(Component.translatable("affix.godsmith." + this.affixId.getPath())
                .withStyle(style -> style.withColor(this.tintColor)));
        // ② 这条词条能干什么（深灰，与装备 tooltip 的解释行同色 #555555）
        tooltip.add(Component.translatable("affix.godsmith." + this.affixId.getPath() + ".desc")
                .withStyle(style -> style.withColor(AffixManager.COLOR_DESCRIPTION)));
        // ③ 用法提示
        tooltip.add(Component.translatable("tooltip.godsmith.codex.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
