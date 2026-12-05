package dev.caecorthus.sparkdlc.client.role.neutral.koko;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoComponent;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Client seam: Koko's single Wathe {@link GetInstinctHighlight} listener. While she is a living Koko, holding the
 * instinct key outlines every living split-screen holder ({@code KokoComponent.splitScreenHolders()}, refreshed by the
 * server) in her colour through walls, and for 15 s after a successful stream ({@code isInstinctAll}) every other
 * living player (owner 2026-11-13 and 2026-12-04: the instinct key is required, so the answer is a keybind result,
 * never {@code always}). Only her own client answers, from the owner-synced {@link KokoComponent}. It is an ordinary
 * keyed instinct: the keyed-instinct blockers (Fear, the Control Expert Disruptor, Natsume's hypnosis, the instinct
 * toggle) and every {@code skip()} (100) or higher answer (a floating Hanna, a hidden Survival Master, Last Stand)
 * still hide it. Nobody sees her through walls because of her stream.
 * 客户端接缝：可可唯一的 Wathe {@link GetInstinctHighlight} 监听器。只要她是存活的可可，按住本能键就会以她的身份色隔墙描边
 * 所有存活的分屏持有者（{@code KokoComponent.splitScreenHolders()}，由服务端刷新）；直播成功后的 15 秒内
 * （{@code isInstinctAll}）则描边其他所有存活玩家（所有者 2026-11-13 与 2026-12-04：必须按本能键，因此返回的是按键型结果，从不
 * 是 {@code always}）。只有她自己的客户端作答，数据来自只同步给本人的 {@link KokoComponent}。它是普通的按键本能：按键本能的
 * 屏蔽（恐惧、控场专家干扰器、夏目的催眠、本能切换设置）以及任何 {@code skip()}（100）及更高优先级的答复（浮游中的汉娜、被遮挡的生存
 * 大师、背水一战）仍会隐藏它。没有人会因为她的直播而隔墙看到她。
 */
public final class KokoInstinctHooks {
    private static boolean registered;

    private KokoInstinctHooks() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(KokoInstinctHooks::highlight);
    }

    /**
     * Wathe listener; {@code null} means "no opinion". The component read comes first: it holds no holder and no "see
     * everyone" window on every client but a Koko's, so this per-entity, per-frame path leaves at once for everyone
     * else.
     * Wathe 监听器；{@code null} 表示不作答。先读组件：除了可可，所有客户端的组件里都没有分屏持有者，也没有“全员透视”时段，
     * 这条逐实体、逐帧的路径对其他人立即返回。
     */
    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity target) {
        if (!(target instanceof PlayerEntity targetPlayer)) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || targetPlayer == viewer) {
            return null;
        }
        KokoComponent state = KokoComponent.KEY.get(viewer);
        boolean everyone = state.isInstinctAll(viewer.getWorld().getTime());
        if (!everyone && !state.splitScreenHolders().contains(targetPlayer.getUuid())) {
            return null;
        }
        if (!SparkDlcServerConnection.isConfirmedServer() || !isLivingKoko(viewer)
                || !isShownTo(viewer, targetPlayer)) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.withKeybind(KokoRules.OUTLINE_COLOR, KokoRules.OUTLINE_PRIORITY);
    }

    private static boolean isLivingKoko(ClientPlayerEntity viewer) {
        return KokoRules.isKoko(GameWorldComponent.KEY.get(viewer.getWorld()).getRole(viewer))
                && GameFunctions.isPlayerPlayingAndAlive(viewer)
                && !NoellesTaotieSeekerBridge.isSwallowed(viewer);
    }

    /**
     * The target gates of the other role outlines: a living participant who is not an alive spectator (Rift occupant)
     * or creative, not invisible or invisible to the viewer, not swallowed by a Taotie and not hidden from the
     * viewer's instinct by a trait. A failing target gets no answer, so Wathe's own rules decide it.
     * 与其他职业描边相同的目标门槛：存活的参与者，不是存活旁观者（裂隙门内）或创造模式，未隐身且对观察者不隐身，未被饕餮
     * 吞下，未被特质从观察者本能中隐藏。不满足的目标不作答，由 Wathe 自身规则判定。
     */
    private static boolean isShownTo(ClientPlayerEntity viewer, PlayerEntity target) {
        return GameFunctions.isPlayerPlayingAndAlive(target)
                && !GameFunctions.isPlayerSpectatingOrCreative(target)
                && !target.isInvisible()
                && !target.isInvisibleTo(viewer)
                && !NoellesTaotieSeekerBridge.isSwallowed(target)
                && !isInstinctHidden(viewer, target);
    }

    /**
     * Trait contract ({@code trait.api}), called directly: her own read of the public
     * {@code SparkTraitsApi.isInstinctHidden(viewer, target)}, like the Seeker, Dominator, Savior and 橘雪莉
     * outlines.
     * 特质契约（{@code trait.api}），直接调用：她自有的一份公共
     * {@code SparkTraitsApi.isInstinctHidden(viewer, target)} 读取，与搜寻者、支配者、救世主、橘雪莉的描边相同。
     */
    private static boolean isInstinctHidden(PlayerEntity viewer, PlayerEntity target) {
        return SparkTraitsApi.isInstinctHidden(viewer, target);
    }
}
