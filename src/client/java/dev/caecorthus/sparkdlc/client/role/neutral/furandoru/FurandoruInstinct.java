/*
 * Derived from StarRailExpress RoleInstinctRegister (the Devil's Sister's own instinct) at commit eaabe9d
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Client seam: the Devil's Sister's own instinct, one Wathe {@link GetInstinctHighlight} listener. While she lives,
 * holding the instinct key outlines every other living player through walls in
 * {@link FurandoruRules#INSTINCT_COLOR}. A keyed result needs no killer rights: Wathe shows a keyed event highlight to
 * anyone who holds the key (the Lone Walker's and Koko's precedent), so the instinct works for this neutral without a
 * server grant. It is an ordinary keyed instinct: the keyed-instinct blockers (Fear, the Control Expert Disruptor,
 * Natsume's hypnosis, a blackout for a lone neutral, the instinct toggle) and every {@code skip()} (100) or higher
 * answer still hide it. {@link #usesKillerStyleInstinctLight} gives her the killers' instinct light while the key is
 * held (StarRailExpress: instinct and night vision), asked by {@code InstinctLightGateMixin}.
 * 客户端接缝：恶魔之妹自己的本能，一个 Wathe {@link GetInstinctHighlight} 监听器。她存活时按住本能键，会以
 * {@link FurandoruRules#INSTINCT_COLOR} 隔墙描边其他每名存活玩家。需按键的结果不要求杀手权限：Wathe 对任何按住本能键的人显示
 * 需按键的事件高亮（孤行者与可可的先例），因此这名中立无需服务端授权即可使用本能。它是普通的按键本能：按键本能的屏蔽（恐惧、控场
 * 专家干扰器、夏目的催眠、单独中立遇到的停电、本能切换设置）以及任何 {@code skip()}（100）及更高优先级的答复仍会隐藏它。
 * {@link #usesKillerStyleInstinctLight} 让她在按住按键时获得杀手式的本能亮度（StarRailExpress：本能与夜视），由
 * {@code InstinctLightGateMixin} 询问。
 */
public final class FurandoruInstinct {
    private static boolean registered;

    private FurandoruInstinct() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(FurandoruInstinct::highlight);
    }

    /**
     * Wathe listener; {@code null} means "no opinion". The viewer's real role comes first, so this per-entity,
     * per-frame path leaves at once on every other client.
     * Wathe 监听器；{@code null} 表示不作答。先看观察者的真实职业，因此这条逐实体、逐帧的路径在其他所有客户端上立即返回。
     */
    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity target) {
        if (!(target instanceof PlayerEntity targetPlayer)) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || targetPlayer == viewer || !isLivingFurandoru(viewer)
                || !isShownTo(viewer, targetPlayer)) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.withKeybind(FurandoruRules.INSTINCT_COLOR,
                FurandoruInstinctRules.OWN_INSTINCT_PRIORITY);
    }

    /** Whether the local player gets the killers' instinct light now. / 本地玩家此刻是否获得杀手式本能亮度。 */
    public static boolean usesKillerStyleInstinctLight() {
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null) {
            return false;
        }
        return FurandoruInstinctRules.usesKillerStyleInstinctLight(
                SparkDlcServerConnection.isConfirmedServer(),
                FurandoruRules.isFurandoru(GameWorldComponent.KEY.get(viewer.getWorld()).getRole(viewer)),
                GameFunctions.isPlayerPlayingAndAlive(viewer),
                WatheClient.isInstinctEnabled());
    }

    private static boolean isLivingFurandoru(ClientPlayerEntity viewer) {
        return FurandoruRules.isFurandoru(GameWorldComponent.KEY.get(viewer.getWorld()).getRole(viewer))
                && SparkDlcServerConnection.isConfirmedServer()
                && GameFunctions.isPlayerPlayingAndAlive(viewer)
                && !NoellesTaotieSeekerBridge.isSwallowed(viewer);
    }

    /**
     * The target gates of the other role outlines (Koko's): a living participant who is not an alive spectator or
     * creative, not invisible or invisible to the viewer, not swallowed by a Taotie and not hidden from the viewer's
     * instinct by a trait. A failing target gets no answer, so Wathe's own rules decide it.
     * 与其他职业描边（可可）相同的目标门槛：存活的参与者，不是存活旁观者或创造模式，未隐身且对观察者不隐身，未被饕餮吞下，
     * 未被特质从观察者本能中隐藏。不满足的目标不作答，由 Wathe 自身规则判定。
     */
    private static boolean isShownTo(ClientPlayerEntity viewer, PlayerEntity target) {
        return GameFunctions.isPlayerPlayingAndAlive(target)
                && !GameFunctions.isPlayerSpectatingOrCreative(target)
                && !target.isInvisible()
                && !target.isInvisibleTo(viewer)
                && !NoellesTaotieSeekerBridge.isSwallowed(target)
                && !SparkTraitsApi.isInstinctHidden(viewer, target);
    }
}
