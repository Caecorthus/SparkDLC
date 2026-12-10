/*
 * Derived from StarRailExpress DecreeVoice at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import com.mojang.text2speech.Narrator;
import dev.caecorthus.sparkdlc.SparkDLC;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Speaks a decree aloud ("此地，禁止…。") with the system voice of Minecraft's bundled text-to-speech library. Every
 * call into the library runs on ONE daemon thread that is started by the first line spoken, because a system speech
 * engine may block; a new line interrupts the one being spoken. Silent when the library reports no working engine
 * ({@code Narrator.active()} false: a headless machine, a missing speech service). This is the mod's own voice and does
 * not depend on the game's Narrator option, as in StarRailExpress. Not ported: StarRailExpress's own Windows SAPI
 * client that picked a male voice through raw COM calls; the system's default voice speaks here on every platform.
 * 用 Minecraft 自带的文字转语音库以系统语音念出律令（“此地，禁止……。”）。对该库的所有调用都在同一个守护线程上执行，该线程由第一句
 * 念白启动，因为系统语音引擎可能阻塞；新的一句会打断正在念的那句。当该库报告没有可用引擎时（{@code Narrator.active()} 为 false：
 * 无界面机器、缺少语音服务）保持静默。这是模组自己的语音，与游戏的“复述功能”选项无关，与 StarRailExpress 相同。未移植：
 * StarRailExpress 通过原始 COM 调用挑选男声的 Windows SAPI 客户端；这里在所有平台上都使用系统默认语音。
 */
final class DecreeVoice {
    private ExecutorService executor;
    // Touched only on the voice thread. / 仅在语音线程上访问。
    private Narrator narrator;
    private boolean closed;

    /** Speaks {@code text}, interrupting what is being spoken. Never blocks the caller. / 念出 text 并打断正在念的内容。从不阻塞调用方。 */
    void say(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        submit(() -> {
            if (narrator().active()) {
                narrator.say(text, true);
            }
        });
    }

    /** Stops what is being spoken (leaving the server). / 停止正在念的内容（离开服务器时）。 */
    void clear() {
        synchronized (this) {
            if (executor == null) {
                return;
            }
        }
        submit(() -> {
            if (narrator != null) {
                narrator.clear();
            }
        });
    }

    /** Client stop: releases the engine and lets the thread end. / 客户端停止：释放引擎并让线程结束。 */
    synchronized void destroy() {
        if (closed) {
            return;
        }
        if (executor != null) {
            run(executor, () -> {
                if (narrator != null) {
                    narrator.destroy();
                    narrator = null;
                }
            });
            executor.shutdown();
        }
        closed = true;
    }

    private Narrator narrator() {
        if (narrator == null) {
            narrator = Narrator.getNarrator();
        }
        return narrator;
    }

    private synchronized void submit(Runnable action) {
        if (closed) {
            return;
        }
        if (executor == null) {
            executor = Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "SparkDLC-DecreeVoice");
                thread.setDaemon(true);
                return thread;
            });
        }
        run(executor, action);
    }

    private static void run(ExecutorService executor, Runnable action) {
        executor.execute(() -> {
            try {
                action.run();
            } catch (RuntimeException error) {
                // text2speech is a Minecraft library, not the mod's own code: a failing engine only costs the voice.
                // text2speech 是 Minecraft 的库而非本模组代码：引擎出错只会失去语音。
                SparkDLC.LOGGER.warn("Decree voice call failed; the decree is not spoken.", error);
            }
        });
    }
}
