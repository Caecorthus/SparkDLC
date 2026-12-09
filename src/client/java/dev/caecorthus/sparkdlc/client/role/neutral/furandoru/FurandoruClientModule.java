package dev.caecorthus.sparkdlc.client.role.neutral.furandoru;

/**
 * Client side of the Devil's Sister (2026-12-09): her own green instinct ({@link FurandoruInstinct}, one Wathe
 * instinct listener). Her cloak from the killers' instinct ({@link FurandoruInstinctCloak}) is
 * {@code FurandoruInstinctCloakMixin} and adds no listener; her win, her crowbar, the clock cut and her glow are the
 * server's. The client sends nothing.
 * 恶魔之妹（2026-12-09）的客户端部分：她自己的绿色本能（{@link FurandoruInstinct}，一个 Wathe 本能监听器）。她对杀手本能的隐蔽
 * （{@link FurandoruInstinctCloak}）由 {@code FurandoruInstinctCloakMixin} 完成，不新增监听器；她的胜利、撬棍、缩短倒计时与发光
 * 都由服务端处理。客户端不发送任何数据。
 */
public final class FurandoruClientModule {
    private static boolean initialized;

    private FurandoruClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        FurandoruInstinct.register();
    }
}
