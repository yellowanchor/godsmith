/**
 * 模块：全局事件。
 *
<p>这里的东西横跨多个模块，集中在一处方便查：</p>
<ul>
  <li>玩家背包扫描：新物品附词条、锻造台重铸的延迟结算。</li>
  <li>读条推进：服务端每 tick 推进强化台进度。</li>
  <li>tooltip：给装备加上名字染色、强化等级、词条行。</li>
  <li>数据包注册表登记：{@code godsmith:affix}。</li>
  <li>右键原版锻造台时改开神匠版菜单（只扣模板）。</li>
</ul>
 */
package com.godsmith.event;
