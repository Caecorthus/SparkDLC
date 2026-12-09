package dev.caecorthus.sparkdlc.compat;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.furniture.SlimeFurnitureCompat;
import dev.caecorthus.sparkdlc.compat.globe.SlimeGlobeCompat;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import net.fabricmc.loader.api.FabricLoader;

/**
 * One bootstrap hook registering every optional-mod storage adapter. Called once from the mod's own
 * initialization (and defensively, idempotently, when one of the compat mixins is applied), so the
 * adapters are in place before the first template publication no matter which entry runs first. A
 * mod that is absent registers nothing and costs nothing.
 *
 * <p>Immersive Furniture and Moonlight (for Supplementaries' globe) are real optional mods, and the adapters
 * reach into their internals. Their mixins never require a target, so a release of either mod that renamed
 * something cannot crash the game; instead {@link OptionalModProbe} checks here that everything the mixins hook
 * is still there. When it is not, the adapter stays off as a whole — no provider, every mixin handler passes
 * straight through to the mod's own behaviour — and one warning says which member went missing.
 * 可选模组存储适配的统一装配入口。模组自身初始化调用一次（各兼容 mixin 应用时也会幂等地兜底调用），保证在首次模板发布
 * 之前适配已就位；模组缺席时零注册零成本。
 *
 * <p>Immersive Furniture 与 Moonlight（服务于 Supplementaries 的地球仪）是真实的可选模组，适配深入其内部。它们的 mixin
 * 从不强制要求目标，因此任一模组改名的新版本不会让游戏崩溃；改由 {@link OptionalModProbe} 在此确认 mixin 所挂钩的一切
 * 仍然存在。不存在时适配整体保持关闭——不注册 provider，每个 mixin 处理器直接放行到模组自身行为——并用一条警告指出
 * 缺失的成员。
 */
public final class SlimeModStorageCompat {
    private static boolean installed;

    private SlimeModStorageCompat() { }

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        FabricLoader loader = FabricLoader.getInstance();
        ClassLoader classes = SlimeModStorageCompat.class.getClassLoader();
        if (loader.isModLoaded(SlimeFurnitureCompat.PROVIDER_ID)) {
            String missing = OptionalModProbe.firstMissing(classes, SlimeFurnitureCompat.NEEDS);
            if (missing == null) {
                SlimeFurnitureCompat.activate();
                SlimeRuntimeAccess.register(SlimeFurnitureCompat.PROVIDER);
            } else {
                warnOff("Immersive Furniture", "furniture data is not kept per round copy", missing);
            }
        }
        if (loader.isModLoaded("supplementaries")) {
            String missing = OptionalModProbe.firstMissing(classes, SlimeGlobeCompat.NEEDS);
            if (missing == null) {
                SlimeGlobeCompat.activate();
                SlimeRuntimeAccess.register(SlimeGlobeCompat.PROVIDER);
            } else {
                warnOff("Moonlight / Supplementaries", "globe data is not kept per round copy", missing);
            }
        }
    }

    private static void warnOff(String mod, String effect, String missing) {
        SparkDLC.LOGGER.warn("[SparkDLC] The installed {} does not have {} that the map-copy storage adapter hooks "
                + "(a version this build was not written for, or a development run with named mappings). "
                + "The adapter is off: {}. Nothing else is affected.", mod, missing, effect);
    }
}
