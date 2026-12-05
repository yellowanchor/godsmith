"""第四轮改动：保护护符 + 碎裂 + tooltip 重排 + 锻造台只消耗模板。

一次性脚本，改完即弃。用 python tools/patch_v4.py 运行（从仓库根目录）。
"""
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parent.parent
JAVA = ROOT / "src/main/java/com/godsmith"


def edit(path, old, new, count=1):
    p = pathlib.Path(path)
    text = p.read_text(encoding="utf-8")
    if old not in text:
        raise SystemExit(f"[miss] {p}: {old[:60]!r}")
    text = text.replace(old, new, count)
    p.write_text(text, encoding="utf-8")
    print(f"[ok] {p.relative_to(ROOT)}")


# ------------------------------------------------------------------ AffixManager
am = JAVA / "affix/AffixManager.java"
edit(am, "    /** 强化上限。 */\n    public static final int MAX_REFINEMENT = 5;",
     "    /** 强化上限。 */\n    public static final int MAX_REFINEMENT = 20;\n\n"
     "    /** 名字不染色时的返回值。 */\n    public static final int COLOR_DEFAULT = -1;")

# 名字颜色分级
edit(am, "    // ---------------------------------------------------------------- 读写",
     """    /**
     * 强化等级对应的名字颜色（RGB）。0 级不染色。
     * <p>
     * 1-4 绿、5-9 蓝、10-15 紫、16-18 橙、18 以上红——和用户给的分档一致。
     */
    public static int nameColor(int level) {
        if (level <= 0) {
            return COLOR_DEFAULT;
        }
        if (level <= 4) {
            return 0x55FF55;
        }
        if (level <= 9) {
            return 0x5555FF;
        }
        if (level <= 15) {
            return 0xFF55FF;
        }
        if (level <= 18) {
            return 0xFFAA00;
        }
        return 0xFF5555;
    }

    // ---------------------------------------------------------------- 读写""")

# tooltip：名字行染色 + 追加强化等级，词条紧随其后
old_tooltip = am.read_text(encoding="utf-8")
start = old_tooltip.index("    public static void appendTooltip(")
end = old_tooltip.index("    private static String formatAmount(")
new_tooltip = '''    public static void appendTooltip(ItemStack stack, HolderLookup.Provider registries, java.util.List<Component> tooltip) {
        int level = getRefinement(stack);
        int color = nameColor(level);

        // 1) 物品名那一行：按强化等级染色，并在名字后面接上「强化等级 +N」
        if (!tooltip.isEmpty()) {
            Component name = tooltip.get(0);
            if (color != COLOR_DEFAULT) {
                name = name.copy().withStyle(style -> style.withColor(color));
            }
            if (level > 0) {
                name = name.copy()
                        .append(Component.literal(" "))
                        .append(Component.translatable("tooltip.godsmith.refinement", level)
                                .withStyle(style -> style.withColor(color == COLOR_DEFAULT ? 0xAAAAAA : color)));
            }
            tooltip.set(0, name);
        }

        // 2) 词条：紧贴名字下方
        java.util.List<Component> affixLines = new java.util.ArrayList<>();
        java.util.List<ResourceLocation> affixes = getAffixes(stack);
        if (!affixes.isEmpty()) {
            HolderLookup.RegistryLookup<Affix> lookup = registries.lookupOrThrow(REGISTRY_KEY);
            for (ResourceLocation id : affixes) {
                Affix affix = lookup.get(ResourceKey.create(REGISTRY_KEY, id))
                        .map(Holder.Reference::value)
                        .orElse(null);
                if (affix == null) {
                    continue;
                }
                // 第一条加成和词条名写在同一行：「锋利 +2」
                if (!affix.modifiers().isEmpty()) {
                    AffixModifier first = affix.modifiers().get(0);
                    affixLines.add(Component.translatable("tooltip.godsmith.affix_line",
                                    affix.displayName(), formatAmount(first.amount()))
                            .withStyle(ChatFormatting.AQUA));
                    for (int i = 1; i < affix.modifiers().size(); i++) {
                        AffixModifier extra = affix.modifiers().get(i);
                        affixLines.add(Component.translatable("tooltip.godsmith.affix_extra",
                                        formatAmount(extra.amount()),
                                        Component.translatable(extra.attributeKey()))
                                .withStyle(ChatFormatting.GRAY));
                    }
                } else {
                    affixLines.add(affix.displayName());
                }
            }
        }
        tooltip.addAll(1, affixLines);

        if (stack.has(ModDataComponents.PENDING_AFFIX_ROLL.get())) {
            tooltip.add(Component.translatable("tooltip.godsmith.pending").withStyle(ChatFormatting.GOLD));
        }
    }

'''
am.write_text(old_tooltip[:start] + new_tooltip + old_tooltip[end:], encoding="utf-8")
print("[ok] tooltip 重排")

# ------------------------------------------------------------------ ModItems 护符
edit(JAVA / "registry/ModItems.java",
     '    /** 锻造锤：右键打开原版锻造台界面。 */',
     '''    /** 保护护符：强化失败导致装备碎裂时，替装备挡一次（消耗 1 个）。 */
    public static final DeferredItem<Item> PROTECTION_CHARM =
            ITEMS.registerSimpleItem("protection_charm",
                    new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    /** 锻造锤：右键打开原版锻造台界面。 */''')

# ------------------------------------------------------------------ EnhancementMenu
em = JAVA / "menu/EnhancementMenu.java"
edit(em, "    public static final int SLOT_EQUIPMENT = 0;\n    public static final int SLOT_MATERIAL = 1;\n    public static final int SLOT_RESULT = 2;",
     "    public static final int SLOT_EQUIPMENT = 0;\n    public static final int SLOT_MATERIAL = 1;\n"
     "    public static final int SLOT_CHARM = 2;\n    public static final int SLOT_RESULT = 3;")

edit(em, "    private static final float[] REFINE_CHANCE = {1.0F, 0.9F, 0.8F, 0.65F, 0.5F};",
     """    private static final float[] REFINE_CHANCE = {
            1.0F, 0.9F, 0.8F, 0.65F, 0.5F,
            0.45F, 0.4F, 0.35F, 0.3F, 0.25F,
            0.22F, 0.2F, 0.18F, 0.16F, 0.14F,
            0.12F, 0.1F, 0.09F, 0.08F, 0.07F};

    /** 从 +9 开始，强化失败有概率直接把装备打碎。 */
    public static final int BREAK_FROM_LEVEL = 9;

    /** 各等级「失败后碎裂」的概率，下标是当前等级。 */
    private static final float[] BREAK_CHANCE = {
            0.0F, 0.0F, 0.0F, 0.0F, 0.0F,
            0.0F, 0.0F, 0.0F, 0.0F, 0.10F,
            0.12F, 0.15F, 0.18F, 0.22F, 0.26F,
            0.30F, 0.35F, 0.40F, 0.50F, 0.60F};""")

edit(em, "    private static final int PLAYER_INV_START = 3;\n    private static final int PLAYER_INV_END = 39;",
     "    private static final int PLAYER_INV_START = 4;\n    private static final int PLAYER_INV_END = 40;")

edit(em, "        this(windowId, playerInventory, new SimpleContainer(2), ContainerLevelAccess.NULL);",
     "        this(windowId, playerInventory, new SimpleContainer(3), ContainerLevelAccess.NULL);")

edit(em, "        this.addSlot(new Slot(this.resultSlots, 0, 134, 30) {",
     """        // 保护护符槽：放进去后失败碎裂会先消耗它，装备不碎
        this.addSlot(new Slot(container, SLOT_CHARM, 17, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.PROTECTION_CHARM.get());
            }
        });
        this.addSlot(new Slot(this.resultSlots, 0, 134, 30) {""")

# 碎裂概率工具方法
edit(em, "    /**\n     * 服务端：读条走完就掷一次成功率",
     """    /** 当前等级失败后碎裂的概率（未到 9 级恒为 0）。 */
    public static float breakChance(int currentLevel) {
        if (currentLevel < BREAK_FROM_LEVEL) {
            return 0.0F;
        }
        int index = Math.min(BREAK_CHANCE.length - 1, currentLevel);
        return BREAK_CHANCE[index];
    }

    /**
     * 服务端：读条走完就掷一次成功率""")

# 失败分支：插入碎裂判定
edit(em, """        } else {
            this.player.displayClientMessage(
                    Component.translatable("message.godsmith.refine_failed",
                            Math.round(refineChance(level) * 100.0F)), true);
        }
        this.resultSlots.setItem(0, result);""",
     """        } else {
            this.player.displayClientMessage(
                    Component.translatable("message.godsmith.refine_failed",
                            Math.round(refineChance(level) * 100.0F)), true);

            // 9 级以后，失败有概率把装备打碎；有保护护符就先消耗护符
            if (this.player.getRandom().nextFloat() < breakChance(level)) {
                if (this.container.getItem(SLOT_CHARM).is(ModItems.PROTECTION_CHARM.get())) {
                    this.container.removeItem(SLOT_CHARM, 1);
                    this.container.setChanged();
                    this.player.displayClientMessage(
                            Component.translatable("message.godsmith.charm_used"), true);
                } else {
                    this.container.removeItem(SLOT_EQUIPMENT, 1);
                    this.container.setChanged();
                    this.progress = 0;
                    this.player.displayClientMessage(
                            Component.translatable("message.godsmith.refine_broken"), true);
                    this.resultSlots.setItem(0, ItemStack.EMPTY);
                    if (!this.player.level().isClientSide) {
                        super.broadcastChanges();
                    }
                    return;
                }
            }
        }
        this.resultSlots.setItem(0, result);""")

# quickMoveStack 里的槽位范围：结果槽 3，材料/装备 0-1
edit(em, "        } else if (!this.moveItemStackTo(stack, SLOT_EQUIPMENT, SLOT_MATERIAL + 1, false)) {",
     "        } else if (!this.moveItemStackTo(stack, SLOT_EQUIPMENT, SLOT_CHARM + 1, false)) {")
edit(em, "                int from = index >= 30 ? 3 : 30;\n                int to = index >= 30 ? 30 : PLAYER_INV_END;",
     "                int from = index >= 31 ? 4 : 31;\n                int to = index >= 31 ? 31 : PLAYER_INV_END;")

print("[done] patch_v4")
