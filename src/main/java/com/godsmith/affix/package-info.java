/**
 * 模块：词条（Affix）。
 *
<p>一条词条 = 一组属性修饰符 + 稀有度 + 适用范围。词条数据以
{@code data/godsmith/godsmith/affix/*.json} 的形式由数据包注册表加载。</p>

<ul>
  <li>{@link com.godsmith.affix.Affix} —— 词条定义（名字、稀有度、目标、修饰符列表）。</li>
  <li>{@link com.godsmith.affix.AffixManager} —— 唯一入口：强化等级、词条读写、
      掷骰、属性重算、tooltip 拼装、背包扫描结算。</li>
  <li>{@code 关键设计}：装备的原始属性存进 {@code godsmith:base_attributes} 快照，
      每次都从快照重建，避免修饰符反复叠加导致数值爆炸。</li>
</ul>
 */
package com.godsmith.affix;
