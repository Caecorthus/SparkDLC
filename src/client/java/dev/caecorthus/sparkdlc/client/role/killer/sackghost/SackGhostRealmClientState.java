package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmS2CPayload;
import net.minecraft.client.MinecraftClient;

/**
 * What this client knows about the open realm of a Sack Ghost, from {@link SackGhostRealmS2CPayload}: whose it is, how
 * long it still lasts, its full length and the ghost's stage. Everyone in the ghost's world receives it, so the realm
 * HUD, filter and music read this and never a component. The server resends every 20 ticks; between two packets the
 * remaining time counts down here once per client tick (a paused game does not tick), and a packet with
 * {@code remaining = 0} closes it. Client thread only.
 * 本客户端所知的布袋鬼里世界状态，来自 {@link SackGhostRealmS2CPayload}：属于谁、还剩多久、总时长以及布袋鬼的阶段。布袋鬼所在世界的
 * 每个人都会收到，因此里世界 HUD、滤镜与音乐读取这里而不是组件。服务端每 20 刻重发；两个包之间剩余时间在这里每客户端刻减一
 * （游戏暂停时不走），{@code remaining = 0} 的包会关闭它。仅限客户端线程。
 */
public final class SackGhostRealmClientState {
    private static int ownerEntityId = -1;
    private static int remaining;
    private static int duration;
    private static int stage;

    private SackGhostRealmClientState() {
    }

    /** Whether a realm is open in this world. / 本世界是否有开启中的里世界。 */
    public static boolean open() {
        return remaining > 0;
    }

    /** Entity id of the ghost whose realm is open, or -1. / 里世界所属布袋鬼的实体 id，或 -1。 */
    public static int ownerEntityId() {
        return ownerEntityId;
    }

    /** Whether the open realm is the local player's own. / 开启中的里世界是否属于本地玩家。 */
    public static boolean ownedByLocalPlayer() {
        MinecraftClient client = MinecraftClient.getInstance();
        return open() && client.player != null && client.player.getId() == ownerEntityId;
    }

    public static int remaining() {
        return remaining;
    }

    public static int duration() {
        return duration;
    }

    /** The ghost's stage at the last packet (3 or 4 while open). / 最近一个包中的布袋鬼阶段（开启时为 3 或 4）。 */
    public static int stage() {
        return stage;
    }

    /** Remaining share of the realm, 0..1, for the timer bar. / 里世界剩余比例 0..1，供计时条使用。 */
    public static float progress() {
        return duration <= 0 ? 0.0F : Math.clamp(remaining / (float) duration, 0.0F, 1.0F);
    }

    static void accept(SackGhostRealmS2CPayload payload) {
        if (!payload.open()) {
            // Only the open realm's own ghost closes it. / 只有里世界所属的布袋鬼才能关闭它。
            if (payload.ownerEntityId() == ownerEntityId) {
                clear();
            }
            return;
        }
        ownerEntityId = payload.ownerEntityId();
        remaining = payload.remaining();
        duration = Math.max(payload.duration(), payload.remaining());
        stage = payload.stage();
    }

    static void tick(MinecraftClient client) {
        if (remaining <= 0) {
            return;
        }
        if (client.world == null) {
            clear();
        } else if (!client.isPaused()) {
            remaining--;
            if (remaining == 0) {
                clear();
            }
        }
    }

    static void clear() {
        ownerEntityId = -1;
        remaining = 0;
        duration = 0;
        stage = 0;
    }
}
