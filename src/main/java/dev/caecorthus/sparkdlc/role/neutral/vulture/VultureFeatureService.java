package dev.caecorthus.sparkdlc.role.neutral.vulture;

import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverService;

/**
 * Entry point of the Vulture's 2026-12-13 rework: the Dio-style eat channel and its every-third-body bonus
 * ({@link VultureEatService}), the economy, shop and starter gun ({@link VultureShopService}) and the Standard
 * Revolver's server side ({@link StandardRevolverService}). Once.
 * 秃鹫 2026-12-13 重做的入口：迪奥式进食引导及其每吃三具的奖励（{@link VultureEatService}）、经济、商店与开局枪械
 * （{@link VultureShopService}），以及制式左轮的服务端（{@link StandardRevolverService}）。只注册一次。
 */
public final class VultureFeatureService {
    private static boolean registered;

    private VultureFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        VultureEatService.register();
        VultureShopService.register();
        StandardRevolverService.register();
    }
}
