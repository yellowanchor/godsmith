"""给 ModEvents 加上「右键原版锻造台 → 打开神匠版锻造台菜单」的拦截。"""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
p = ROOT / "src/main/java/com/godsmith/event/ModEvents.java"
text = p.read_text(encoding="utf-8")

old_imports = "import net.minecraft.network.chat.Component;\nimport net.minecraft.world.entity.player.Player;\nimport net.minecraft.world.item.ItemStack;"
new_imports = """import com.godsmith.menu.GodsmithSmithingMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;"""
assert old_imports in text
text = text.replace(old_imports, new_imports, 1)

old_imports2 = "import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;"
new_imports2 = """import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;"""
assert old_imports2 in text
text = text.replace(old_imports2, new_imports2, 1)

method = '''
    /**
     * 右键原版锻造台时，改开神匠版锻造台菜单。
     * <p>
     * 目的：原版锻造台取物会一次扣掉模板、装备、催化剂三格各 1 个；
     * 换成 {@link GodsmithSmithingMenu} 后，神匠模板配方只扣模板（装备以新词条的形式回到手里），
     * 催化剂暂时不消耗。其它配方（原版盔甲纹饰）行为不变。
     * <p>
     * 潜行右键不拦截，避免影响「对着锻造台放方块」之类的操作。
     */
    @SubscribeEvent
    public static void onRightClickSmithingTable(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity().isShiftKeyDown()) {
            return;
        }
        if (!event.getLevel().getBlockState(event.getPos()).is(Blocks.SMITHING_TABLE)) {
            return;
        }
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
        if (!event.getLevel().isClientSide) {
            Player player = event.getEntity();
            player.openMenu(new SimpleMenuProvider(
                    (windowId, inventory, p) -> new GodsmithSmithingMenu(windowId, inventory,
                            ContainerLevelAccess.create(event.getLevel(), event.getPos())),
                    Component.translatable("container.upgrade")));
        }
    }

}
'''

index = text.rstrip().rfind("}")
text = text[:index].rstrip() + "\n" + method
p.write_text(text, encoding="utf-8")
print("[ok] ModEvents 拦截器已加入")
