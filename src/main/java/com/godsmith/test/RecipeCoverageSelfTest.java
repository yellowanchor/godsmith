package com.godsmith.test;

import com.godsmith.Godsmith;
import com.godsmith.block.MaterialFurnaceCoreBlock;
import com.godsmith.block.MaterialFurnaceCoreBlockEntity;
import com.godsmith.config.GodsmithConfig;
import com.godsmith.recipe.MaterialFurnaceRecipe;
import com.godsmith.registry.ModItems;
import com.godsmith.registry.ModRecipeTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 日程第 5 条：**全量合成 / 锻造清单**的机器自检。
 * <p>
 * 它证明的不是「JSON 文件存在」，而是四件更硬的事：
 * <ol>
 *   <li>新增的 28 条工作台配方都真的注册进了 {@code RecipeManager}（id 能查到）；</li>
 *   <li>它们**摆得出来**——按配方自己的样子把材料放进 3×3 网格，{@code recipe.matches} 必须为真
 *       （只查 JSON 存在会漏掉「pattern 里用了不存在的键」这类错误）；</li>
 *   <li>强化石的战利品链完整：箱子表 + 6 个注入修饰器 + 全局登记表都在包内；</li>
 *   <li>言灵这条唯一货币真的有产出路径：临时把「炉渣 0% / 言灵 100%」调成确定事件，
 *       跑一次回炉，产物槽里必须出现言灵（跑完恢复原配置）。</li>
 * </ol>
 * 日志统一 {@code [M6]} 前缀（ASCII），因为游戏日志里的中文会被替换成 U+FFFD，没法 grep。
 */
@EventBusSubscriber(modid = Godsmith.MODID)
public final class RecipeCoverageSelfTest {

    private static boolean done;

    /** 本批新增、必须在工作台里摆得出来的配方（25 本书灵 + 3 个机器/护符）。 */
    private static final String[] NEW_RECIPES = {
            // 机器与护符
            "material_furnace_core", "forge_anvil", "protection_charm",
            // 书灵：每档各取一个代表（普通/稀有/珍稀/史诗/传说）
            "sharp_codex", "toughness_codex", "bulwark_codex", "luck_codex", "titan_codex",
            // 其余书灵只验「配方注册存在」，不逐个摆网格（同一套 shapeless 结构）
            "keen_codex", "lightfoot_codex", "swiftstrike_codex", "sturdy_codex",
            "reach_codex", "steadfast_codex", "sure_grip_codex", "vitality_codex", "warding_codex",
            "accurate_codex", "fleet_codex", "scavenger_codex", "tenacious_codex",
            "executioner_codex", "juggernaut_codex", "swift_codex", "tempered_codex",
            "colossus_codex", "tempest_codex", "ward_of_gods_codex",
    };

    private RecipeCoverageSelfTest() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() < 300) { // 晚于 [M2A](160) / [M4](240)，避免抢同一个刻
            return;
        }
        done = true;
        ServerPlayer player = server.getPlayerList().getPlayers().isEmpty()
                ? null : server.getPlayerList().getPlayers().get(0);
        if (player == null) {
            Godsmith.LOGGER.info("[M6] recipes skipped (no player)");
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        try {
            boolean registered = checkRegistered(server);
            boolean playable = checkPlayable(server, level);
            boolean loot = checkLootChain();
            boolean essence = checkEssenceByproduct(level, player);
            boolean ok = registered && playable && loot && essence;
            Godsmith.LOGGER.info("[M6] recipes result ok={} registered={} playable={} loot={} essence={}",
                    ok, registered, playable, loot, essence);
        } catch (Throwable t) {
            Godsmith.LOGGER.error("[M6] recipes crashed: {}", t.toString());
        }
    }

    /** ① 28 条配方都能按 id 从 RecipeManager 查到。 */
    private static boolean checkRegistered(MinecraftServer server) {
        int found = 0;
        for (String id : NEW_RECIPES) {
            ResourceLocation key = ResourceLocation.fromNamespaceAndPath(Godsmith.MODID, id);
            if (server.getRecipeManager().byKey(key).isPresent()) {
                found++;
            } else {
                Godsmith.LOGGER.warn("[M6] recipe missing id={}", id);
            }
        }
        Godsmith.LOGGER.info("[M6] recipe registered ok={} found={} total={}",
                found == NEW_RECIPES.length, found, NEW_RECIPES.length);
        return found == NEW_RECIPES.length;
    }

    /** ② 每条配方都「摆得出来」：按它自己的形状填满 3×3，matches 必须为真。 */
    private static boolean checkPlayable(MinecraftServer server, ServerLevel level) {
        int okCount = 0;
        int checked = 0;
        for (String id : NEW_RECIPES) {
            ResourceLocation key = ResourceLocation.fromNamespaceAndPath(Godsmith.MODID, id);
            var holder = server.getRecipeManager().byKey(key).orElse(null);
            if (holder == null || !(holder.value() instanceof CraftingRecipe crafting)) {
                continue;
            }
            checked++;
            List<ItemStack> grid = gridFor(holder.value());
            if (grid == null) {
                Godsmith.LOGGER.warn("[M6] recipe unbuildable id={} (unknown shape)", id);
                continue;
            }
            CraftingInput input = CraftingInput.of(3, 3, grid);
            boolean matches = crafting.matches(input, level);
            ItemStack out = crafting.getResultItem(level.registryAccess());
            if (matches && !out.isEmpty()) {
                okCount++;
            } else {
                Godsmith.LOGGER.warn("[M6] recipe not playable id={} matches={} out={}",
                        id, matches, out.getHoverName().getString());
            }
        }
        Godsmith.LOGGER.info("[M6] recipe playable ok={} ok={} checked={}",
                okCount == checked && checked > 0, okCount, checked);
        return okCount == checked && checked > 0;
    }

    /**
     * 按配方自身形状铺满 3×3 网格。
     * <p>
     * 有形状配方按 {@code rows×cols} 放在左上角（原版匹配会把整个图案在网格里平移，所以放左上就够）；
     * 无序配方按顺序塞进前面几格。取不到可用物品就返回 null（视为不可验证，不判失败）。
     */
    private static List<ItemStack> gridFor(net.minecraft.world.item.crafting.Recipe<?> recipe) {
        List<ItemStack> cells = new ArrayList<>(List.of());
        for (int i = 0; i < 9; i++) {
            cells.add(ItemStack.EMPTY);
        }
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        if (recipe instanceof ShapedRecipe shaped) {
            int w = shaped.getWidth();
            int h = shaped.getHeight();
            if (ingredients.size() != w * h) {
                return null;
            }
            for (int r = 0; r < h; r++) {
                for (int c = 0; c < w; c++) {
                    Ingredient ing = ingredients.get(r * w + c);
                    // 图案里的空格 = Ingredient.EMPTY = 这一格不放东西（不是「无法验证」）
                    if (ing.isEmpty()) {
                        continue;
                    }
                    ItemStack rep = representative(ing);
                    if (rep == null) {
                        return null;
                    }
                    cells.set(r * 3 + c, rep);
                }
            }
            return cells;
        }
        if (recipe instanceof ShapelessRecipe) {
            int slot = 0;
            for (Ingredient ing : ingredients) {
                if (ing.isEmpty()) {
                    continue;
                }
                ItemStack rep = representative(ing);
                if (rep == null || slot >= 9) {
                    return null;
                }
                cells.set(slot++, rep);
            }
            return cells;
        }
        return null;
    }

    private static ItemStack representative(Ingredient ing) {
        ItemStack[] items = ing.getItems();
        return items.length == 0 ? null : items[0].copy();
    }

    /** ③ 强化石战利品链：箱子表 + 6 个注入修饰器 + 全局登记表都在包内。 */
    private static boolean checkLootChain() {
        String[] chests = {"simple_dungeon", "abandoned_mineshaft", "stronghold_library",
                "wooden_mansion", "ancient_city", "end_city_treasure"};
        boolean table = exists("/data/godsmith/loot_table/chests/stone_loot.json");
        int mods = 0;
        for (String c : chests) {
            if (exists("/data/godsmith/loot_modifiers/stone_loot_" + c + ".json")) {
                mods++;
            }
        }
        String global = read("/data/neoforge/loot_modifiers/global_loot_modifiers.json");
        boolean registered = global != null && global.contains("godsmith:stone_loot_simple_dungeon");
        Godsmith.LOGGER.info("[M6] loot chain table={} modifiers={}/{} global={}",
                table, mods, chests.length, registered);
        return table && mods == chests.length && registered;
    }

    /** ④ 言灵（唯一货币）必须有产出：把回炉调成「必成功 + 必出言灵」，跑一次真回炉。 */
    private static boolean checkEssenceByproduct(ServerLevel level, ServerPlayer player) {
        int oldSlag = GodsmithConfig.SLAG_CHANCE.get();
        int oldEssence = GodsmithConfig.ESSENCE_CHANCE.get();
        boolean gave = false;
        BlockPos core = player.blockPosition().offset(10, 0, 0);
        try {
            // 找一条回炉配方当样本（回炉配方一定带 mode=refine）
            RecipeHolder<MaterialFurnaceRecipe> sample = null;
            for (RecipeHolder<MaterialFurnaceRecipe> holder
                    : level.getRecipeManager().getAllRecipesFor(ModRecipeTypes.MATERIAL_FURNACE.get())) {
                if (holder.value().isRefine()) {
                    sample = holder;
                    break;
                }
            }
            if (sample == null) {
                Godsmith.LOGGER.warn("[M6] essence skipped (no refine recipe)");
                return false;
            }
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        level.setBlockAndUpdate(core.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            BlockState state = com.godsmith.registry.ModBlocks.MATERIAL_FURNACE_CORE.get().defaultBlockState();
            level.setBlockAndUpdate(core, state);
            if (!(level.getBlockEntity(core) instanceof MaterialFurnaceCoreBlockEntity furnace)) {
                Godsmith.LOGGER.warn("[M6] essence skipped (no block entity)");
                return false;
            }
            furnace.setTier(4);
            furnace.clearContent();
            furnace.toggleMode(); // melt → refine
            ItemStack in = representative(sample.value().input());
            ItemStack cat = representative(sample.value().catalyst());
            if (in == null) {
                Godsmith.LOGGER.warn("[M6] essence skipped (empty input ingredient)");
                return false;
            }
            furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_INPUT, in.copyWithCount(1));
            if (cat != null) {
                furnace.setItem(MaterialFurnaceCoreBlockEntity.SLOT_CATALYST, cat.copyWithCount(1));
            }
            // 确定化：不产出炉渣、必出言灵 —— 只在这段代码里改，finally 里立刻还原
            GodsmithConfig.SLAG_CHANCE.set(0);
            GodsmithConfig.ESSENCE_CHANCE.set(100);
            int ticks = sample.value().ticks() + 4;
            for (int i = 0; i < ticks; i++) {
                furnace.serverTick();
            }
            ItemStack out = furnace.getItem(MaterialFurnaceCoreBlockEntity.SLOT_OUTPUT);
            // 言灵按设计「掉在炉子前面」而不是进产物槽（一个槽塞不下两种物品），
            // 所以这里扫实体，不看槽位——否则会把「机制正常但断言看错地方」误判成 bug。
            var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(core).inflate(3.0),
                    e -> e.getItem().is(ModItems.WORD_SPIRIT.get()));
            gave = !drops.isEmpty();
            Godsmith.LOGGER.info("[M6] essence refine recipe={} out={} drops={} got={}",
                    sample.id(), out.getHoverName().getString(), drops.size(), gave);
        } catch (Throwable t) {
            Godsmith.LOGGER.error("[M6] essence check crashed: {}", t.toString());
        } finally {
            GodsmithConfig.SLAG_CHANCE.set(oldSlag);
            GodsmithConfig.ESSENCE_CHANCE.set(oldEssence);
            // 自检不留痕：把测试炉清干净（踩坑记录第 59 条）
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        level.setBlockAndUpdate(core.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            Godsmith.LOGGER.info("[CLEANUP] essence core_air={} at={},{},{}",
                    level.getBlockState(core).isAir(), core.getX(), core.getY(), core.getZ());
        }
        return gave;
    }

    private static boolean exists(String path) {
        try (var in = RecipeCoverageSelfTest.class.getResourceAsStream(path)) {
            return in != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static String read(String path) {
        try (var in = RecipeCoverageSelfTest.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }
}
