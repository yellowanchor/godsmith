/**
 * 模块：配方。
 *
<p>{@link com.godsmith.recipe.AffixSmithingRecipe} 注册成原版 {@code RecipeType.SMITHING}，
所以在原版锻造台上就能用：模板 + 装备 + 催化剂。</p>

<p>{@code assemble} 里只做「备份旧词条 + 清空 + 打标记」，
真正的掷骰交给服务端的背包扫描（{@code AffixManager#resolvePending}），
因为客户端也会调用 {@code assemble} 算预览，不能在那里掷骰。</p>
 */
package com.godsmith.recipe;
