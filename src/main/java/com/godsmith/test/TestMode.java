package com.godsmith.test;

import com.godsmith.Godsmith;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 测试模式开关。
 * <p>
 * 【为什么要它】热重载、发测试装备这类命令不能让普通玩家用到，
 * 否则服务器里谁都能刷物品、随时重载数据包。所以统一收在一个开关后面，
 * 只有开关打开时才注册 /gs 命令树（关闭时这个命令根本不存在的）。
 * <p>
 * 【怎么开】按优先级依次检查，任意一条命中即视为开启：
 * <ol>
 *   <li>系统属性 {@code -Dgodsmith.testmode=true}（gradlew runClient 里传 JVM 参数最方便）；</li>
 *   <li>环境变量 {@code GODSMITH_TEST_MODE=true}；</li>
 *   <li>配置文件 {@code config/godsmith-testmode.txt} 内容为 true；</li>
 *   <li>开发工作区（{@code FMLLoader.isProduction() == false}）默认开启。</li>
 * </ol>
 * 正式打包出来的 jar 里 isProduction() 为 true，所以默认是关闭的；
 * 想在正式服开就得显式加参数/建配置文件。
 */
public final class TestMode {

    /** 只检测一次：开关不希望游戏中途变化，避免命令树和实际行为不一致。 */
    private static final boolean ENABLED = detect();

    /**
     * 进游戏时是否自动跑那一堆自检（套装共鸣、词条、炉渣、铁砧、熔炉……）。
     * <p>
     * 【默认关闭】这些自检会强制切生存、穿脱装备、扣血、改方块、刷测试炉，
     * 正常进游戏时跑它们既吓人又污染存档。只有显式开关时才自动跑：
     * {@code -Dgodsmith.selftest=true} 或环境变量 {@code GODSMITH_SELFTEST=true}，
     * 游戏内也可以用 {@code /godsmith selftest on} 临时打开。
     */
    private static volatile boolean autoSelfTest = detectAutoSelfTest();

    static {
        // 每次启动都打一行，避免「到底有没有开自检」靠猜（排查过两次均因日志里没有这一行）。
        // 只用 ASCII：控制台编码会把中文写成 U+FFFD，中文日志靠 grep 是找不到的。
        // 这一行故意分成两个字段：devTools 是「测试命令能不能用」，autoSelfTest 才是「进游戏会不会自己跑」。
        // 以前只写 "testMode=ON" 会让人以为每次启动都在自动自检（实际那是另一个开关）。
        Godsmith.LOGGER.info("[test] devTools={} autoSelfTest={} (selftest 仅在 -Dgodsmith.selftest=true / GODSMITH_SELFTEST=true 时开启)",
                ENABLED ? "ON" : "OFF", ENABLED && autoSelfTest ? "ON" : "OFF");
    }

    private TestMode() {
    }

    /** 测试模式是否开启。 */
    public static boolean isEnabled() {
        return ENABLED;
    }

    /** 是否自动跑自检（默认 false，必须显式打开）。 */
    public static boolean isAutoSelfTest() {
        return ENABLED && autoSelfTest;
    }

    /** 游戏内临时开关，供 /godsmith selftest 使用。 */
    public static void setAutoSelfTest(boolean on) {
        autoSelfTest = on;
        Godsmith.LOGGER.info("[test] 自动自检 -> {}", on ? "开启" : "关闭");
    }

    private static boolean detectAutoSelfTest() {
        String property = System.getProperty("godsmith.selftest");
        if (property != null) {
            return truthy(property);
        }
        return truthy(System.getenv("GODSMITH_SELFTEST"));
    }

    private static boolean detect() {
        // 显式设置了属性就以它为准（写 false 可以在开发环境里关掉）
        String property = System.getProperty("godsmith.testmode");
        if (property != null) {
            boolean on = truthy(property);
            Godsmith.LOGGER.info("[test] 测试模式：系统属性 -Dgodsmith.testmode={} -> {}", property, on ? "开启" : "关闭");
            return on;
        }
        if (truthy(System.getenv("GODSMITH_TEST_MODE"))) {
            Godsmith.LOGGER.info("[test] 测试模式：通过环境变量 GODSMITH_TEST_MODE 开启");
            return true;
        }
        Path file = FMLPaths.CONFIGDIR.get().resolve("godsmith-testmode.txt");
        if (Files.exists(file)) {
            try {
                if (truthy(Files.readString(file))) {
                    Godsmith.LOGGER.info("[test] 测试模式：通过配置文件 {} 开启", file);
                    return true;
                }
            } catch (IOException e) {
                Godsmith.LOGGER.warn("[test] 读取 {} 失败：{}", file, e.toString());
            }
        }
        boolean dev = !FMLLoader.isProduction();
        if (dev) {
            Godsmith.LOGGER.info("[test] 开发工作区：测试命令（/gs …）可用；自动自检默认关闭");
        }
        return dev;
    }

    /** 认 "true" / "1" / "on" / "yes"，大小写和首尾空格都不敏感。 */
    private static boolean truthy(String value) {
        if (value == null) {
            return false;
        }
        String v = value.trim().toLowerCase();
        return v.equals("true") || v.equals("1") || v.equals("on") || v.equals("yes");
    }
}
