package dev.caecorthus.sparkdlc.client.role.neutral.taotie;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Client seam: the Taotie's 本能透视 (owner 2026-12-13), one Wathe {@link GetInstinctHighlight} listener. While the
 * window bought in its shop is open ({@link TaotieHeadPlayerComponent#isInstinctOpen}, owner-synced, world time), a
 * living Taotie holding the instinct key outlines every living player within {@link TaotieRules#INSTINCT_RANGE} blocks
 * in its colour, through walls. Wathe does not gate the keyed path by role ({@code isInstinctEnabled()} is the raw key
 * press), so no gate needs opening; the answer is a keybind result, so the keyed-instinct blockers (Fear, the Control
 * Expert Disruptor, Natsume's hypnosis, the instinct toggle) and every {@code skip()} (100) or higher answer (a floating
 * Hanna, a hidden Survival Master, Last Stand) still hide it. Only the Taotie's own client answers; the window read comes
 * first, so every other client leaves at once.
 * 客户端接缝：饕餮的「本能透视」（所有者 2026-12-13），一个 Wathe {@link GetInstinctHighlight} 监听器。在商店购买的时段开启期间
 * （{@link TaotieHeadPlayerComponent#isInstinctOpen}，只同步给本人，按世界时间），存活的饕餮按住本能键即以其身份色隔墙描边
 * {@link TaotieRules#INSTINCT_RANGE} 格内所有存活玩家。Wathe 不按职业限制按键型本能（{@code isInstinctEnabled()} 就是原始
 * 按键状态），因此无需额外开放入口；返回的是按键型结果，所以按键本能的屏蔽（恐惧、控场专家干扰器、夏目的催眠、本能切换设置）
 * 以及任何 {@code skip()}（100）及更高优先级的答复（浮游中的汉娜、被遮挡的生存大师、背水一战）仍会隐藏它。只有饕餮自己的客户端
 * 作答；先读时段，其他客户端立即返回。
 */
public final class TaotieInstinctHooks {
    private static boolean registered;

    private TaotieInstinctHooks() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(TaotieInstinctHooks::highlight);
    }

    /** Wathe listener; {@code null} means "no opinion". / Wathe 监听器；{@code null} 表示不作答。 */
    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity target) {
        if (!(target instanceof PlayerEntity targetPlayer)) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || targetPlayer == viewer
                || !TaotieHeadPlayerComponent.KEY.get(viewer).isInstinctOpen(viewer.getWorld().getTime())) {
            return null;
        }
        if (!TaotieRules.inInstinctRange(viewer.squaredDistanceTo(targetPlayer))
                || !SparkDlcServerConnection.isConfirmedServer() || !isLivingTaotie(viewer)
                || !isShownTo(viewer, targetPlayer)) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.withKeybind(TaotieRules.INSTINCT_OUTLINE_COLOR,
                TaotieRules.INSTINCT_OUTLINE_PRIORITY);
    }

    private static boolean isLivingTaotie(ClientPlayerEntity viewer) {
        return TaotieRules.isTaotie(GameWorldComponent.KEY.get(viewer.getWorld()).getRole(viewer))
                && GameFunctions.isPlayerPlayingAndAlive(viewer)
                && !NoellesTaotieSeekerBridge.isSwallowed(viewer);
    }

    /**
     * The target gates of the other role outlines: a living participant who is not an alive spectator (Rift occupant)
     * or creative, not invisible or invisible to the viewer, not swallowed by a Taotie and not hidden from the viewer's
     * instinct by a trait ({@code SparkTraitsApi.isInstinctHidden}). A failing target gets no answer, so Wathe's own
     * rules decide it.
     * 与其他职业描边相同的目标门槛：存活的参与者，不是存活旁观者（裂隙门内）或创造模式，未隐身且对观察者不隐身，未被饕餮吞下，
     * 未被特质从观察者本能中隐藏（{@code SparkTraitsApi.isInstinctHidden}）。不满足的目标不作答，由 Wathe 自身规则判定。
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
