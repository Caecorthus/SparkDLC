package dev.caecorthus.sparkdlc.viewpoint;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One instance per remote view feature. A stationary body sends no movement packets, so refresh tracking while
 * its chunks return. Only updates in the viewer's current world count towards the duration.
 * 每个远程视野功能各用一个实例。静止的本体不发送移动包，因此在本体区块重新加载期间主动刷新追踪，只计观看者当前世界中的刷新次数。
 */
public final class BodyViewResettles {
    private final int durationTicks;
    private final Map<UUID, Integer> remainingTicks = new HashMap<>();

    public BodyViewResettles(int durationTicks) {
        this.durationTicks = durationTicks;
    }

    public void start(UUID viewer) {
        remainingTicks.put(viewer, durationTicks);
    }

    public void cancel(UUID viewer) {
        remainingTicks.remove(viewer);
    }

    public void clear() {
        remainingTicks.clear();
    }

    public void tick(ServerWorld world) {
        tick(world, Set.of());
    }

    /** A session reopened during release pauses the countdown. / 释放会话期间若重开了会话，回归倒计时暂停。 */
    void tick(ServerWorld world, Set<UUID> activeViewers) {
        if (remainingTicks.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Integer>> iterator = remainingTicks.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Integer> entry = iterator.next();
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(entry.getKey());
            if (player == null) {
                iterator.remove();
                continue;
            }
            if (player.getServerWorld() != world || activeViewers.contains(entry.getKey())) {
                continue;
            }
            world.getChunkManager().updatePosition(player);
            int remaining = entry.getValue() - 1;
            if (remaining <= 0) {
                iterator.remove();
            } else {
                entry.setValue(remaining);
            }
        }
    }
}
