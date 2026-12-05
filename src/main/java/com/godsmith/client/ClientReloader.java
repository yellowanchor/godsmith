package com.godsmith.client;

import com.godsmith.Godsmith;
import net.minecraft.client.Minecraft;

/**
 * 客户端热重载入口（只在客户端加载）。
 * <p>
 * 【为什么单独一个类】服务端不允许引用 {@code Minecraft}。
 * 命令执行时用 {@code server.isDedicatedServer()} 判断，专属服永远不会执行到这里，
 * 所以这个类在专服里不会被加载，不会崩。
 * <p>
 * 【改代码能热重载吗】不能。这里重载的是「资源」：贴图、模型、语言文件、
 * 声音、字体，以及服务端那边的数据包（配方 / 标签 / 词条）。
 * Java 类改完仍然要重启（除非上 JVM 热替换工具）。
 */
public final class ClientReloader {

    private ClientReloader() {
    }

    /**
     * 请求重载客户端资源包（等价于原版 F3+T）。
     * <p>
     * 必须切回客户端线程执行：命令是在服务端线程跑的，
     * 直接调 {@code reloadResourcePacks()} 会撞并发修改。
     */
    public static void requestResourceReload() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            Godsmith.LOGGER.info("[test] 重载客户端资源（贴图 / 模型 / 语言 / 声音）");
            mc.reloadResourcePacks();
        });
    }
}
