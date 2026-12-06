package com.godsmith.material;

import com.godsmith.smith.MaterialQuality;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

/**
 * 模块：材料档案（数据包注册表 {@code godsmith:material}）。
 * <p>
 * 一个 JSON 描述「某个物品（或某个物品标签）算哪种材料」：
 * <pre>
 * {
 *   "item": "godsmith:steel_ingot",        // 与 tag 二选一；都写时 item 优先
 *   "tag": "c:ingots/steel",               // 可选，物品标签 id
 *   "tier": "common",                      // 材料档：inferior/common/superior/exquisite/epic/legendary/world
 *   "traits": ["hardenable", "tough"],     // 特性家族，见 docs/内容清单.md 二·C2
 *   "note": "material.godsmith.steel_ingot.desc"   // 可选，描述翻译键；缺省按 id 推导
 * }
 * </pre>
 * 为什么走数据包而不是写死在 Java 里：材料池已经 50+ 种，加一种新材料不应该改代码；
 * 同时整合包作者能自己覆盖「热力钢锭算中品」这类判断。
 *
 * @param item  具体物品 id（可选）
 * @param tag   物品标签 id（可选，item 与 tag 至少一个）
 * @param tier  材料档位
 * @param traits 特性家族 id 列表（可空）
 * @param note  描述翻译键（可选）
 */
public record MaterialProfile(Optional<ResourceLocation> item, Optional<ResourceLocation> tag,
                              MaterialQuality tier, List<String> traits, Optional<String> note) {

    public static final Codec<MaterialProfile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.optionalFieldOf("item").forGetter(MaterialProfile::item),
            ResourceLocation.CODEC.optionalFieldOf("tag").forGetter(MaterialProfile::tag),
            MaterialQuality.CODEC.fieldOf("tier").forGetter(MaterialProfile::tier),
            Codec.STRING.listOf().optionalFieldOf("traits", List.of()).forGetter(MaterialProfile::traits),
            Codec.STRING.optionalFieldOf("note").forGetter(MaterialProfile::note)
    ).apply(instance, MaterialProfile::new));

    /** 描述翻译键：没写 note 时用 {@code material.<命名空间>.<路径>.desc}。 */
    public String noteKey(ResourceLocation id) {
        return this.note.orElse("material." + id.getNamespace() + "." + id.getPath() + ".desc");
    }
}
