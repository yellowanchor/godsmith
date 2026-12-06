package com.godsmith.test;

import com.godsmith.Godsmith;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;

/**
 * 客户端探针：材料 tooltip 的三行能不能真的翻译出来。
 * <p>
 * 为什么不靠「截图看 tooltip」：截图要鼠标悬停、窗口有焦点，自动化不稳；
 * 这里直接调 tooltip 用的同一个方法，把三行的「翻译后字符串」打出来——
 * 只要不等于翻译键、且长度合理，就说明 lang 词条真的加载了。
 * <p>
 * 日志仍走 ASCII 前缀 {@code [M2A]}：日志文件里的中文会被控制台编码替换成 U+FFFD。
 */
@EventBusSubscriber(modid = Godsmith.MODID, value = Dist.CLIENT)
public final class MaterialTooltipProbe {

    private static int ticks;
    private static boolean done;

    private MaterialTooltipProbe() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (done || !TestMode.isAutoSelfTest()) {
            return;
        }
        if (++ticks < 120) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        done = true;
        try {
            ItemStack iron = new ItemStack(Items.IRON_INGOT);
            List<Component> lines = com.godsmith.event.ModEvents.materialPanel(
                    minecraft.player.registryAccess(), iron);
            Godsmith.LOGGER.info("[M2A] tooltip lines={} tierResolved={} descResolved={}",
                    lines.size(),
                    lines.isEmpty() ? false : !lines.get(0).getString().equals("tooltip.godsmith.material.tier"),
                    lines.size() < 3 ? false : !lines.get(2).getString().startsWith("material.godsmith."));
            // 标签过滤谓词：F3+H 下的 "Item Tags:" / "Block Tags:" / 中文「方块标签」都要认成标题，
            // 普通说明文字（比如我们的「特性：…」）不能被误判掉。
            //
            // 火盆模型烘焙探针：方块模型只要有一个元素写错（字段名、UV、1.21.1 不认识的 render_type），
            // 整份模型就会烘焙成空壳，游戏里表现为「看不见、点不中」。这里直接数烘焙出的 quad：
            // quads=0 ⇒ 模型没烘出来（和「材质难看」是两件事）。
            var brazierModel = minecraft.getModelManager().getModel(
                    new net.minecraft.client.resources.model.ModelResourceLocation(
                            net.minecraft.resources.ResourceLocation.parse("godsmith:ember_brazier"), ""));
            int brazierQuads = brazierModel.getQuads(null, null,
                    net.minecraft.util.RandomSource.create(42L),
                    net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null).size();
            Godsmith.LOGGER.info("[M2B] brazier-model quads={} gui3d={}", brazierQuads, brazierModel.isGui3d());
            var brazierState = com.godsmith.registry.ModBlocks.EMBER_BRAZIER.get().defaultBlockState();
            var brazierTypes = brazierModel.getRenderTypes(brazierState,
                    net.minecraft.util.RandomSource.create(42L),
                    net.neoforged.neoforge.client.model.data.ModelData.EMPTY);
            Godsmith.LOGGER.info("[M2B] brazier-rendertype cutout={} layers={}",
                    brazierTypes.contains(net.minecraft.client.renderer.RenderType.cutout()),
                    brazierTypes);

            // 锈铁链的模型烘焙探针：直接问方块渲染器「这个状态用哪个烘焙模型」，
            // 再按六个方向累加 quad —— 元素模型的面都带方向，getQuads(null) 只返回「无剔除面」，
            // 单传 null 很容易误判成 quads=0（这条踩过一次）。
            var chainState = com.godsmith.registry.ModBlocks.DECOR_BLOCKS.get("rusted_chain").get().defaultBlockState();
            var chainModel = minecraft.getBlockRenderer().getBlockModel(chainState);
            // 无剔除面（north/south 两张 face 没有 cullface）只出现在 direction=null 那一组里；
            // 六向累加只数得到「有 cullface 的面」，所以两个数都要打，缺一个就会误判成 quads=0。
            int chainQuads = chainModel.getQuads(chainState, null,
                    net.minecraft.util.RandomSource.create(7L),
                    net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null).size();
            int chainDirQuads = 0;
            for (var dir : net.minecraft.core.Direction.values()) {
                chainDirQuads += chainModel.getQuads(chainState, dir,
                        net.minecraft.util.RandomSource.create(7L),
                        net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null).size();
            }
            var chainTypes = chainModel.getRenderTypes(chainState,
                    net.minecraft.util.RandomSource.create(7L),
                    net.neoforged.neoforge.client.model.data.ModelData.EMPTY);
            Godsmith.LOGGER.info("[M2B] chain-model unculled={} dirsum={} cutout={} gui3d={}", chainQuads, chainDirQuads,
                    chainTypes.contains(net.minecraft.client.renderer.RenderType.cutout()), chainModel.isGui3d());

        Godsmith.LOGGER.info("[M2A] tag-filter item={} block={} zh={} entity={} lore={}",
                    com.godsmith.client.TooltipTagFilter.isTagHeader("Item Tags:"),
                    com.godsmith.client.TooltipTagFilter.isTagHeader("Block Tags:"),
                    com.godsmith.client.TooltipTagFilter.isTagHeader("方块标签"),
                    com.godsmith.client.TooltipTagFilter.isTagHeader("Entity Tags:"),
                    com.godsmith.client.TooltipTagFilter.isTagHeader("特性：可渗碳"));
            ItemStack stone = new ItemStack(Items.STONE);
            Godsmith.LOGGER.info("[M2A] tooltip stone lines={}",
                    com.godsmith.event.ModEvents.materialPanel(
                            minecraft.player.registryAccess(), stone).size());

            // 排序探针：用 F3+H（TooltipFlag.ADVANCED）跑一遍真正的 getTooltipLines，
            // 确认 0=物品名、1=品级、2=特性、3=描述，调试信息（id / N 个组件 / 标签）排在面板之后。
            // 这条就是为了防「面板跑到 `6 个组件` 下面」那类回归——只测 materialPanel() 是测不出来的。
            ItemStack rod = new ItemStack(Items.BLAZE_ROD);
            List<Component> advanced = rod.getTooltipLines(
                    net.minecraft.world.item.Item.TooltipContext.of(minecraft.level),
                    minecraft.player,
                    net.minecraft.world.item.TooltipFlag.Default.ADVANCED);
            Godsmith.LOGGER.info("[M2A] tooltip order index1Tier={} index2Traits={} name={} second={}",
                    advanced.size() > 1 && advanced.get(1).getString().startsWith("品级"),
                    advanced.size() > 2 && advanced.get(2).getString().startsWith("特性"),
                    advanced.isEmpty() ? "-" : advanced.get(0).getString(),
                    advanced.size() > 1 ? advanced.get(1).getString() : "-");

            // 占位符探针：lang 里写 {0}/{1}/{} 是不会被替换的（Minecraft 用 String.format），
            // 玩家会看到字面的「{}」。这里真的渲染一次，确认参数填进去了、且没有残留的花括号。
            String formed = Component.translatable("message.godsmith.furnace_formed", "三级", 3).getString();
            String codex = Component.translatable("message.godsmith.codex.applied",
                    Component.translatable("affix.godsmith.sharp")).getString();
            String failed = Component.translatable("message.godsmith.anvil_failed", "优品", 85).getString();
            Godsmith.LOGGER.info("[M2A] placeholder formedOk={} codexOk={} percentOk={} braces={}",
                    formed.contains("三级") && formed.contains("Lv.3"),
                    codex.contains("锋利"),
                    failed.contains("85%"),
                    formed.contains("{") || codex.contains("{") || failed.contains("{"));
        } catch (Throwable t) {
            Godsmith.LOGGER.error("[M2A] tooltip probe crashed", t);
        }
    }
}
