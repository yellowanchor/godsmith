package com.godsmith.registry;

import com.godsmith.Godsmith;
import com.godsmith.smith.SmithStats;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * 模块：注册 —— 数据附件（Attachment）。
 * <p>
 * 玩家的锻造数据（次数 / 经验）不适合塞进物品或菜单：它属于「玩家本人」，
 * 关游戏、换维度、死亡复活都要跟着走，所以用 NeoForge 的 Attachment：
 * <ul>
 *   <li>{@code serialize(CODEC)}：写进玩家 NBT，退出重进不丢；</li>
 *   <li>{@code copyOnDeath()}：死亡不掉（复活后数据还在）；</li>
 *   <li>不调用 {@code sync(...)}：客户端不常驻这份数据，界面打开时按需请求。</li>
 * </ul>
 */
public final class ModAttachments {
    private ModAttachments() {
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Godsmith.MODID);

    /** 锻造师数据：默认全 0，死亡复制，随玩家存档序列化。 */
    public static final Supplier<AttachmentType<SmithStats>> SMITH_STATS =
            ATTACHMENT_TYPES.register("smith_stats", () -> AttachmentType
                    .builder(() -> SmithStats.EMPTY)
                    .serialize(SmithStats.CODEC)
                    .copyOnDeath()
                    .build());
}
