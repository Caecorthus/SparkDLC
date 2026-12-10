package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.sound.OggAudioStream;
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
            verifyDreamMaskAudio(client);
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

    private static void verifyDreamMaskAudio(MinecraftClient client) {
        var soundSet = client.getSoundManager().get(SparkDlcSounds.DREAM_MASK_MUSIC_ID);
        if (soundSet == null) throw new IllegalStateException("Dream mask music is not registered by the client");
        var sound = soundSet.getSound(Random.create());
        if (!sound.isStreamed()) throw new IllegalStateException("Dream mask music is not streamed");
        try (var source = client.getResourceManager().open(sound.getLocation());
             var audio = new OggAudioStream(source)) {
            if (!audio.read(4096).hasRemaining()) throw new IllegalStateException("Dream mask music has no decoded samples");
            LOGGER.info("[SparkDLC client audit] Dream mask music decoded in the Minecraft sound engine: {}",
                    audio.getFormat());
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Dream mask music could not be decoded", error);
        }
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
