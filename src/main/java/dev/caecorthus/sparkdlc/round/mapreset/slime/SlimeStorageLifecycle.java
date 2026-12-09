package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;

/**
 * The two moments at which map storage tidies up after itself: before a server opens anything, and
 * after it has closed everything. Each cleanup removes only what this module provably created — a
 * writer's temporary file nobody holds the lock for, a runtime folder carrying the ownership marker,
 * a capture spool — and none of them is ever a reason for the server not to start or stop.
 * 地图存储自行清理的两个时刻：服务器打开任何东西之前，以及关闭一切之后。每项清理都只删除本模块确凿创建的东西
 * ——无人持锁的写入器临时文件、带归属标记的运行目录、捕获暂存目录——并且都不会成为服务器无法启动或停止的原因。
 */
public final class SlimeStorageLifecycle {
    private SlimeStorageLifecycle() {
    }

    /** {@code SERVER_STARTING}: nothing of this save is open yet, so whatever is found is left over from a crash. */
    public static void starting(MinecraftServer server) {
        Path saveRoot = server.getSavePath(WorldSavePath.ROOT);
        try {
            int removed = SlimeTemplateStore.shared(templateRoot(saveRoot)).cleanupAbandonedTemporaryFiles();
            if (removed > 0) {
                SparkDLC.LOGGER.info("Removed {} unfinished map template file(s) left by an interrupted publish", removed);
            }
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.warn("Could not clean up unfinished map template files; they are harmless and retried at the next start", error);
        }
        try {
            int swept = NativeSlimeWorld.sweepReleasedDirectories(server);
            if (swept > 0) {
                SparkDLC.LOGGER.info("Removed {} map copy folder(s) left by an interrupted session", swept);
            }
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.warn("Could not clean up leftover map copy folders; they are retried at the next start", error);
        }
        SlimeMapSnapshot.sweepSpools(server);
    }

    /** {@code SERVER_STOPPED}: every world is closed; release what a failed disposal may have left attached. */
    public static void stopped(MinecraftServer server) {
        try {
            SlimeChunkIo.closeAll();
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.warn("Could not release every map copy's chunk storage at shutdown", error);
        }
        SlimeTemplateStore.releaseShared(templateRoot(server.getSavePath(WorldSavePath.ROOT)));
    }

    private static Path templateRoot(Path saveRoot) {
        return saveRoot.resolve("sparkdlc/slime-templates");
    }
}
