package dev.caecorthus.sparkdlc.client.sound;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Says so when a sound file cannot be loaded. Vanilla plays a sound from a callback on the file's load future and
 * attaches nothing for a failed load, so a file that cannot be read (a closed mod jar, see {@link StreamedSoundBuffer};
 * a broken OGG) is silent in the game and in the log. One warning per file per game session.
 * 声音文件加载失败时写一行日志。原版在文件加载 future 的回调里播放声音，加载失败时什么都不做，所以读不出来的文件
 * （被关闭的模组 jar，见 {@link StreamedSoundBuffer}；损坏的 OGG）在游戏里和日志里都没有声响。每个文件每次游戏只警告一次。
 */
public final class SoundLoadFailureLog {
    private static final Logger LOGGER = LoggerFactory.getLogger("SparkDLC/SoundLoad");
    private static final Set<Object> REPORTED = ConcurrentHashMap.newKeySet();

    private SoundLoadFailureLog() {
    }

    /**
     * Returns {@code load} itself, after attaching the warning for a failed load of {@code file}.
     * 原样返回 {@code load}，并为 {@code file} 的加载失败挂上警告。
     */
    public static <T> CompletableFuture<T> watch(Object file, CompletableFuture<T> load) {
        if (load != null) {
            load.whenComplete((loaded, error) -> {
                if (error != null && REPORTED.add(file)) {
                    LOGGER.warn("Could not load sound file {}, so it plays nothing: {}", file, describe(error));
                }
            });
        }
        return load;
    }

    /** The failure and its causes on one line, without the future's own wrapper. / 失败及其原因，单行，不含 future 自己的包装。 */
    static String describe(Throwable error) {
        Throwable current = error;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        StringBuilder line = new StringBuilder(current.toString());
        for (Throwable cause = current.getCause(); cause != null && cause != cause.getCause(); cause = cause.getCause()) {
            line.append(" <- ").append(cause);
        }
        return line.toString();
    }
}
