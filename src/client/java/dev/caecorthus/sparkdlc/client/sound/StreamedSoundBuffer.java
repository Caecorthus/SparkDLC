package dev.caecorthus.sparkdlc.client.sound;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Keeps the sound thread away from mod jars. A streamed sound (music, long ambience) is decoded a second at a time on
 * the sound thread, straight from its resource. Vanilla interrupts that thread whenever every sound is stopped
 * ({@code SoundSystem#stopAll}: joining, changing world or server, disconnecting), and a thread interrupted during a
 * read closes the file channel it reads from. A mod jar is one zip file system with one channel, so from then on
 * nothing in that jar can be read until the game restarts: every sound of the mod that had not played yet stays
 * silent, with no log line. Reading the whole file here, on the worker thread that opens it (never interrupted by the
 * sound system), leaves the sound thread a copy in memory. The mod's largest streamed file is 9 MB; a looping stream
 * holds its file twice (vanilla's own mark/reset buffer), and both copies are freed with the stream. A sound instance
 * that supplies its own stream (Fabric's {@code getAudioStream}) does not come through here; none in this mod, Wathe
 * or NoellesRoles does.
 * 让声音线程不直接读模组 jar。流式声音（音乐、长环境音）在声音线程上按秒从资源里解码。原版每次停止全部声音
 * （{@code SoundSystem#stopAll}：进服、换世界、换服、断开）都会打断该线程，而线程在读取中被打断会关闭它正在读的文件通道。
 * 一个模组 jar 是一个 zip 文件系统、只有一个通道，此后直到重启游戏该 jar 里什么都读不出来：这个模组还没播放过的声音
 * 全部无声，且没有任何日志。在打开资源的工作线程（声音系统从不打断它）上把整个文件读完，声音线程拿到的就是内存里的副本。
 * 本模组最大的流式文件是 9 MB；循环播放的流会把文件存两份（原版自己的 mark/reset 缓冲），两份都随流一起释放。自带音频流的
 * 声音实例（Fabric 的 {@code getAudioStream}）不经过这里；本模组、Wathe 和 NoellesRoles 都没有这样的声音。
 */
public final class StreamedSoundBuffer {
    private StreamedSoundBuffer() {
    }

    /**
     * Reads {@code resource} to its end, closes it and returns the same bytes from memory. Worker thread.
     * 把 {@code resource} 读到末尾并关闭，返回内存中的同一份字节。工作线程调用。
     */
    public static InputStream inMemory(InputStream resource) throws IOException {
        try (resource) {
            return new ByteArrayInputStream(resource.readAllBytes());
        }
    }
}
