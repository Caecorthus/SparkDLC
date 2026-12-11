package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

/**
 * Entry of the realm's presentation (StarRailExpress's realm effects, all kept by the owner's order of 2026-12-09):
 * the mood state with the HUD panel, edge and ambience ({@link SackGhostRealmFx}), the looped music
 * ({@link SackGhostRealmMusic}), the post shader ({@link SackGhostRealmShader}), the floating glyphs
 * ({@link SackGhostRealmGlyphs}) and the client-only block retexturing ({@link SackGhostBlockChanges}). The fog
 * ({@link SackGhostRealmFog}) and the mutual outline ({@link SackGhostRealmOutline}) are reached from their mixins and
 * register nothing. One line in {@code SackGhostClientModule.init()} calls this.
 * 里世界表现的入口（StarRailExpress 的里世界特效，按所有者 2026-12-09 的要求全部保留）：氛围状态及其 HUD 面板、边缘与环境音
 * （{@link SackGhostRealmFx}）、循环音乐（{@link SackGhostRealmMusic}）、后处理着色器（{@link SackGhostRealmShader}）、飘浮符纹
 * （{@link SackGhostRealmGlyphs}）与仅客户端的方块换肤（{@link SackGhostBlockChanges}）。雾（{@link SackGhostRealmFog}）与同界描边
 * （{@link SackGhostRealmOutline}）由各自的 mixin 调用，不注册任何东西。{@code SackGhostClientModule.init()} 中有一行调用这里。
 */
public final class SackGhostRealmFxModule {
    private static boolean initialized;

    private SackGhostRealmFxModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        // The block changes' own cleanup tick is registered before the mood state's, as in StarRailExpress (its static
        // initialiser ran first). / 方块换肤自己的清理刻先于氛围状态注册，与 StarRailExpress 一致。
        SackGhostBlockChanges.registerLifecycle();
        SackGhostRealmFx.register();
        SackGhostRealmGlyphs.register();
        SackGhostRealmShader.registerLifecycle();
        SackGhostRealmMusic.register();
    }
}
