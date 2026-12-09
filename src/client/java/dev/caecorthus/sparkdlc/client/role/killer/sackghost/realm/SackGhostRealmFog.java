/*
 * Derived from StarRailExpress WorldRendererMixin (the OTHERWORLD_AURA fog branch) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindView;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.FogShape;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.MathHelper;

/**
 * The realm's fog for non-killers (StarRailExpress: fog 0..17 blocks for a non-killer holding
 * {@code OTHERWORLD_AURA}, on maps with fog): while a realm is open for a local player who is not killer-side
 * ({@link SackGhostRealmFx#fogged}), the terrain fog is pulled in to start at 0 and end at 17 blocks, spherical, on
 * maps where Wathe's own fog applies. "Applies" is Wathe's condition in its {@code WorldRendererMixin} wrap of
 * {@code BackgroundRenderer.applyFog}: the train component says foggy and the player has no Blindness. A blinded
 * player therefore keeps vanilla's shorter Blindness fog (StarRailExpress, which replaced the Blindness fog too, put the
 * realm's 17 blocks first); that also keeps this clear of the blackout line vision, which works on the Blindness fog
 * at the same call site.
 *
 * <p>Applied like the Blind's and the blackout's fog adjustments: right before the single {@code setupTerrain} call in
 * {@code WorldRenderer#render}, after vanilla's or Wathe's {@code applyFog(FOG_TERRAIN)} ({@code SackGhostRealmFogMixin}
 * targets the call site, which Sodium's {@code setupTerrain} overwrite leaves in place). The fog eases with the realm's
 * strength (18 ticks in, 12 out) and never lengthens a fog that is already shorter. Off for the Blind, whose view
 * lifts the fog at this same point.</p>
 *
 * 里世界中非杀手的雾（StarRailExpress：有雾的地图上，持有 {@code OTHERWORLD_AURA} 的非杀手雾距为 0..17 格）：里世界对不属于杀手方的
 * 本地玩家开启期间（{@link SackGhostRealmFx#fogged}），在 Wathe 自身的雾生效的地图上，地形雾被拉近为 0 起、17 格止的球形雾。
 * “生效”即 Wathe 在其 {@code WorldRendererMixin} 包装 {@code BackgroundRenderer.applyFog} 时的条件：列车组件为有雾，且玩家没有失明。
 * 因此失明的玩家保留原版更短的失明雾（StarRailExpress 连失明雾也一并替换，并让里世界的 17 格优先）；这也使它不会与在同一调用处
 * 处理失明雾的熄灯线条视野冲突。
 *
 * <p>做法与盲人及熄灯的雾调整相同：在 {@code WorldRenderer#render} 中唯一一次 {@code setupTerrain} 调用之前、原版或 Wathe 的
 * {@code applyFog(FOG_TERRAIN)} 之后（{@code SackGhostRealmFogMixin} 注入调用处，Sodium 覆写 {@code setupTerrain} 方法体不影响它）。
 * 雾随里世界强度渐变（18 刻入、12 刻出），不会把本来更短的雾拉长。盲人不生效，其视图在同一位置抬高雾。</p>
 */
public final class SackGhostRealmFog {
    static final float FOG_START = 0.0F;
    static final float FOG_END = 17.0F;

    private SackGhostRealmFog() {
    }

    /** {@code WorldRenderer#render}, right before {@code setupTerrain}; render thread. / 渲染线程。 */
    public static void beforeTerrainSetup() {
        // One static read: every frame without a realm leaves here. / 一次静态读取：没有里世界的帧在此返回。
        if (!SackGhostRealmFx.fogged()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        TrainWorldComponent train = WatheClient.getTrainComponent();
        if (player == null || train == null || !train.isFoggy()
                || player.hasStatusEffect(StatusEffects.BLINDNESS)
                || !SackGhostRealmFx.hasVisuals() || BlindView.isActive(client)) {
            return;
        }
        float strength = SackGhostRealmFx.strength(client.getRenderTickCounter().getTickDelta(false));
        float start = RenderSystem.getShaderFogStart();
        float end = RenderSystem.getShaderFogEnd();
        if (strength <= 0.0F || Float.isNaN(start) || Float.isNaN(end)) {
            return;
        }
        RenderSystem.setShaderFogStart(Math.min(start, MathHelper.lerp(strength, start, FOG_START)));
        RenderSystem.setShaderFogEnd(Math.min(end, MathHelper.lerp(strength, end, FOG_END)));
        RenderSystem.setShaderFogShape(FogShape.SPHERE);
    }
}
