/**
 * 神匠（Godsmith）模组根包。
 *
<p>神匠是一个「装备可以反复打磨」的模组：装备能强化等级、能带随机词条，
并能在原版锻造台上用锻造模板重铸词条。</p>

<p>整个模组按职责切成几个模块，每个子包只依赖它下层的包：</p>
<ul>
  <li>{@code affix} —— 词条数据与效果（数据包注册表 + 属性重算 + tooltip）。</li>
  <li>{@code registry} —— 所有 DeferredRegister：物品、方块、方块实体、菜单、数据组件、配方、创造栏。</li>
  <li>{@code item} / {@code block} —— 物品与方块本体（锻造锤、强化台）。</li>
  <li>{@code menu} —— 容器菜单与槽位规则（强化台菜单、只扣模板的锻造台菜单）。</li>
  <li>{@code recipe} —— 自定义锻造台配方（重铸词条）。</li>
  <li>{@code event} —— 全局事件：进背包附词条、读条推进、tooltip、数据包注册表登记。</li>
  <li>{@code client} —— 只跑在客户端的界面代码（强化台界面）。</li>
  <li>{@code command} —— 调试命令 {@code /godsmith test|menu|give}。</li>
</ul>
 */
package com.godsmith;
