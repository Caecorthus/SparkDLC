/*
 * Derived from StarRailExpress InstinctManager (the Sack Ghost branches of getDefaultKillerAliveInstinct) at commit
 * 0b90bbf (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.instinct.InstinctViewer;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostInstinctRules.Verdict;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

/**
 * Client only: the Sack Ghost's two changes to its own killer instinct (rules in {@link SackGhostInstinctRules}).
 * <ul>
 * <li>Outside the realm, {@link #lowSanHighlight}, a Wathe {@link GetInstinctHighlight} listener (the Bell Ringer's
 * pattern): while a living Sack Ghost holds the instinct key, an enemy on its target line
 * ({@code SackGhostComponent.targetMoods()}, synced to the ghost only) with real mood at 15 SAN or less is outlined
 * {@link SackGhostInstinctRules#LOW_SAN_COLOR}. A keyed event answer one above the default priority: it replaces Wathe's
 * killer default for that target and nothing stronger, so every HEAD answer (Final Moment, trait hides, disguises),
 * every role outline, {@code skip()}, cloak and veto still decides first.</li>
 * <li>While the ghost's own realm is open, {@link #hidesFromRealmInstinct}, asked by {@code SackGhostRealmInstinctMixin}
 * around Wathe's whole {@code getInstinctHighlight}: for every player who is not of the killer team the evaluation runs
 * "key released" ({@link #evaluateKeyReleased}), i.e. with Wathe's two keyed instinct gates reading false, exactly
 * like {@code usec.UsecInstinctCloak} and {@code furandoru.FurandoruInstinctCloak}. A listener cannot do this: the
 * trait HEAD answers a Commander's threat or a visible Conscience before the event is asked, and a {@code skip()}
 * would also wipe keyless highlights. The killer team is left to the instinct as it is, so killers keep Wathe's red
 * and the Impostor its blue; keyless highlights (marks, Moments, the Final Moment, an Undercover in sight) and vanilla
 * Glowing are not the instinct's and stay.</li>
 * </ul>
 * No other role's instinct changes: both hooks leave at their first statement, {@link #livingGhost()}, unless the
 * local player's real role is the Sack Ghost, and the gate wrappers only read a per-thread depth that nothing but
 * {@link #evaluateKeyReleased} raises. Reads synced state only; nothing is sent.
 * 仅客户端：布袋鬼对自身杀手本能的两处改动（规则见 {@link SackGhostInstinctRules}）。
 * <ul>
 * <li>里世界之外，{@link #lowSanHighlight} 是 Wathe {@link GetInstinctHighlight} 监听器（敲钟人的写法）：存活的布袋鬼按住本能键时，
 * 其目标行（{@code SackGhostComponent.targetMoods()}，只同步给布袋鬼自己）上有真实心情值且 SAN 不高于 15 的敌人以
 * {@link SackGhostInstinctRules#LOW_SAN_COLOR} 描边。这是比默认优先级高一级的按键型事件答复：它只替换 Wathe 对该目标的杀手默认
 * 逻辑，不压过更强的结果，因此所有 HEAD 结果（终局时刻、词条隐藏、伪装）、职业描边、{@code skip()}、隐蔽与否决仍然先行决定。</li>
 * <li>布袋鬼自己的里世界开启期间，{@link #hidesFromRealmInstinct} 由 {@code SackGhostRealmInstinctMixin} 在 Wathe 的整个
 * {@code getInstinctHighlight} 外层询问：对每名不属于杀手阵营的玩家，求值以“松开按键”的方式运行（{@link #evaluateKeyReleased}），
 * 即 Wathe 的两个按键本能入口读为 false，与 {@code usec.UsecInstinctCloak}、{@code furandoru.FurandoruInstinctCloak} 完全相同。
 * 监听器做不到：词条 HEAD 会在询问事件之前就答出指挥官的威胁标记或可见的善良，而 {@code skip()} 会把免按键的高亮一并抹掉。杀手阵营
 * 交给本能原样处理，因此杀手仍是 Wathe 的红色、内鬼仍是蓝色；免按键的高亮（各种标记与时刻、终局时刻、视线内的卧底）以及原版发光
 * 不属于本能，保持不变。</li>
 * </ul>
 * 不改变任何其他职业的本能：两个钩子的第一条语句都是 {@link #livingGhost()}，本地玩家的真实职业不是布袋鬼时立即返回；入口包装只读取
 * 一个按线程记录的深度，而只有 {@link #evaluateKeyReleased} 会抬高它。只读取已同步的状态；不发送任何数据。
 */
public final class SackGhostInstinct {
    private static final ThreadLocal<int[]> KEY_RELEASED_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private static boolean initialized;

    private SackGhostInstinct() {
    }

    /**
     * Registers the low-SAN listener; idempotent. The realm half needs no start-up step (a mixin).
     * 注册低心情值监听器；幂等。里世界部分无需启动步骤（是 mixin）。
     */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        GetInstinctHighlight.EVENT.register(SackGhostInstinct::lowSanHighlight);
    }

    /**
     * The gate of every hook: the local viewer when its REAL role is the Sack Ghost and it is playing and alive on a
     * confirmed server, else null. The role read comes first and is one field of the per-frame {@link InstinctViewer},
     * so in every other round and for every other role the hooks cost that read and nothing else.
     * 所有钩子的门槛：本地观察者的真实职业是布袋鬼、在局存活且服务器已确认时返回该观察者，否则为 null。先读职业，它只是逐帧
     * {@link InstinctViewer} 的一个字段，因此在其他对局、其他职业下，这些钩子只花费这一次读取。
     */
    private static @Nullable InstinctViewer livingGhost() {
        InstinctViewer viewer = InstinctViewer.current();
        if (viewer == null || !SackGhostRules.isSackGhost(viewer.role())) {
            return null;
        }
        return viewer.playingAndAlive() && SparkDlcServerConnection.isConfirmedServer() ? viewer : null;
    }

    /**
     * Wathe listener; {@code null} means "no opinion". Answers only while Wathe's keyed gate reads true for this
     * target: Wathe turns a keyed answer into "no outline" when the key is up, so answering then would blank a
     * weaker keyless highlight of the same target; it also keeps the answer out of every cloaked evaluation.
     * Wathe 监听器；{@code null} 表示不作答。只在 Wathe 的按键入口对该目标读为 true 时作答：按键未按下时 Wathe 会把按键型答复变成
     * “无描边”，此时作答会抹掉同一目标上较弱的免按键高亮；这也让答复不出现在任何隐蔽求值中。
     */
    private static GetInstinctHighlight.@Nullable HighlightResult lowSanHighlight(Entity target) {
        InstinctViewer viewer = livingGhost();
        if (viewer == null
                || !(target instanceof PlayerEntity player)
                || player == viewer.player()
                || !WatheClient.isInstinctEnabled()
                || verdict(viewer, player) != Verdict.CYAN
                || !isShownTo(viewer.player(), player)) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.withKeybind(
                SackGhostInstinctRules.LOW_SAN_COLOR, SackGhostInstinctRules.LOW_SAN_PRIORITY);
    }

    /**
     * Whether the local Sack Ghost's keyed instinct must not show {@code target} right now: its own realm is open and
     * the target is a player outside the killer team. Items, notes, bodies and puppets are not players and keep the
     * instinct as it is (a Magician puppet asks again for the player it copies).
     * 本地布袋鬼的按键本能此刻是否不得显示 {@code target}：自己的里世界开启中，且目标是不属于杀手阵营的玩家。物品、纸条、尸体与皮套
     * 不是玩家，本能照旧（魔术师皮套会为它复制的玩家再次询问）。
     */
    public static boolean hidesFromRealmInstinct(Entity target) {
        InstinctViewer viewer = livingGhost();
        return viewer != null
                && target instanceof PlayerEntity player
                && player != viewer.player()
                && verdict(viewer, player) == Verdict.HIDDEN;
    }

    /**
     * Runs {@code evaluation} with Wathe's keyed instinct gates reading false on this thread; nests and always
     * restores. / 在本线程上让 Wathe 的按键本能入口读为 false 的状态下执行 {@code evaluation}；可嵌套且总会恢复。
     */
    public static int evaluateKeyReleased(IntSupplier evaluation) {
        int[] depth = KEY_RELEASED_DEPTH.get();
        depth[0]++;
        try {
            return evaluation.getAsInt();
        } finally {
            depth[0]--;
        }
    }

    /** Whether this thread is inside {@link #evaluateKeyReleased}. / 当前线程是否处于 {@link #evaluateKeyReleased} 内。 */
    public static boolean inKeyReleasedEvaluation() {
        return KEY_RELEASED_DEPTH.get()[0] > 0;
    }

    /**
     * Gathers the rule inputs for one other player. The realm is the local ghost's own when either the realm payload
     * or its owner-synced component says so. Outside the realm only a low-SAN entry of the target line needs the
     * faction read, so every other target leaves before it.
     * 为另一名玩家收集规则输入。里世界数据包或仅同步给拥有者的组件任一表明开启，即视为本地布袋鬼自己的里世界开启中。里世界之外只有
     * 目标行上的低心情值项才需要读取阵营，其余目标在此之前返回。
     */
    private static Verdict verdict(InstinctViewer viewer, PlayerEntity target) {
        SackGhostComponent ghost = SackGhostComponent.KEY.get(viewer.player());
        boolean ownRealmOpen = SackGhostRealmClientState.ownedByLocalPlayer() || ghost.realmOpen();
        SackGhostComponent.TargetMood mood = ownRealmOpen ? null : ghost.targetMood(target.getId());
        boolean hasRealMood = mood != null && mood.hasRealMood();
        int san = mood == null ? SackGhostComponent.TargetMood.NO_REAL_MOOD : mood.san();
        if (!ownRealmOpen && !SackGhostInstinctRules.lowSan(hasRealMood, san)) {
            return Verdict.DEFAULT;
        }
        GameWorldComponent game = viewer.game();
        return SackGhostInstinctRules.decide(
                true,
                ownRealmOpen,
                hasRealMood,
                san,
                isKillerTeam(target, game),
                game.canUseKillerFeatures(target));
    }

    /**
     * Whether {@code target} is of the killer team as this client can know it: the side the server's
     * {@code SackGhostTargets.roleEnemy} excludes. The effective faction resolved here cannot see another player's
     * Impostor / Conscience trait (traits are not synced to others); a killer's client receives those two flips as the
     * instinct flags instead, so the flip is replayed from them: Impostor turns a civilian into a killer and decides
     * over Conscience, Conscience turns a killer into a civilian, every other faction is left alone
     * ({@code trait.effective.EffectiveFactionFlip}).
     * 就本客户端所能得知的信息而言，{@code target} 是否属于杀手阵营，即服务端 {@code SackGhostTargets.roleEnemy} 排除的一方。这里解析出的
     * 有效阵营看不到其他玩家的内鬼 / 善良词条（词条不同步给他人）；杀手的客户端改为以本能标记的形式收到这两种翻转，因此按标记重放翻转：
     * 内鬼把平民变为杀手且优先于善良，善良把杀手变为平民，其他阵营不变（{@code trait.effective.EffectiveFactionFlip}）。
     */
    private static boolean isKillerTeam(PlayerEntity target, GameWorldComponent game) {
        Identifier faction = SparkFactionApi.resolveEffectiveFaction(target, game);
        if (SparkTraitsApi.isImpostorVisibleToInstinct(target)) {
            return FactionIds.KILLER.equals(faction) || FactionIds.CIVILIAN.equals(faction);
        }
        return FactionIds.KILLER.equals(faction) && !SparkTraitsApi.isConscienceVisibleToInstinct(target);
    }

    /**
     * The target gates of the other role outlines (Remilia's, Koko's), because an event answer skips Wathe's own
     * default checks and the target line is up to a second old: a living participant who is not spectating or
     * creative, not invisible (to the viewer), not swallowed by a Taotie and not hidden from the viewer's instinct by
     * a trait.
     * 与其他职业描边（蕾米莉亚、可可）相同的目标门槛，因为事件答复会跳过 Wathe 自身的默认检查，而目标行最多滞后一秒：存活的参与者，
     * 不是旁观或创造模式，未隐身（对观察者也不隐身），未被饕餮吞下，未被词条从观察者的本能中隐藏。
     */
    private static boolean isShownTo(PlayerEntity viewer, PlayerEntity target) {
        return GameFunctions.isPlayerPlayingAndAlive(target)
                && !GameFunctions.isPlayerSpectatingOrCreative(target)
                && !target.isInvisible()
                && !target.isInvisibleTo(viewer)
                && !NoellesTaotieSeekerBridge.isSwallowed(target)
                && !SparkTraitsApi.isInstinctHidden(viewer, target);
    }
}
