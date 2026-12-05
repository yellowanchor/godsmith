package com.godsmith.menu;

import com.godsmith.registry.ModDataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 神匠版的锻造台菜单。
 * <p>
 * 存在的唯一理由：原版 {@link SmithingMenu#onTake} 会把「模板槽、装备槽、催化剂槽」三格各扣 1 个，
 * 而按用户要求，用神匠模板刷新词条时<b>只该消耗一个模板</b>（装备是换了个词条继续用，催化剂暂时不动）。
 * <p>
 * 所以这里覆盖 {@code onTake}：只对「神匠配方产出的物品」（带 PENDING_AFFIX_ROLL 标记）走精简版扣费，
 * 其它配方（原版盔甲纹饰等）原样交给父类，行为完全不改。
 */
public class GodsmithSmithingMenu extends SmithingMenu {
    /*
     * 【类说明】神匠版锻造台菜单（只扣模板）。
     * 两个构造器分别对应：
     *   1) 锻造锤右键打开的界面 —— 没有真实方块位置（ContainerLevelAccess.NULL）
     *   2) 玩家右键原版锻造台 —— 带真实方块位置，关界面时原版会自动把 3 格吐在台子上
     */

    public GodsmithSmithingMenu(int windowId, Inventory playerInventory) {
        super(windowId, playerInventory);
    }

    public GodsmithSmithingMenu(int windowId, Inventory playerInventory, ContainerLevelAccess access) {
        super(windowId, playerInventory, access);
    }

    @Override
    /** 取走成品时调用：神匠配方只扣模板+装备，原版配方原样交给父类。 */

    protected void onTake(Player player, ItemStack stack) {
        boolean isAffixRecipe = stack.has(ModDataComponents.PENDING_AFFIX_ROLL.get());
        if (!isAffixRecipe) {
            // 非神匠配方（原版盔甲纹饰等）：保持原版行为
            super.onTake(player, stack);
            return;
        }

        // 只扣「模板」和「装备」，催化剂槽（槽 2）不动：
        // 装备必须扣，因为结果是它的副本，不扣会复制物品；玩家视角上装备没消失，只是换了词条回到手里。
        stack.onCraftedBy(player.level(), player, stack.getCount());
        this.resultSlots.awardUsedRecipes(player,
                List.of(this.inputSlots.getItem(0), this.inputSlots.getItem(1)));
        shrinkSlot(0);
        shrinkSlot(1);
        this.access.execute((level, pos) -> level.levelEvent(1044, pos, 0));
    }

    private void shrinkSlot(int slot) {
        ItemStack stack = this.inputSlots.getItem(slot);
        if (!stack.isEmpty()) {
            stack.shrink(1);
            this.inputSlots.setItem(slot, stack);
        }
    }
}
