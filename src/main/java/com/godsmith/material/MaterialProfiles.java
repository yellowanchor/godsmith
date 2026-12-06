package com.godsmith.material;

import com.godsmith.Godsmith;
import com.godsmith.smith.MaterialQuality;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 模块：材料档案注册表的访问入口。
 * <p>
 * 注册表本体在 {@code ModEvents#onNewDataPackRegistry} 里注册，文件放在
 * {@code data/godsmith/godsmith/material/<id>.json}（**双层命名空间**，和词条同一个坑：
 * 少写一层 {@code godsmith/} 会静默不加载）。
 * <p>
 * 查找顺序：先找 {@code item} 完全一致的档案，再找 {@code tag} 命中的档案。
 * 注册表很小（几十条），悬停时才查一次，不做缓存——数据包 {@code /reload} 后立刻生效，
 * 不用写「重载监听 + 清缓存」那套。
 */
public final class MaterialProfiles {

    /** 数据包注册表键：{@code data/godsmith/godsmith/material/*.json}。 */
    public static final ResourceKey<net.minecraft.core.Registry<MaterialProfile>> REGISTRY_KEY =
            ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath(Godsmith.MODID, "material"));

    private MaterialProfiles() {
    }

    /** 取全部档案；注册表不存在时返回空列表（数据包没加载 / 早期启动阶段）。 */
    public static List<Holder.Reference<MaterialProfile>> all(HolderLookup.Provider access) {
        return access.lookupOrThrow(REGISTRY_KEY).listElements().toList();
    }

    /**
     * 找一个物品的材料档案。
     *
     * @param access 注册表访问（服务端传 {@code level.registryAccess()}，客户端传 tooltip 上下文里的 {@code registries}，两者都是 {@link HolderLookup.Provider}）
     */
    public static Optional<Holder.Reference<MaterialProfile>> find(HolderLookup.Provider access, ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        Optional<HolderLookup.RegistryLookup<MaterialProfile>> lookup = access.lookup(REGISTRY_KEY);
        if (lookup.isEmpty()) {
            return Optional.empty();
        }
        List<Holder.Reference<MaterialProfile>> profiles = lookup.get().listElements().toList();
        Item item = stack.getItem();
        ResourceLocation itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);

        // 第一遍：item 精确匹配（整合包想单独覆盖某个物品时优先走这条）
        for (Holder.Reference<MaterialProfile> holder : profiles) {
            MaterialProfile profile = holder.value();
            if (profile.item().isPresent() && profile.item().get().equals(itemId)) {
                return Optional.of(holder);
            }
        }
        // 第二遍：标签匹配（例如 c:ingots/steel 一网打尽别的模组的钢锭）
        for (Holder.Reference<MaterialProfile> holder : profiles) {
            MaterialProfile profile = holder.value();
            if (profile.tag().isPresent()) {
                TagKey<Item> tag = TagKey.create(Registries.ITEM, profile.tag().get());
                if (stack.is(tag)) {
                    return Optional.of(holder);
                }
            }
        }
        return Optional.empty();
    }

    /** 便捷版：只要档位。 */
    public static MaterialQuality tierOf(HolderLookup.Provider access, ItemStack stack) {
        return find(access, stack).map(h -> h.value().tier()).orElse(null);
    }

    /** 便捷版：只要特性家族集合。 */
    public static Set<String> traitsOf(HolderLookup.Provider access, ItemStack stack) {
        return find(access, stack)
                .<Set<String>>map(h -> new HashSet<>(h.value().traits()))
                .orElse(Set.of());
    }
}
