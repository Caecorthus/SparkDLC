/*
 * Derived from StarRailExpress DecreeVoice at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import com.mojang.text2speech.Narrator;
import com.mojang.text2speech.NarratorWindows;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.COM.COMUtils;
import com.sun.jna.platform.win32.COM.Unknown;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.platform.win32.WTypes;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import dev.caecorthus.sparkdlc.SparkDLC;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Speaks a decree aloud ("此地，禁止…。") through Minecraft's bundled text-to-speech library. Every call into the
 * library runs on ONE daemon thread, because a system speech engine may block and Windows' COM objects belong to the
 * thread that made them; a new line interrupts the one being spoken. Silent when the library reports no working engine
 * ({@code Narrator.active()} false: a headless machine, a missing speech service). This is the mod's own voice and does
 * not depend on the game's Narrator option. As in StarRailExpress: on Windows the voice is the first installed Chinese
 * male voice (classic SAPI and OneCore libraries, machine then user), spoken a little slower than the system default;
 * without one, and on every other platform, the system's default voice speaks. The system's own default is never
 * changed.
 * 通过 Minecraft 自带的文字转语音库念出律令（“此地，禁止……。”）。对该库的所有调用都在同一个守护线程上执行，因为系统语音引擎可能
 * 阻塞，且 Windows 的 COM 对象属于创建它的线程；新的一句会打断正在念的那句。当该库报告没有可用引擎时
 * （{@code Narrator.active()} 为 false：无界面机器、缺少语音服务）保持静默。这是模组自己的语音，与游戏的“复述功能”选项无关。
 * 与 StarRailExpress 相同：在 Windows 上使用第一个已安装的中文男声（传统 SAPI 与 OneCore 语音库，先本机后用户），语速比系统
 * 默认略慢；找不到时以及在其他平台上，使用系统默认语音。绝不修改系统自身的默认语音。
 */
final class DecreeVoice {
    private ExecutorService executor;
    // Touched only on the voice thread. / 仅在语音线程上访问。
    private Narrator narrator;
    private boolean closed;

    /**
     * Client start: makes the engine on the voice thread now, so the first decree is not spoken late.
     * 客户端启动：现在就在语音线程上创建引擎，免得第一条律令念晚了。
     */
    void initialize() {
        submit(this::narrator);
    }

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
            narrator = createNarrator();
        }
        return narrator;
    }

    private static Narrator createNarrator() {
        if (Platform.isWindows()) {
            try {
                return new SolemnWindowsNarrator();
            } catch (Narrator.InitializeException | RuntimeException | LinkageError error) {
                // JNA and text2speech are Minecraft's libraries, not the mod's own code.
                // JNA 与 text2speech 是 Minecraft 的库，而非本模组代码。
                SparkDLC.LOGGER.warn("Decree voice: SAPI did not start; falling back to the system narrator.", error);
            }
        }
        return Narrator.getNarrator();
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
            } catch (RuntimeException | LinkageError error) {
                // text2speech is a Minecraft library, not the mod's own code: a failing engine only costs the voice.
                // text2speech 是 Minecraft 的库而非本模组代码：引擎出错只会失去语音。
                SparkDLC.LOGGER.warn("Decree voice call failed; the decree is not spoken.", error);
            }
        });
    }

    /**
     * Windows' SAPI voice with a Chinese male voice and a slower rate. The numbers are vtable slots of sapi.h's
     * ISpVoice / ISpObjectTokenCategory / IEnumSpObjectTokens; every reference is released on the thread that took it.
     * 带中文男声与较慢语速的 Windows SAPI 语音。数字是 sapi.h 中 ISpVoice / ISpObjectTokenCategory /
     * IEnumSpObjectTokens 的虚表槽位；所有引用都在取得它的线程上释放。
     */
    private static final class SolemnWindowsNarrator extends NarratorWindows {
        private static final int SP_VOICE_SET_VOICE = 18;
        private static final int SP_VOICE_SET_RATE = 28;
        private static final int CATEGORY_SET_ID = 15;
        private static final int CATEGORY_ENUM_TOKENS = 18;
        private static final int ENUM_NEXT = 3;
        // ISpVoice::SetRate takes -10..10; -2 is a little slower than the default. / 合法范围 -10..10；-2 比默认略慢。
        private static final int RATE = -2;
        // Language 804 = zh-CN. / 语言 804 即简体中文。
        private static final String MALE_CHINESE = "Gender=Male;Language=804";
        // Newer Windows lists its Chinese male voices (Kangkang) only under OneCore; classic SAPI may hold only a
        // female one. / 新版 Windows 的中文男声（康康等）只登记在 OneCore；传统 SAPI 库可能只有女声。
        private static final String[] VOICE_CATEGORIES = {
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\Microsoft\\Speech\\Voices",
                "HKEY_LOCAL_MACHINE\\SOFTWARE\\Microsoft\\Speech_OneCore\\Voices",
                "HKEY_CURRENT_USER\\SOFTWARE\\Microsoft\\Speech\\Voices",
                "HKEY_CURRENT_USER\\SOFTWARE\\Microsoft\\Speech_OneCore\\Voices"};

        private SolemnWindowsNarrator() throws InitializeException {
            super();
            // NarratorWindows has initialised COM on this thread. A failure below costs only the timbre or the pace.
            // NarratorWindows 已在本线程初始化 COM。下面的失败只影响音色或语速。
            try {
                selectMaleVoice();
            } catch (RuntimeException | LinkageError error) {
                SparkDLC.LOGGER.warn("Decree voice: could not pick a male voice; keeping the default voice.", error);
            }
            try {
                COMUtils.checkRC(new WinNT.HRESULT(
                        _invokeNativeInt(SP_VOICE_SET_RATE, new Object[] {getPointer(), RATE})));
            } catch (RuntimeException | LinkageError error) {
                SparkDLC.LOGGER.warn("Decree voice: could not set the speaking rate; keeping the default.", error);
            }
        }

        private void selectMaleVoice() {
            for (String category : VOICE_CATEGORIES) {
                try {
                    if (selectMaleVoice(category)) {
                        return;
                    }
                } catch (RuntimeException | LinkageError error) {
                    SparkDLC.LOGGER.debug("Decree voice: cannot read voice category {}", category, error);
                }
            }
            SparkDLC.LOGGER.warn("Decree voice: no Chinese male voice is installed; the system's default voice "
                    + "speaks. Installing a Windows Chinese male voice pack changes that.");
        }

        private boolean selectMaleVoice(String categoryId) {
            PointerByReference categoryPointer = new PointerByReference();
            COMUtils.checkRC(Ole32.INSTANCE.CoCreateInstance(
                    new Guid.CLSID("{A910187F-0C7A-45AC-92CC-59EDAFB77B53}"), null, WTypes.CLSCTX_INPROC_SERVER,
                    new Guid.IID("{2D3D3845-39AF-4850-BBF9-40B49780011D}"), categoryPointer));
            NativeObject category = new NativeObject(categoryPointer.getValue());
            try {
                // Read-only: no token is copied, no registry key made, the system default voice is not changed.
                // 只读枚举：不复制 token、不创建注册表项，也不修改系统默认音色。
                category.call(CATEGORY_SET_ID, new WString(categoryId), 0);
                PointerByReference enumPointer = new PointerByReference();
                category.call(CATEGORY_ENUM_TOKENS, new WString(MALE_CHINESE), null, enumPointer);
                NativeObject tokens = new NativeObject(enumPointer.getValue());
                try {
                    while (true) {
                        PointerByReference tokenPointer = new PointerByReference();
                        IntByReference fetched = new IntByReference();
                        tokens.call(ENUM_NEXT, 1, tokenPointer, fetched);
                        Pointer token = tokenPointer.getValue();
                        if (token == null) {
                            return false;
                        }
                        NativeObject selected = new NativeObject(token);
                        try {
                            if (fetched.getValue() != 1) {
                                return false;
                            }
                            COMUtils.checkRC(new WinNT.HRESULT(
                                    _invokeNativeInt(SP_VOICE_SET_VOICE, new Object[] {getPointer(), token})));
                            SparkDLC.LOGGER.info("Decree voice: Chinese male voice selected from {}", categoryId);
                            return true;
                        } catch (RuntimeException error) {
                            SparkDLC.LOGGER.debug("Decree voice: SAPI cannot use this voice; trying the next", error);
                        } finally {
                            selected.Release();
                        }
                    }
                } finally {
                    tokens.Release();
                }
            } finally {
                category.Release();
            }
        }
    }

    private static final class NativeObject extends Unknown {
        private NativeObject(Pointer pointer) {
            super(pointer);
        }

        private void call(int index, Object... arguments) {
            Object[] all = new Object[arguments.length + 1];
            all[0] = getPointer();
            System.arraycopy(arguments, 0, all, 1, arguments.length);
            COMUtils.checkRC(new WinNT.HRESULT(_invokeNativeInt(index, all)));
        }
    }
}
