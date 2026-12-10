/*
 * Derived from StarRailExpress DecreeClient (accept, cameraPressure, the exposure overlay) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeImpactS2CPayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

/**
 * The moment a decree is issued, for everyone the server found inside the new domain
 * ({@code sparkdlc:decree_impact}): a white-gold wash over the screen for 0.65 s, 0.45 s of camera tremble
 * ({@code DecreeCameraPressureMixin}), the beacon sound and the spoken line. Presentation only; nothing here changes
 * the player, the view direction or a setting. Client thread, except the voice ({@link DecreeVoice}).
 * 律令颁布的一瞬间，作用于服务端判定身处新领域内的每个人（{@code sparkdlc:decree_impact}）：0.65 秒覆盖全屏的白金色曝光、0.45 秒的镜头
 * 震颤（{@code DecreeCameraPressureMixin}）、信标音效与念白。纯展示；这里不改变玩家、视角方向或任何设置。客户端线程，语音除外
 * （{@link DecreeVoice}）。
 */
public final class DecreeImpactFx {
    public static final String SPEECH_KEY = "speech.sparkdlc.decree_mage";
    /**
     * StarRailExpress's {@code SimpleSoundInstance.forUI(BEACON_ACTIVATE, 0.65F, 0.3F)}: that method's arguments are
     * (pitch, volume), so the beacon plays low and quiet. / StarRailExpress 的
     * {@code SimpleSoundInstance.forUI(BEACON_ACTIVATE, 0.65F, 0.3F)}：该方法的参数是（音高，音量），因此信标声低沉而轻。
     */
    public static final float SOUND_PITCH = 0.65F;
    public static final float SOUND_VOLUME = 0.3F;

    private static final DecreeVoice VOICE = new DecreeVoice();
    /** {@code System.nanoTime()} of the last impact; 0 = none. / 上次冲击的 {@code System.nanoTime()}；0 表示没有。 */
    private static long impactAtNanos;

    private DecreeImpactFx() {
    }

    /** Receiver of {@code sparkdlc:decree_impact}; play handlers run on the client thread. / {@code sparkdlc:decree_impact} 的接收器；播放阶段处理器在客户端线程运行。 */
    static void accept(MinecraftClient client, DecreeImpactS2CPayload payload) {
        Decree decree = Decree.byId(payload.decreeId());
        if (client == null || client.player == null || client.world == null || decree == null) {
            return;
        }
        impactAtNanos = System.nanoTime();
        client.getSoundManager().play(
                PositionedSoundInstance.master(SoundEvents.BLOCK_BEACON_ACTIVATE, SOUND_PITCH, SOUND_VOLUME));
        VOICE.say(Text.translatable(SPEECH_KEY, Text.translatable(decree.translationKey())).getString());
    }

    /** Leaving the server: no wash, no tremble, no half-spoken line. / 离开服务器：不留曝光、震颤或念到一半的句子。 */
    static void clear() {
        impactAtNanos = 0L;
        VOICE.clear();
    }

    /** Client start: warms the voice engine off-thread. / 客户端启动：在后台线程预热语音引擎。 */
    static void initialize() {
        VOICE.initialize();
    }

    static void destroy() {
        VOICE.destroy();
    }

    /**
     * The wash. Drawn even with the HUD hidden (F1), as in StarRailExpress: it is the cast itself, not a HUD line.
     * 曝光叠层。即使隐藏 HUD（F1）也绘制，与 StarRailExpress 相同：它是施放本身，而不是一行 HUD。
     */
    static void renderFlash(DrawContext context) {
        int alpha = DecreeBannerRules.flashAlpha(elapsedSeconds());
        if (alpha > 0) {
            context.fill(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                    DecreeBannerRules.argb(alpha, DecreeBannerRules.FLASH_RGB));
        }
    }

    /** Blocks of camera tremble right now; 0 outside the 0.45 s after an impact. / 此刻镜头震颤的幅度（格）；冲击后 0.45 秒以外为 0。 */
    public static float cameraPressure() {
        return DecreeBannerRules.cameraPressure(elapsedSeconds());
    }

    private static double elapsedSeconds() {
        if (impactAtNanos == 0L) {
            return -1.0D;
        }
        double elapsed = (System.nanoTime() - impactAtNanos) / 1_000_000_000.0D;
        if (elapsed >= DecreeBannerRules.FLASH_SECONDS) {
            impactAtNanos = 0L;
            return -1.0D;
        }
        return Math.max(0.0D, elapsed);
    }
}
