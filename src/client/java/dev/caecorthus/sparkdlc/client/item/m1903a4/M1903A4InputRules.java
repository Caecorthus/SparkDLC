package dev.caecorthus.sparkdlc.client.item.m1903a4;

/**
 * Pure client rules for the M1903A4's left-click fire intent and the round reset of its scope magnification (owner
 * 2026-12-05: right click raises the scope, left click fires). Intent and presentation only: the server re-checks
 * every shot, so skipping a request here only saves a packet. No Minecraft types, no state.
 * M1903A4 左键开火意图与瞄准镜倍率按局重置的纯客户端规则（所有者 2026-12-05：右键举镜，左键开火）。仅为意图与表现：服务端
 * 复核每一枪，因此此处跳过请求只是省下一个数据包。不含 Minecraft 类型，也没有状态。
 */
public final class M1903A4InputRules {
    private M1903A4InputRules() {
    }

    /**
     * Whether an attack press edge the input layer let through becomes a fire request. A refused press is still
     * swallowed, so the rifle never attacks, mines or swings. The synced item cooldown (60 s round start, 10 s after a
     * shot, 2 s after a load, or any outside lock) and an empty rifle only save a packet: the server would refuse both
     * silently anyway.
     * 输入层放行的攻击按下沿是否变成开火请求。被拒绝的按键仍会被吞掉，因此步枪永远不会攻击、挖掘或挥动。已同步的物品冷却
     * （开局 60 秒、开火后 10 秒、装填后 2 秒，或任何外部锁定）与空枪只是为了省一个数据包：服务端本来也会静默拒绝。
     *
     * @param screenOpen     a screen is open / 打开了界面
     * @param cameraIsPlayer the camera entity is the local player / 相机实体就是本地玩家
     * @param coolingDown    the rifle's synced item cooldown runs / 步枪已同步的物品冷却正在运行
     * @param loadedRounds   rounds in the held rifle / 手持步枪中的子弹数
     * @param canSend        confirmed server, a network handler, and the fire channel is open / 已确认服务器、有网络处理器且开火通道可用
     */
    public static boolean sendsFire(boolean screenOpen, boolean cameraIsPlayer, boolean coolingDown, int loadedRounds,
                                    boolean canSend) {
        return !screenOpen && cameraIsPlayer && !coolingDown && loadedRounds > 0 && canSend;
    }

    /**
     * Whether the remembered magnification goes back to its round-start value: a Wathe round begins when the client
     * sees the game leave INACTIVE (STARTING, or straight to ACTIVE) after an idle observation. The first observation
     * of a connection counts as idle, so joining mid-round also starts there; death, respawn and the round's own
     * STARTING -> ACTIVE -> STOPPING steps never reset it. The AXMC keeps the same rule for its own state
     * ({@code UsecInputRules.beginsRound}); the two weapons share no client state.
     * 记住的倍率是否回到开局值：客户端在空闲观察之后看到对局离开 INACTIVE（进入 STARTING 或直接 ACTIVE）即为一局开始。
     * 每次连接的第一次观察算作空闲，因此中途加入也从开局值开始；死亡、重生以及对局自身的 STARTING -> ACTIVE -> STOPPING
     * 不会重置。AXMC 对自己的状态使用同样的规则（{@code UsecInputRules.beginsRound}）；两把武器不共享任何客户端状态。
     *
     * @param wasIdle the previous observation had no round in progress / 上一次观察时没有进行中的对局
     * @param idle    no round in progress now (INACTIVE or no world) / 现在没有进行中的对局（INACTIVE 或没有世界）
     */
    public static boolean beginsRound(boolean wasIdle, boolean idle) {
        return wasIdle && !idle;
    }
}
