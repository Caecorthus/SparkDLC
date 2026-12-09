/*
 * Derived from StarRailExpress BackworldOutlineGlowMixin at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostRealmClientState;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The realm's mutual outline (StarRailExpress's {@code BACKWORLD_OUTLINE}, design section 1 item 8): while a realm is
 * open, a living participant who is not the realm's ghost sees every other living participant who is not the realm's
 * ghost outlined through walls in one cyan-white, {@link #COLOR}, without the instinct key. The ghost sees none of it
 * and is never outlined by it. The colour is the same for everyone, so it tells nobody's role or side.
 *
 * <p><b>Fill absence only.</b> {@link #resolve} is called by {@code WatheClientSackGhostRealmOutlineMixin} on the
 * value {@code WatheClient.getInstinctHighlight} is about to return, and answers only when that value is -1 (no
 * outline): every outline another rule already gives (a killer's held instinct, a role's mark, the Rival Blades' glow,
 * the Judge's sentence) keeps its colour, and every veto that cancels at HEAD or wraps the method (Fear, the Phantom,
 * smoke, the blackout, an instinct cloak) still hides its target, because those run outside this point. An explicit
 * {@code skip()} of the highlight event is honoured too. It is deliberately NOT an event listener with
 * {@code HighlightResult.always}: the event keeps the single highest-priority answer, so a low priority would be
 * masked by any role's key-bound answer while the key is up (the faction fallback answers for every player), and a
 * high one would repaint role outlines and override {@code skip()}.</p>
 *
 * <p>Not outlined, by the gates every role outline shares: a spectator, an invisible player (the Shroud art, the
 * Phantom), a swallowed player, a trait-hidden one. StarRailExpress forced vanilla glowing, which also shows invisible
 * players; here the realm reveals no one a role or an item hides.</p>
 *
 * 里世界的同界描边（StarRailExpress 的 {@code BACKWORLD_OUTLINE}，设计第 1 节第 8 项）：里世界开启期间，不是该里世界布袋鬼的存活参与者
 * 会隔墙看到其他每名同样不是布袋鬼的存活参与者，统一为青白色 {@link #COLOR}，无需本能键。布袋鬼看不到这些描边，也不会被它描边。
 * 所有人颜色相同，因此不透露任何人的职业或阵营。
 *
 * <p><b>只填补空缺。</b>{@link #resolve} 由 {@code WatheClientSackGhostRealmOutlineMixin} 在
 * {@code WatheClient.getInstinctHighlight} 即将返回时调用，仅当返回值为 -1（无描边）时作答：其他规则已给出的描边（杀手按住的本能、
 * 职业标记、对立双刃的发光、法官的判决）保留原色；在 HEAD 取消或包裹该方法的否决（恐惧、幻影、烟雾、熄灯、本能遮蔽）照常隐藏目标，
 * 因为它们运行在此点之外。高亮事件的显式 {@code skip()} 同样被尊重。这里有意不做成返回 {@code HighlightResult.always} 的事件监听器：
 * 事件只保留优先级最高的一个答复，低优先级会在按键松开时被任何职业的按键型答复遮住（阵营后备对每名玩家都作答），高优先级则会改写
 * 职业描边并压过 {@code skip()}。</p>
 *
 * <p>按所有职业描边共用的门槛，以下不描边：旁观者、隐身玩家（隐身诡物、幻影）、被吞下的玩家、被词条隐藏的玩家。StarRailExpress 强制
 * 原版发光，隐身玩家也会显示；这里里世界不会暴露任何被职业或物品隐藏的人。</p>
 */
public final class SackGhostRealmOutline {
    /** StarRailExpress's cyan-white of the same-realm outline. / StarRailExpress 同界描边的青白色。 */
    public static final int COLOR = 0x7FE7E0;

    private SackGhostRealmOutline() {
    }

    /**
     * {@code originalColor} unless it is -1 and the realm's outline applies to {@code entity}; then {@link #COLOR}.
     * The first test is one static read, so outside a realm this per-entity, per-frame path leaves at once.
     * 返回 {@code originalColor}；仅当其为 -1 且里世界描边适用于 {@code entity} 时返回 {@link #COLOR}。第一个判断只是一次静态读取，
     * 因此没有里世界时这条逐实体、逐帧的路径立即返回。
     */
    public static int resolve(int originalColor, Entity entity) {
        if (originalColor != -1 || !SackGhostRealmClientState.open() || !(entity instanceof PlayerEntity target)) {
            return originalColor;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity viewer = client.player;
        if (viewer == null || viewer == target || !SackGhostRealmFx.inRealm(client)
                || isRealmGhost(viewer) || isRealmGhost(target) || !isShownTo(viewer, target)) {
            return originalColor;
        }
        // A HEAD hook may have skipped the event dispatch; honour an explicit skip (the Judge fallback's rule).
        // 某个 HEAD 钩子可能跳过了事件派发；尊重显式的 skip（与法官后备色的规则相同）。
        GetInstinctHighlight.HighlightResult event = GetInstinctHighlight.EVENT.invoker().getHighlight(target);
        return event != null && event.isSkip() ? originalColor : COLOR;
    }

    /** The open realm's ghost: by the realm payload's owner id, or by its synced form. / 开启中里世界的布袋鬼。 */
    private static boolean isRealmGhost(PlayerEntity player) {
        return player.getId() == SackGhostRealmClientState.ownerEntityId()
                || SackGhostForms.has(player, SackGhostFormComponent.REALM);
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
