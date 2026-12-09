package dev.caecorthus.sparkdlc.compat;

import dev.caecorthus.sparkdlc.compat.furniture.SlimeFurnitureCompat;
import dev.caecorthus.sparkdlc.compat.globe.SlimeGlobeCompat;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import net.fabricmc.loader.api.FabricLoader;

/**
 * One bootstrap hook registering every optional-mod storage adapter. Called once from the mod's own
 * initialization (and defensively, idempotently, when one of the compat mixins is applied), so the
 * adapters are in place before the first template publication no matter which entry runs first. A
 * mod that is absent registers nothing and costs nothing.
 * 可选模组存储适配的统一装配入口。模组自身初始化调用一次（各兼容 mixin 应用时也会幂等地兜底调用），保证在首次模板发布
 * 之前适配已就位；模组缺席时零注册零成本。
 */
public final class SlimeModStorageCompat {
    private SlimeModStorageCompat() { }

    public static void install() {
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.isModLoaded(SlimeFurnitureCompat.PROVIDER_ID)) {
            SlimeRuntimeAccess.register(SlimeFurnitureCompat.PROVIDER);
        }
        if (loader.isModLoaded("supplementaries")) {
            SlimeRuntimeAccess.register(SlimeGlobeCompat.PROVIDER);
        }
    }
}
