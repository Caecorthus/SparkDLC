package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.client.hooks.WitchInstinctSuppressionClientHooks;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeMischiefPencilEntity;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.client.WatheClient;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Client half of 夏目安安's Mischief pencil (捣蛋鬼): its 3D renderer and its killer-instinct outline. Called once from
 * {@code SparkDLCClient.registerEntityRenderers()}.
 *
 * <p>Instinct: Wathe {@link GetInstinctHighlight} seam. A viewer with killer instinct (a living killer, Impostor-trait
 * holders included because {@code WatheClient.isKiller()} reads {@code canUseKillerFeatures}) or spectator information
 * sees every placed pencil through walls in her colour while holding the instinct key. Priority
 * {@code SUPPRESSION_PRIORITY - 1}, the slot of the Seeker devices and Hunter traps, so fear/obscure suppression still
 * wins and the Control Expert's Disruptor and the instinct toggle still apply (both act on Wathe's keyed check).</p>
 *
 * 夏目安安捣蛋鬼铅笔的客户端部分：3D 渲染器与杀手本能描边。由 {@code SparkDLCClient.registerEntityRenderers()} 调用一次。
 *
 * <p>本能：Wathe {@link GetInstinctHighlight} 接缝。拥有杀手本能的观察者（存活的杀手；带内鬼特质者也算，因为
 * {@code WatheClient.isKiller()} 读取 {@code canUseKillerFeatures}）或可见旁观信息者，在按住本能键时以她的颜色隔墙看到每支
 * 已放置的铅笔。优先级为 {@code SUPPRESSION_PRIORITY - 1}，与搜寻者设备、猎人陷阱同一档，因此恐惧/遮蔽压制仍然优先，
 * 控场专家干扰器与本能切换设置也依旧生效（两者都作用于 Wathe 的按键判定）。</p>
 */
public final class NatsumeMischiefClient {
    public static final int HIGHLIGHT_PRIORITY = WitchInstinctSuppressionClientHooks.SUPPRESSION_PRIORITY - 1;
    private static boolean registered;

    private NatsumeMischiefClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        NatsumeMischiefPencilRenderer.registerModels();
        EntityRendererRegistry.register(SparkDlcEntities.natsumeMischiefPencil(), NatsumeMischiefPencilRenderer::new);
        GetInstinctHighlight.EVENT.register(NatsumeMischiefClient::highlight);
    }

    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity target) {
        if (!(target instanceof NatsumeMischiefPencilEntity) || !SparkDlcServerConnection.isConfirmedServer()) {
            return null;
        }
        boolean instinct = WatheClient.canSeeSpectatorInformation()
                || (WatheClient.isPlayerPlayingAndAlive() && WatheClient.isKiller());
        return instinct
                ? GetInstinctHighlight.HighlightResult.withKeybind(NatsumeRules.COLOR, HIGHLIGHT_PRIORITY)
                : null;
    }
}
