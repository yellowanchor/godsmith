"""给几个较大的类补成员级中文注释（按锚点插入，只插入一次）。"""

from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src" / "main" / "java" / "com" / "godsmith"

# (相对路径, 锚点行, 插在锚点前面的注释)
ITEMS = [
    # ---------------------------------------------------------------- AffixManager
    ("affix/AffixManager.java", "    private AffixManager() {",
     "/** 纯工具类：全部方法都是 static，不允许实例化。 */"),
    ("affix/AffixManager.java", "    public static final ResourceKey<Registry<Affix>> REGISTRY_KEY =",
     "/**\n     * 词条注册表键。\n     * <p>\n     * 数据包里的 JSON 必须放在 {@code data/<包命名空间>/godsmith/affix/} 下——注意是「双层」命名空间，\n     * 只写 {@code data/godsmith/affix/} 会静默不加载（不报错，但词条表是空的）。\n     */"),
    ("affix/AffixManager.java", "    public static int getRefinement(ItemStack stack) {",
     "/** 读强化等级，没有强化过就是 0。 */"),
    ("affix/AffixManager.java", "    public static void setRefinement(ItemStack stack, int level) {",
     "/** 写强化等级；<=0 时直接移除组件，省得背包里一堆「+0」。 */"),
    ("affix/AffixManager.java", "    public static List<ResourceLocation> getAffixes(ItemStack stack) {",
     "/** 读词条 ID 列表，没附过词条返回空列表。 */"),
    ("affix/AffixManager.java", "    public static void setAffixes(ItemStack stack, List<ResourceLocation> affixes) {",
     "/** 写词条列表；空列表就移除组件。 */"),
    ("affix/AffixManager.java", "    public static void addAffix(ItemStack stack, ResourceLocation affix) {",
     "/** 追加一条词条（去重、最多 MAX_AFFIXES 条），满员或重复返回 false。 */"),
    ("affix/AffixManager.java", "    public static boolean hasAffix(ItemStack stack, ResourceLocation affix) {",
     "/** 这件物品是否已经带了这条词条。 */"),
    ("affix/AffixManager.java", "    public static void refreshAttributes(ItemStack stack, HolderLookup.Provider registries) {",
     "/**\n     * 重算属性组件：先取「原始属性快照」，再叠加强化与词条。\n     * <p>\n     * 必须先有快照再算，否则每次刷新都在上一次结果上继续加，数值会指数膨胀。\n     */"),
    ("affix/AffixManager.java", "    private static String formatAmount(double amount) {",
     "/** 显示用数字：整数不带小数点，小数保留两位（0.04 不能显示成 +0.0）。 */"),
    ("affix/AffixManager.java", "    public static List<ResourceLocation> rollAffixes(ItemStack stack, HolderLookup.Provider registries,",
     "/** 按稀有度权重抽 count 条不重复的词条写进物品（不重算属性，由调用方决定）。 */"),

    # ---------------------------------------------------------------- EnhancementMenu
    ("menu/EnhancementMenu.java", "    public static final int SLOT_EQUIPMENT = 0;",
     "/** 槽位序号：0 = 装备，1 = 强化石，2 = 保护护符，3 = 成品（只读结果槽）。 */"),
    ("menu/EnhancementMenu.java", "    private static final int PLAYER_INV_START = 4;",
     "/** 玩家背包在 slots 列表里的范围 [4, 40)，shift 点击搬运用。 */"),
    ("menu/EnhancementMenu.java", "    private final Player player;",
     "/** 打开界面的玩家：掷骰、发提示都要用。 */"),
    ("menu/EnhancementMenu.java", "    private final Container container;",
     "/** 方块实体容器（3 格）或测试命令用的临时容器。 */"),
    ("menu/EnhancementMenu.java", "    private final ContainerLevelAccess access;",
     "/** 方块位置访问器；临时容器用 ContainerLevelAccess.NULL。 */"),
    ("menu/EnhancementMenu.java", "    private int progress;",
     "/** 当前读条进度（tick），由 tick() 推进。 */"),
    ("menu/EnhancementMenu.java", "    private boolean refining;",
     "/** 是否正在读条：点「开始强化」后为 true，结算或条件失效后回 false。 */"),
    ("menu/EnhancementMenu.java", "    public EnhancementMenu(int windowId, Inventory playerInventory) {",
     "/** 客户端构造：只建槽位与数据槽，真实内容由服务端同步过来。 */"),
    ("menu/EnhancementMenu.java", "    public void broadcastChanges() {",
     "/** 服务端每 tick 由 ServerPlayer 调：推进读条、结算、再同步槽位。 */"),
    ("menu/EnhancementMenu.java", "    public int getProgress() {",
     "/** 给界面画读条用：当前进度 tick 数。 */"),
    ("menu/EnhancementMenu.java", "    public int getProgressMax() {",
     "/** 给界面画读条用：总时长 tick 数。 */"),

    # ---------------------------------------------------------------- ModEvents
    ("event/ModEvents.java", "    private static boolean process(List<ItemStack> stacks, Player player) {",
     "/** 扫一组槽位，返回是否真有物品被改动（用来决定要不要同步背包）。 */"),
    ("event/ModEvents.java", "    private static boolean processOne(ItemStack stack, Player player) {",
     "/** 处理单个槽位：先结算锻造台的待掷骰，再补「天生词条」。 */"),

    # ---------------------------------------------------------------- GodsmithCommands
    ("command/GodsmithCommands.java", "    public static void onRegisterCommands(RegisterCommandsEvent event) {",
     "/** 注册 /godsmith 命令树：test（自检）、give（发测试装备）、menu（开强化台）。 */"),
    ("command/GodsmithCommands.java", "    private static int selfTest(CommandSourceStack source) {",
     "/** 自检主流程：造一把剑和一件胸甲，各跑一遍「掷词条 + 强化 + 重算属性 + tooltip」。 */"),
    ("command/GodsmithCommands.java", "    private static void testOne(CommandSourceStack source, ServerLevel level, ItemStack stack) {",
     "/** 对单个物品跑自检，并把属性组件与 tooltip 打印到日志。 */"),

    # ---------------------------------------------------------------- AffixSmithingRecipe
    ("recipe/AffixSmithingRecipe.java", "    private final Ingredient template;",
     "/** 三个原料：模板、被重铸的装备、催化材料。 */"),
    ("recipe/AffixSmithingRecipe.java", "    public AffixSmithingRecipe(Ingredient template, Ingredient base, Ingredient addition) {",
     "/** 由 JSON 反序列化时传进来的三原料。 */"),
    ("recipe/AffixSmithingRecipe.java", "    public boolean matches(SmithingRecipeInput input, Level level) {",
     "/** 只比对三个原料，不做任何「会随物品状态变化」的判断（原版取物时会二次调用它）。 */"),
    ("recipe/AffixSmithingRecipe.java", "    public ItemStack assemble(SmithingRecipeInput input, HolderLookup.Provider registries) {",
     "/** 生成「待掷骰」副本：先备份旧词条再清空，真正掷骰留到服务端结算。 */"),
    ("recipe/AffixSmithingRecipe.java", "    public ItemStack getResultItem(HolderLookup.Provider registries) {",
     "/** 界面预览用的占位结果：拿到手之前是空的。 */"),

    # ---------------------------------------------------------------- EnhancementTableScreen
    ("client/EnhancementTableScreen.java", "    private static final int BUTTON_X",
     "/** 「开始强化」按钮在界面内的位置与尺寸（相对 leftPos/topPos）。 */"),
    ("client/EnhancementTableScreen.java", "    public EnhancementTableScreen(EnhancementMenu menu, Inventory inventory, Component title) {",
     "/** 客户端创建界面实例（由 ClientSetup 的菜单工厂调用）。 */"),
    ("client/EnhancementTableScreen.java", "    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {",
     "/** 画底图、读条、开始按钮，再画每个槽位的小字标签。 */"),
    ("client/EnhancementTableScreen.java", "    private void renderSlotLabels(GuiGraphics graphics) {",
     "/** 在每个槽位上方画一行小字，说明这里放什么（护符/装备/强化石/成品）。 */"),
    ("client/EnhancementTableScreen.java", "    private void renderProgressBar(GuiGraphics graphics) {",
     "/** 读条画在箭头上，填满表示读条完成、成品已出。 */"),
    ("client/EnhancementTableScreen.java", "    private void renderStartButton(GuiGraphics graphics, int mouseX, int mouseY) {",
     "/** 画「开始强化」按钮；正在读条时显示「强化中…」并变暗。 */"),

    # ---------------------------------------------------------------- EnhancementTableBlockEntity
    ("block/EnhancementTableBlockEntity.java", "    private final NonNullList<ItemStack> items",
     "/** 三个槽的实际内容：0 装备、1 强化石、2 保护护符。 */"),
    ("block/EnhancementTableBlockEntity.java", "    public EnhancementTableBlockEntity(BlockPos pos, BlockState state) {",
     "/** 方块实体构造：由原版在放置方块时调用。 */"),
    ("block/EnhancementTableBlockEntity.java", "    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {",
     "/** 存盘：把三个槽写进方块实体的 NBT。 */"),
    ("block/EnhancementTableBlockEntity.java", "    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {",
     "/** 读盘：从 NBT 还原三个槽。 */"),
    ("block/EnhancementTableBlockEntity.java", "    public int getContainerSize() {",
     "/** 容器固定 3 格（装备、强化石、护符）。 */"),
    ("block/EnhancementTableBlockEntity.java", "    public boolean isEmpty() {",
     "/** 三格都空才算空容器。 */"),
    ("block/EnhancementTableBlockEntity.java", "    public ItemStack getItem(int slot) {",
     "/** 读槽位内容；越界返回空，避免异常。 */"),
    ("block/EnhancementTableBlockEntity.java", "    public ItemStack removeItem(int slot, int amount) {",
     "/** 取走物品：先复制再扣数量，返回被取走的那一份。 */"),
    ("block/EnhancementTableBlockEntity.java", "    public ItemStack removeItemNoUpdate(int slot) {",
     "/** 取走但不标脏（读盘阶段用）。 */"),
    ("block/EnhancementTableBlockEntity.java", "    public void setItem(int slot, ItemStack stack) {",
     "/** 写入槽位并标脏（客户端就知道要重画）。 */"),
    ("block/EnhancementTableBlockEntity.java", "    public boolean stillValid(Player player) {",
     "/** 玩家离方块超过 8 格（平方 64）就关界面。 */"),
    ("block/EnhancementTableBlockEntity.java", "    public void clearContent() {",
     "/** 清空三格（方块被拆除时由原版调用）。 */"),
]


def main():
    """逐条插入注释，并检查锚点唯一、没有重复插入。"""
    changed = 0
    for rel, anchor, comment in ITEMS:
        path = ROOT / rel
        text = path.read_text(encoding="utf-8")
        n = text.count(anchor)
        assert n == 1, f"{rel}: 锚点出现 {n} 次 -> {anchor!r}"
        if comment.strip() in text:
            continue
        text = text.replace(anchor, comment + "\n" + anchor)
        path.write_text(text, encoding="utf-8")
        changed += 1
    print(f"inserted={changed}")


main()
