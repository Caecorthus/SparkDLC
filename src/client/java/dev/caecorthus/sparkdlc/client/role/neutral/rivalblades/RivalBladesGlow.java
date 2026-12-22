/*
 * Derived from StarRailExpress RivalBladesClient (outline colours, instinct override) at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPresentation;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight.HighlightResult;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The duel's outlines on every client (spec §7.3, owner text "全图发光"; D1/D5 of the integration notes):
 * <ul>
 *   <li>every glowing duellist (DUELING only: a finished duel clears the winner's outline, owner 2026-12-12) is
 *   outlined for every viewer, without the instinct key, crimson / azure by side ({@code always},
 *   {@link #GLOW_PRIORITY}); the Grand Witch's
 *   Fear veto spares these targets ({@code WatheClientFearInstinctMixin}), the other vetoes (Phantom, Undercover, smoke,
 *   blackout) still hide them. {@code RivalDuelTrackingMixin} keeps them tracked and
 *   {@code RivalBladesRenderDistanceMixin} drawn at any distance within the loaded world;</li>
 *   <li>a viewer with the winner's see-all ({@link RivalDuelWorldComponent#seesAll}: pending, or the neutral choice)
 *   holding the instinct key sees every other living player in gold (the Koko instinct-all pattern; {@code withKeybind},
 *   {@link #SEE_ALL_PRIORITY});</li>
 *   <li>a living DUELING duellist's own instinct is off ({@link #blocksOwnInstinct}, read by
 *   {@code RivalBladesInstinctGateMixin}): "杀死宿敌前杀手本能无法透视任何人".</li>
 * </ul>
 * Everything reads the synced duel table only (never a role), and only on a confirmed SparkDLC server.
 * 决斗在每个客户端上的描边（规格 §7.3，所有者原文“全图发光”；集成说明 D1/D5）：
 * <ul>
 *   <li>每名发光的决斗者（仅限决斗中：决斗结束即清除胜者的描边，所有者 2026-12-12）对所有观察者都有描边，无需本能键，
 *   按阵营方为红 / 蓝（{@code always}，{@link #GLOW_PRIORITY}）；大魔女的恐惧否决对这些目标豁免（{@code WatheClientFearInstinctMixin}），其他否决
 *   （幻影、卧底、烟雾、停电）仍会隐藏它们。{@code RivalDuelTrackingMixin} 让它们一直被追踪，{@code RivalBladesRenderDistanceMixin}
 *   让它们在已加载的世界内任意距离都会绘制；</li>
 *   <li>拥有胜者全场透视的观察者（{@link RivalDuelWorldComponent#seesAll}：待选择，或选择了中立）按住本能键时，以金色看到其他所有存活
 *   玩家（沿用可可的全员透视写法；{@code withKeybind}，{@link #SEE_ALL_PRIORITY}）；</li>
 *   <li>存活且在决斗中的决斗者自身本能关闭（{@link #blocksOwnInstinct}，由 {@code RivalBladesInstinctGateMixin} 读取）：
 *   “杀死宿敌前杀手本能无法透视任何人”。</li>
 * </ul>
 * 一切只读取同步的决斗表（从不读职业），且只在已确认的 SparkDLC 服务器上生效。
 */
public final class RivalBladesGlow {
    /** Above Wathe's PRIORITY_HIGH, as the Final Moment. / 高于 Wathe 的 PRIORITY_HIGH，与终局时刻相同。 */
    public static final int GLOW_PRIORITY = HighlightResult.PRIORITY_HIGH + 1;
    /** Koko's instinct-all level. / 与可可全员透视相同的等级。 */
    public static final int SEE_ALL_PRIORITY = 90;

    private static boolean registered;

    private RivalBladesGlow() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(RivalBladesGlow::highlight);
    }

    /**
     * Wathe listener; {@code null} = no opinion. The table lookup comes first: outside a Rival Blades round the table is
     * empty, so this per-entity, per-frame path leaves at once.
     * Wathe 监听器；{@code null} 表示不作答。先查表：没有对立双刃的对局中表是空的，这条逐实体、逐帧的路径会立即返回。
     */
    static @Nullable HighlightResult highlight(Entity target) {
        if (!(target instanceof PlayerEntity player)) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || viewer == player
                || RivalDuelWorldComponent.KEY.get(viewer.getWorld()).isEmpty()
                || !SparkDlcServerConnection.isConfirmedServer()) {
            return null;
        }
        Integer color = glowColor(player);
        if (color != null && !player.isInvisibleTo(viewer)) {
            return HighlightResult.always(color, GLOW_PRIORITY);
        }
        if (RivalDuelWorldComponent.seesAll(viewer) && GameFunctions.isPlayerPlayingAndAlive(viewer)
                && isShownTo(viewer, player)) {
            return HighlightResult.withKeybind(RivalBladesRules.GOLD, SEE_ALL_PRIORITY);
        }
        return null;
    }

    /**
     * The outline colour of a glowing duellist, or null. Also the exemption of the Fear veto.
     * 发光决斗者的描边颜色，或 null。也是恐惧否决的豁免判定。
     */
    public static @Nullable Integer glowColor(@Nullable Entity target) {
        if (!(target instanceof PlayerEntity player)) {
            return null;
        }
        Duellist row = RivalDuelWorldComponent.entry(player);
        if (row == null || !RivalBladesPresentation.glows(row) || !GameFunctions.isPlayerPlayingAndAlive(player)
                || GameFunctions.isPlayerSpectatingOrCreative(player)) {
            return null;
        }
        return RivalBladesRules.sideColor(row.side(), row.dueling());
    }

    /**
     * Whether {@code entity} is a glowing duellist drawn at any distance (cheap table lookup first).
     * {@code entity} 是否为在任意距离都绘制的发光决斗者（先做开销很小的查表）。
     */
    public static boolean drawsFar(Entity entity) {
        return entity instanceof PlayerEntity player && RivalDuelWorldComponent.entry(player) != null
                && glowColor(player) != null;
    }

    /**
     * Whether the local player's keyed instinct is off: a living DUELING duellist on a confirmed server.
     * 本地玩家的按键本能是否关闭：已确认服务器上存活且在决斗中的决斗者。
     */
    public static boolean blocksOwnInstinct() {
        ClientPlayerEntity self = MinecraftClient.getInstance().player;
        return self != null && RivalDuelWorldComponent.isDueling(self)
                && SparkDlcServerConnection.isConfirmedServer() && GameFunctions.isPlayerPlayingAndAlive(self);
    }

    /** The gates every role outline uses (Koko's). / 所有职业描边共用的门槛（与可可相同）。 */
    private static boolean isShownTo(ClientPlayerEntity viewer, PlayerEntity target) {
        return GameFunctions.isPlayerPlayingAndAlive(target)
                && !GameFunctions.isPlayerSpectatingOrCreative(target)
                && !target.isInvisible()
                && !target.isInvisibleTo(viewer)
                && !NoellesTaotieSeekerBridge.isSwallowed(target)
                && !SparkTraitsApi.isInstinctHidden(viewer, target);
    }
}
