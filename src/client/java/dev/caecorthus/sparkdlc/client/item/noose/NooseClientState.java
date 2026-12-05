package dev.caecorthus.sparkdlc.client.item.noose;

import dev.caecorthus.sparkdlc.item.noose.NooseEntity;
import dev.caecorthus.sparkdlc.item.noose.NooseRules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;

/**
 * What the local player's Noose presentation reads, gathered once per client tick (END_CLIENT_TICK): the noose the
 * local player hangs from (its strangle clock and whether a rescue runs) and the noose the local player is rescuing
 * (its rescue clock). Both clocks are the server's tracked values, advanced by one per tick on the client between two
 * syncs ({@link NooseClientRules#predictTicks}); nothing here decides anything. The drawn strangle progress eases in
 * with the clock and fades out once the victim is let down. Client thread only (tick, HUD, render).
 * 本地玩家的套绳表现所读取的内容，每个客户端 tick（END_CLIENT_TICK）收集一次：本地玩家被吊的套绳（勒杀计时及是否正在被解救），
 * 以及本地玩家正在解救的套绳（解救计时）。两个计时都是服务端的追踪值，在两次同步之间由客户端每 tick 加一
 * （{@link NooseClientRules#predictTicks}）；这里不做任何判定。绘制用的勒杀进度随计时渐入，受害者被放下后淡出。
 * 仅客户端线程（tick、HUD、渲染）。
 */
public final class NooseClientState {
    private static final int NONE = -1;

    private static int hangingNooseId = NONE;
    private static int syncedHangTicks = NONE;
    private static int hangTicks;
    private static boolean beingRescued;

    private static int rescuingNooseId = NONE;
    private static int syncedRescueTicks = NONE;
    private static int rescueTicks;

    private static float previousStrangle;
    private static float strangle;

    private NooseClientState() {
    }

    public static void tick(MinecraftClient client) {
        previousStrangle = strangle;
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            clearHanging();
            clearRescuing();
            strangle = 0.0F;
            previousStrangle = 0.0F;
            return;
        }
        tickHanging(player);
        tickRescuing(world, player);
    }

    private static void tickHanging(ClientPlayerEntity player) {
        if (!(player.getVehicle() instanceof NooseEntity noose) || !noose.isOccupied()) {
            clearHanging();
            strangle = NooseClientRules.step(strangle, 0.0F, NooseClientRules.FALL_PER_TICK);
            return;
        }
        int synced = noose.hangTicks();
        boolean changed = noose.getId() != hangingNooseId || synced != syncedHangTicks;
        beingRescued = noose.rescuerId() >= 0;
        // The strangle clock stands still during a rescue. / 解救期间勒杀计时不走。
        hangTicks = NooseClientRules.predictTicks(hangTicks, synced, changed, !beingRescued,
                NooseRules.STRANGLE_TICKS);
        hangingNooseId = noose.getId();
        syncedHangTicks = synced;
        strangle = NooseClientRules.step(strangle, (float) NooseRules.strangleProgress(hangTicks),
                NooseClientRules.FALL_PER_TICK);
    }

    private static void tickRescuing(ClientWorld world, ClientPlayerEntity player) {
        int self = player.getId();
        NooseEntity rescuing = null;
        for (Entity entity : world.getEntities()) {
            if (entity instanceof NooseEntity noose && noose.isOccupied() && noose.rescuerId() == self) {
                rescuing = noose;
                break;
            }
        }
        if (rescuing == null) {
            clearRescuing();
            return;
        }
        int synced = rescuing.rescueTicks();
        boolean changed = rescuing.getId() != rescuingNooseId || synced != syncedRescueTicks;
        rescueTicks = NooseClientRules.predictTicks(rescueTicks, synced, changed, true, NooseRules.RESCUE_TICKS);
        rescuingNooseId = rescuing.getId();
        syncedRescueTicks = synced;
    }

    private static void clearHanging() {
        hangingNooseId = NONE;
        syncedHangTicks = NONE;
        hangTicks = 0;
        beingRescued = false;
    }

    private static void clearRescuing() {
        rescuingNooseId = NONE;
        syncedRescueTicks = NONE;
        rescueTicks = 0;
    }

    /** The local player hangs from a noose. / 本地玩家正被套绳吊着。 */
    public static boolean isHanging() {
        return hangingNooseId != NONE;
    }

    /** Seconds of strangle left, rounded up. / 剩余勒杀秒数（向上取整）。 */
    public static int secondsLeft() {
        return NooseRules.secondsLeft(NooseRules.STRANGLE_TICKS - hangTicks);
    }

    /** Someone is rescuing the local player. / 有人正在解救本地玩家。 */
    public static boolean isBeingRescued() {
        return isHanging() && beingRescued;
    }

    /** The local player is rescuing someone. / 本地玩家正在解救某人。 */
    public static boolean isRescuing() {
        return rescuingNooseId != NONE;
    }

    /** Rescue ticks of the local player's rescue. / 本地玩家解救的已累计 tick。 */
    public static int rescueTicks() {
        return rescueTicks;
    }

    /** The drawn strangle progress at {@code tickDelta}, in [0, 1]. / {@code tickDelta} 时绘制用的勒杀进度，[0, 1]。 */
    public static float strangleProgress(float tickDelta) {
        return MathHelper.lerp(tickDelta, previousStrangle, strangle);
    }

    /** Disconnect: forget everything. / 断开连接：全部清除。 */
    public static void reset() {
        clearHanging();
        clearRescuing();
        previousStrangle = 0.0F;
        strangle = 0.0F;
    }
}
