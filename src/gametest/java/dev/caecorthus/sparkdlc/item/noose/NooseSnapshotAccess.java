package dev.caecorthus.sparkdlc.item.noose;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Dev-only door of {@code ./gradlew runHudSnapshot -PhudSnapshotMode=noose} into the package-private server mutators of
 * {@link NooseEntity}. It lives in the gametest source set under the feature's own package, which the same class loader
 * serves at run time; production code never sees it. Server thread only.
 * {@code ./gradlew runHudSnapshot -PhudSnapshotMode=noose} 通往 {@link NooseEntity} 包私有服务端修改方法的仅开发用入口。它位于
 * gametest 源码集中、与该功能同名的包里，运行时由同一个类加载器提供；正式代码从不接触它。仅限服务器线程。
 */
public final class NooseSnapshotAccess {
    private NooseSnapshotAccess() {
    }

    /**
     * {@code NooseService.hang} without its sounds, replay record and action-bar message (and without the
     * voice-mute map): the victim rides the noose, which lifts it from where it stands. False when the ride was refused.
     * 即 {@code NooseService.hang}，但不含音效、回放记录、动作栏消息（也不写语音静音表）：受害者骑乘套绳，从站立处被提起。
     * 骑乘被拒绝时返回 false。
     */
    public static boolean hang(NooseEntity noose, ServerPlayerEntity victim) {
        victim.clearActiveItem();
        noose.startHang(victim.getY());
        noose.clearRescue();
        if (!victim.startRiding(noose, true)) {
            return false;
        }
        victim.setVelocity(Vec3d.ZERO);
        victim.velocityModified = true;
        victim.fallDistance = 0.0F;
        return true;
    }

    public static void setHangTicks(NooseEntity noose, int ticks) {
        noose.setHangTicks(ticks);
    }

    public static void setRescue(NooseEntity noose, int rescuerId, int ticks, long lastPress) {
        noose.setRescue(rescuerId, ticks, lastPress);
    }
}
