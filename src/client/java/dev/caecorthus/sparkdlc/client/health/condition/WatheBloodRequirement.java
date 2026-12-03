package dev.caecorthus.sparkdlc.client.health.condition;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

import java.util.Optional;

/**
 * Blood - Wathe ({@code wathe_blood}) is required on the client (owner 2026-12-01: its blood particle is the drip of
 * bleeding players, {@link BleedingDrips}), but it is a client-only mod ({@code "environment": "client"}), and a
 * {@code "depends"} entry in {@code fabric.mod.json} would make every dedicated server without its jar refuse to
 * start (Fabric Loader: "requires any version of wathe_blood, which is missing", checked with {@code runGameTest}).
 * So the metadata only suggests it ({@code >=1.1.5}), and the client entrypoint calls {@link #check()} first: a
 * client without it, or with a version older than {@link #MIN_VERSION}, stops at start-up with this message instead
 * of failing later.
 * Blood - Wathe 在客户端为必需（所有者 2026-12-01：流血玩家的血滴用的是它的血液粒子，{@link BleedingDrips}），但它是仅客户端模组
 * （{@code "environment": "client"}），若在 {@code fabric.mod.json} 中写入 {@code "depends"}，所有没装其 jar 的专用服务器都会拒绝
 * 启动（Fabric Loader：“requires any version of wathe_blood, which is missing”，已用 {@code runGameTest} 验证）。因此元数据只把它
 * 列为 suggests（{@code >=1.1.5}），客户端入口最先调用 {@link #check()}：没装它或版本低于 {@link #MIN_VERSION} 的客户端会在
 * 启动时以此消息停止，而不是之后才出错。
 */
public final class WatheBloodRequirement {
    public static final String MOD_ID = "wathe_blood";
    /**
     * The version the build pins (Modrinth 1.5); its {@code WatheBloodClient.BLOOD_PARTICLE} is used directly. 1.1.6
     * does not start on Spark-era Wathe (its client initializer needs Wathe's {@code AllowPlayerDeath} event, which
     * this Wathe does not have), so it is no use raising the floor to it.
     * 构建所固定的版本（Modrinth 1.5）；直接使用其 {@code WatheBloodClient.BLOOD_PARTICLE}。1.1.6 无法在 Spark 时代的 Wathe 上启动
     * （其客户端初始化需要 Wathe 的 {@code AllowPlayerDeath} 事件，而本 Wathe 没有），因此不能把下限提高到它。
     */
    public static final String MIN_VERSION = "1.1.5";

    private WatheBloodRequirement() {
    }

    /** Throws when Blood - Wathe is missing or too old. / Blood - Wathe 缺失或过旧时抛出异常。 */
    public static void check() {
        Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer(MOD_ID);
        if (mod.isEmpty()) {
            throw new IllegalStateException(message("is not installed"));
        }
        try {
            if (!VersionPredicate.parse(">=" + MIN_VERSION).test(mod.get().getMetadata().getVersion())) {
                throw new IllegalStateException(message("is version "
                        + mod.get().getMetadata().getVersion().getFriendlyString()));
            }
        } catch (VersionParsingException exception) {
            throw new IllegalStateException("Invalid Blood - Wathe version predicate", exception);
        }
    }

    private static String message(String found) {
        return "SparkDLC needs the client mod Blood - Wathe (wathe_blood) " + MIN_VERSION + " or newer, but it "
                + found + ". Install it from Modrinth (project \"Blood - Wathe\", wathe-blood) on the client; "
                + "servers do not need it.";
    }
}
