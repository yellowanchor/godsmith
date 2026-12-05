/**
 * 模块：容器菜单。
 *
<p>菜单负责「槽位规则 + 结果生成」，界面只负责画。</p>
<ul>
  <li>{@link com.godsmith.menu.EnhancementMenu} —— 强化台：读条 5 秒、
      服务端掷成功率、失败可能碎裂（有护符则消耗护符保住装备）。</li>
  <li>{@link com.godsmith.menu.GodsmithSmithingMenu} —— 继承原版锻造台菜单，
      但只消耗模板与催化剂，让「重铸词条」不吃掉玩家的材料。</li>
</ul>
<p>关键约定：结果槽里放的是<b>真实物品</b>，由服务端算一次写进去，
客户端只收同步 —— 不要用「getItem() 现算预览」，否则左右键/Shift 点击会出各种同步 bug。</p>
 */
package com.godsmith.menu;
