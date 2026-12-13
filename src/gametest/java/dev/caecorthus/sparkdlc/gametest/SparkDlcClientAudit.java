package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.client.role.civilian.xiake.XiaKeClient;
import dev.caecorthus.sparkdlc.client.role.killer.dream.DreamMaskMusicClient;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.doctor4t.wathe.game.GameConstants;
import java.util.HashMap;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.sound.OggAudioStream;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * Client half of the boot check (`./gradlew runClientAudit`): starts a real client, waits for the first resource
 * reload to finish, force-applies every client mixin of the mod, then closes the game. Minecraft 1.21.1 has
 * no client game-test API, so this runs as a plain client entrypoint that does nothing unless the run sets
 * {@code -Dsparkdlc.clientAudit=true}. Before closing it also reports whether the files and key bindings that
 * {@link LegacyClientNamesFixture} planted under the old names reached the running client, and compiles the world post
 * effects of {@code WorldPostEffectsMixin}, which the game itself only loads on the first frame that needs one.
 * 启动检查的客户端部分（`./gradlew runClientAudit`）：启动真实客户端，等首次资源重载完成，强制应用本模组的全部客户端
 * mixin，然后关闭游戏。Minecraft 1.21.1 没有客户端 game-test API，因此它是一个普通的客户端入口，只有运行配置设置了
 * {@code -Dsparkdlc.clientAudit=true} 时才会动作。关闭前还会报告 {@link LegacyClientNamesFixture} 以旧名字布置的文件与按键绑定
 * 是否到达了运行中的客户端，并编译 {@code WorldPostEffectsMixin} 的世界后处理效果（游戏本身只在首个需要它们的帧才加载）。
 */
public final class SparkDlcClientAudit implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");
    private boolean done;

    @Override
    public void onInitializeClient() {
        if (!Boolean.getBoolean("sparkdlc.clientAudit")) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // The loading overlay stays up until the resource reload is over; models, fonts, shaders and lang files
            // have been read by then, so their errors are already in the log.
            // 资源重载结束前加载遮罩一直存在；此时模型、字体、着色器和语言文件都已读完，相关错误已在日志里。
            if (this.done || client.getOverlay() != null) {
                return;
            }
            this.done = true;
            MixinEnvironment.getCurrentEnvironment().audit();
            LOGGER.info("[SparkDLC client audit] resource reload finished and every client mixin applied");
            verifyMusic(client, SparkDlcSounds.DREAM_MASK_MUSIC_ID, true);
            // Wathe locks some sliders (Music at 0): the Dream theme must sit on one players hear (2026-12-12).
            // Wathe 锁定了部分滑块（音乐为 0）：巨幕配乐必须放在玩家听得到的声道上（2026-12-12）。
            if (!(client.options.getSoundVolume(DreamMaskMusicClient.CATEGORY) > 0F)) {
                throw new IllegalStateException("Dream music plays on a silenced category " + DreamMaskMusicClient.CATEGORY);
            }
            verifyMusic(client, SparkDlcSounds.REMILIA_PSYCHO_MUSIC_ID, true);
            verifyMusic(client, SparkDlcSounds.CAT_KILLER_PSYCHO_MUSIC_ID, true);
            verifyMusic(client, SparkDlcSounds.FURANDORU_CLOCK_MUSIC_ID, true);
            // Late listeners seek into the static buffer. / 中途靠近的听众需要从静态缓冲区的对应位置开始播放。
            verifyMusic(client, SparkDlcSounds.PIG_CHASE_ID, false);
            verifyInquestShots(client);
            // Files and key bindings planted under the old names before launch (LegacyClientNamesFixture).
            // 启动前以旧名字布置的文件与按键绑定（LegacyClientNamesFixture）。
            LegacyClientNamesCheck.run(client);
            // What tab completion offers for the old command spellings. / 旧命令写法在 Tab 补全中的表现。
            LegacyCommandSuggestionsCheck.run();
            compileWorldPostEffects(client);
            // Key combinations ("Alt + key") on two vanilla bindings. / 在两个原版绑定上检查组合键（“Alt + 按键”）。
            KeyComboCheck.run(client);
            // Only with TACZ Refabricated on the runtime. / 仅当运行环境里有 TACZ Refabricated 时。
            TaczCompatCheck.run(client);
            // Only when the run asked for it (-PstartupOrderDump=<directory>). / 仅在运行要求时（-PstartupOrderDump=<目录>）。
            try {
                java.nio.file.Path dump = StartupOrderDump.writeIfRequested();
                if (dump != null) {
                    LOGGER.info("[SparkDLC start-up order] wrote {}", dump.toAbsolutePath());
                }
            } catch (ReflectiveOperationException | java.io.IOException exception) {
                LOGGER.error("[SparkDLC start-up order] could not write the dump", exception);
            }
            client.scheduleStop();
        });
    }

    private static void verifyMusic(MinecraftClient client, Identifier id, boolean streamed) {
        var soundSet = client.getSoundManager().get(id);
        if (soundSet == null) throw new IllegalStateException("Missing music event " + id);
        var sound = soundSet.getSound(Random.create());
        if (sound.isStreamed() != streamed) throw new IllegalStateException("Expected stream=" + streamed + " for " + id);
        try (var source = client.getResourceManager().open(sound.getLocation());
             var audio = new OggAudioStream(source)) {
            if (!audio.read(4096).hasRemaining()) throw new IllegalStateException("No decoded samples for " + id);
            LOGGER.info("[SparkDLC client audit] Decoded {} in the Minecraft sound engine: {}", id, audio.getFormat());
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Could not decode " + id, error);
        }
    }

    /** Read the actual choices after resource reload. Public notices can still share the same name.
     * 资源重载完毕后核对面板的真实选项，公开死因仍可同名。 */
    private static void verifyInquestShots(MinecraftClient client) {
        var labels = new HashMap<String, String>();
        try {
            var reasons = XiaKeClient.class.getDeclaredMethod("reasons", MinecraftClient.class);
            reasons.setAccessible(true);
            for (Object choice : (List<?>) reasons.invoke(null, client)) {
                var id = choice.getClass().getDeclaredMethod("id");
                var label = choice.getClass().getDeclaredMethod("label");
                id.setAccessible(true);
                label.setAccessible(true);
                labels.put((String) id.invoke(choice), ((Text) label.invoke(choice)).getString());
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not read the inquest choices", failure);
        }
        String normal = labels.get(GameConstants.DeathReasons.GUN.toString());
        String pistol = labels.get(SaviorRules.PISTOL_DEATH_REASON.toString());
        if (normal == null || pistol == null || normal.equals(pistol)
                || pistol.equals("screen.sparkdlc.xia_ke.savior_shot")) {
            throw new IllegalStateException("Indistinguishable or missing shot choices: " + normal + ", " + pistol);
        }
        LOGGER.info("[SparkDLC client audit] Inquest ({}) {} / {}", client.getLanguageManager().getLanguage(), normal, pistol);
    }

    /** The managed world post effects, in their stacking order. / 受管的世界后处理效果，按叠加顺序。 */
    private static final String[] WORLD_POST_EFFECTS = {
            "sparkdlc:shaders/post/body_pain_vision.json",
            "sparkdlc:shaders/post/jester_grayscale.json",
            "sparkdlc:shaders/post/perfumer_blur.json",
            "sparkdlc:shaders/post/sack_ghost_realm.json",
            "sparkdlc:shaders/post/undercover_thermal.json",
            "sparkdlc:shaders/post/priest_heaven.json",
            "sparkdlc:shaders/post/time_stop.json"
    };

    private static void compileWorldPostEffects(MinecraftClient client) {
        for (String shader : WORLD_POST_EFFECTS) {
            try (PostEffectProcessor processor = new PostEffectProcessor(client.getTextureManager(),
                    client.getResourceManager(), client.getFramebuffer(), Identifier.of(shader))) {
                processor.setupDimensions(client.getFramebuffer().textureWidth, client.getFramebuffer().textureHeight);
                LOGGER.info("[SparkDLC client audit] post effect {} compiled", shader);
            } catch (Exception exception) {
                LOGGER.error("[SparkDLC client audit] post effect {} failed to compile", shader, exception);
            }
        }
    }
}
