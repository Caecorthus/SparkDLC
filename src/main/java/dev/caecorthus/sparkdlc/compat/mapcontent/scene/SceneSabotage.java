package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.server.world.ServerWorld;

/**
 * Independent scene sabotage flag of one round — the counterpart of the original
 * {@code SceneEventManager.startSabotage}: a scene trigger (wired by the devices owner, or any
 * future caller) flips it on, and the water valves stay open until every one of them is repaired,
 * which clears the flag. Wathe's blackout is the parallel second source; both are OR-ed by the
 * climate for gates and valves. Duration-less on purpose: the original's untimed mode ends only
 * through repair.
 * <p>
 * 单局独立的场景破坏标记——对应原版 SceneEventManager.startSabotage：场景触发器（由设备方接线）
 * 将其置位，水阀持续泄漏直到全部被修复并自动清除。Wathe 停电是并行的第二来源，闸门与水阀对两者取或。
 * 刻意不限时：原版的无限时模式只能通过修复结束。
 */
public final class SceneSabotage {
    private static final Map<ServerWorld, Long> SINCE = new IdentityHashMap<>();
    private static final Map<ServerWorld, Long> EXPIRES = new IdentityHashMap<>();
    private static final Map<ServerWorld, Long> NEXT = new IdentityHashMap<>();

    public static boolean available(ServerWorld world) {
        return !isActive(world) && world.getTime() >= NEXT.getOrDefault(world,0L);
    }

    public static void begin(ServerWorld world, int seconds, int cooldown) {
        if (!available(world)) return;
        activate(world);
        if (seconds>0) EXPIRES.put(world,world.getTime()+20L*Math.min(seconds,3600));
        NEXT.put(world,world.getTime()+20L*Math.clamp(cooldown,1,3600));
    }

    public static void finishRound(ServerWorld world) {
        clear(world);
        NEXT.remove(world);
    }

    private SceneSabotage() { }

    /** Starts the independent sabotage of this world's round; idempotent. / 开启本世界该局独立破坏；幂等。 */
    public static void activate(ServerWorld world) {
        SINCE.computeIfAbsent(world, key -> world.getTime());
    }

    /** Whether the independent sabotage is active in this world. / 本世界独立破坏是否激活。 */
    public static boolean isActive(ServerWorld world) {
        if (world.getTime() >= EXPIRES.getOrDefault(world, Long.MAX_VALUE)) clear(world);
        return SINCE.containsKey(world);
    }

    /** Clears the independent sabotage; called when the last leaking valve is repaired or the round ends. / 清除独立破坏；最后一个泄漏水阀修复或局末时调用。 */
    public static void clear(ServerWorld world) {
        SINCE.remove(world);
        EXPIRES.remove(world);
    }
}
