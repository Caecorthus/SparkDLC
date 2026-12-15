package dev.caecorthus.sparkdlc.role.neutral.vulture;

/**
 * Entry point of the Vulture's 2026-12-13 rework: the Dio-style eat channel and its every-third-body bonus
 * ({@link VultureEatService}) and the economy, shop and starter gun ({@link VultureShopService}). The Standard
 * Revolver registers nothing of its own: its rounds are spent from Wathe's gun receiver and loaded by the shop. Once.
 * 秃鹫 2026-12-13 重做的入口：迪奥式进食引导及其每吃三具的奖励（{@link VultureEatService}），以及经济、商店与开局枪械
 * （{@link VultureShopService}）。制式左轮自己不注册任何东西：它的子弹由 Wathe 的枪械接收器消耗、由商店装填。只注册一次。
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
    }
}
