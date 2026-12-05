package dev.caecorthus.sparkdlc.client.item.noose;

import dev.caecorthus.sparkdlc.client.hooks.WitchInstinctSuppressionClientHooks;
import dev.caecorthus.sparkdlc.client.render.LocalViewerSnapshot;
import dev.caecorthus.sparkdlc.item.noose.NooseEntity;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.hiro.HiroRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Client seam: Wathe {@link GetInstinctHighlight} listener for the Noose only. Effective killers (Impostor counts,
 * Conscience does not; {@link SparkTraitsApi#isEffectiveKiller}) who are playing and alive, and spectators with
 * spectator information (the Seeker car's rule), see every noose through walls in 二阶堂希罗's colour while the instinct
 * key is held ({@code withKeybind}, so the Control Expert Disruptor gate, the instinct toggle setting and the blackout
 * key release stay in force); everyone else gets no answer (Wathe draws no outline on such an entity). Priority
 * {@code SUPPRESSION_PRIORITY - 1}, the Seeker device and Hunter trap slot, so fear/obscure suppression still wins.
 * The Seeker listener returns null for this kind ({@code SeekerInstinctRules.deviceOutline}), so this one decides.
 * 客户端接缝：仅针对套绳的 Wathe {@link GetInstinctHighlight} 监听器。参与且存活的有效杀手（内鬼算，善良不算；
 * {@link SparkTraitsApi#isEffectiveKiller}）以及可见旁观信息的旁观者（与搜寻者小车的规则相同）在按住本能键时以二阶堂希罗的
 * 颜色透视所有套绳（{@code withKeybind}，因此控场专家干扰器、本能切换设置与熄灯松键仍然生效）；其他人不作答（Wathe 不会为
 * 这种实体画描边）。优先级为 {@code SUPPRESSION_PRIORITY - 1}，与搜寻者设备、猎人陷阱同一档，恐惧/遮蔽压制仍然优先。
 * 搜寻者监听器对这一种类返回 null（{@code SeekerInstinctRules.deviceOutline}），由这里决定。
 */
public final class NooseInstinctClientHooks {
    public static final int HIGHLIGHT_PRIORITY = WitchInstinctSuppressionClientHooks.SUPPRESSION_PRIORITY - 1;
    private static boolean registered;

    private NooseInstinctClientHooks() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(NooseInstinctClientHooks::highlight);
    }

    // Wathe asks this for every visible entity several times per frame: stay allocation-free for other entities.
    // Wathe 每帧对每个可见实体多次询问：对其他实体保持无分配。
    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity target) {
        if (!(target instanceof NooseEntity) || !SparkDlcServerConnection.isConfirmedServer()) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null) {
            return null;
        }
        boolean sees = NooseClientRules.instinctSeesNoose(WatheClient.canSeeSpectatorInformation(),
                LocalViewerSnapshot.playingAndAlive(viewer),
                SparkTraitsApi.isEffectiveKiller(LocalViewerSnapshot.role(viewer), viewer));
        return sees ? GetInstinctHighlight.HighlightResult.withKeybind(HiroRules.COLOR, HIGHLIGHT_PRIORITY) : null;
    }
}
