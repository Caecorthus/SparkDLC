package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintPardonService;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.item.Item;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * The Saint shares the window, opening cooldown and replay, not the Ferryman's gaze or ferry.
 * 圣徒共用宽恕窗口、开局冷却和重放规则，不获得瞥视或摆渡。
 *
 * The Ferryman's first skill on the shared ability key: a lethal hit opens a 1.5 s window instead of killing, and a
 * press inside it cancels the death, restarts a 5 s cooldown and lands 瞥视 on the attacker 1.5 s later. A press with
 * nothing to refuse is a whiff and costs 15 s. An expired window replays the exact attack it held (same killer, same
 * death reason, same {@code spawnBody}, not forced, its pierce and shield flags), so nothing about the original hit is
 * rewritten, and no protection that already answered it is asked again ({@code AttackScope.replayHeld}). Server
 * only.
 * 摆渡人在共享技能键上的第一技能：致命一击改为开启 1.5 秒窗口，窗口内按键即取消死亡、进入 5 秒冷却，并在 1.5 秒后给
 * 攻击者挂上「瞥视」。没有可拒绝的致命伤时按键算空放，冷却 15 秒。窗口过期则原样重放它所保存的那次攻击（同凶手、同死亡
 * 原因、同 {@code spawnBody}、非强制，同样的穿透与护盾标记），原命中的任何信息都不被改写，已就它作过答的保护也不会再被询问
 * （{@code AttackScope.replayHeld}）。仅服务端。
 *
 * <p>The decision is one protection ({@link #answer}, owner ruling 3 of 2026-12-03, "这个也改"), an immunity asked
 * before any shield in both damage modes: on the pool before the hit lands, and only for a hit that would kill
 * ({@code BodyDamageService.wouldBeLethal}), as every classic attack would; in classic mode by
 * {@code mixin/role/neutral/ferryman/GameFunctionsFerrymanPardonMixin}, a HEAD guard on Wathe's 5-arg
 * {@code killPlayer} that sees {@code force} and {@code spawnBody}, through {@code ClassicProtection}. It is
 * deliberately not a {@code KillPlayer.BEFORE} listener: Wathe's BEFORE invoker stops at the first non-null result, so
 * a listener here could switch off every protection registered after it, and it could not tell a forced kill (which
 * ignores a cancel) from an ordinary one.
 * 该判定是一项保护（{@link #answer}，所有者 2026-12-03 裁决 3，「这个也改」），两种伤害模式下都是先于任何护盾询问的免疫：血量池在
 * 受击落下前询问它，且只针对会致死的受击（{@code BodyDamageService.wouldBeLethal}），与原模式的每次攻击一致；原模式下由
 * {@code mixin/role/neutral/ferryman/GameFunctionsFerrymanPardonMixin}（Wathe 五参 {@code killPlayer} 的 HEAD 守卫，可见
 * {@code force} 与 {@code spawnBody}）经 {@code ClassicProtection} 询问。刻意不做成 {@code KillPlayer.BEFORE} 监听器：Wathe 的
 * BEFORE 调用器在第一个非 null 结果处停止，此处的监听器可能关掉其后注册的所有保护，而且分不清强制击杀（无视取消）与普通击杀。</p>
 */
public final class FerrymanPardonService {
    /**
     * The pardon as a protection (an immunity that blocks; owner ruling 3 of 2026-12-03). Not saved, not on the wire.
     * 宽恕作为一项保护（挡下攻击的免疫；所有者 2026-12-03 裁决 3）。不保存，也不上线路。
     */
    public static final Identifier PARDON_PROTECTION = SparkDLC.id("charon_pardon");
    private static final String PROMPT_KEY = "message.sparkdlc.ferryman.pardon.prompt";
    private static final String SAVED_KEY = "message.sparkdlc.ferryman.pardon.saved";
    private static final String WHIFF_KEY = "message.sparkdlc.ferryman.pardon.whiff";
    private static final String COOLING_KEY = "message.sparkdlc.ferryman.pardon.cooling";
    private static final String FEIGN_KEY = "message.sparkdlc.ferryman.gaze.feign";
    private static final String MARKED_KEY = "message.sparkdlc.ferryman.gaze.marked";
    /**
     * Re-entrancy guard: the replay must reach Wathe's own kill path without our HEAD guard holding it again.
     * Server thread only.
     * 重入保护：重放必须能进入 Wathe 自己的击杀流程，而不能被本 HEAD 守卫再次扣住。仅服务端线程。
     */
    private static boolean replayingDeath;
    /**
     * The {@code spawnBody} of the classic kill call whose hook asks the rule right now ({@link #heldWith}); true
     * (Wathe's default, a pool hit's kill) otherwise. Server thread only.
     * 其钩子此刻正在询问规则的原模式击杀调用的 {@code spawnBody}（{@link #heldWith}）；否则为 true（Wathe 的默认值，即血量池受击的
     * 击杀）。仅服务端线程。
     */
    private static boolean askingSpawnBody = true;
    /**
     * The attack each open window holds, by the victim's UUID, for its replay ({@code AttackScope.replayHeld}). In
     * memory only, like the window itself; dropped with it. Server thread only.
     * 每个打开的窗口所扣住的攻击，按受击者的 UUID 存放，供其重放（{@code AttackScope.replayHeld}）。与窗口本身一样只在内存中；随窗口
     * 一起丢弃。仅服务端线程。
     */
    private static final Map<UUID, Held> HELD = new HashMap<>();

    private record Held(Attack attack, @Nullable Item weapon) {
    }

    private static boolean registered;

    private FerrymanPardonService() {
    }

    static boolean hasPardon(@Nullable Role role) {
        return FerrymanRules.isFerryman(role) || SaintRules.isSaint(role);
    }

    static void resetPardon(ServerPlayerEntity player) {
        HELD.remove(player.getUuid());
        FerrymanPlayerComponent.KEY.get(player).clearRoundState();
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.AFTER.register(FerrymanPardonService::afterKill);
        ServerTickEvents.END_SERVER_TICK.register(FerrymanPardonService::tick);
        ResetPlayer.EVENT.register(FerrymanPardonService::onReset);
        // A restart drops every window; the death it held is not owed after a server stop.
        // 重启丢弃所有窗口：服务器停止后不再追讨它扣住的那次死亡。
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            replayingDeath = false;
            HELD.clear();
        });
    }

    /**
     * The pardon as an immunity, the same in both damage modes ({@code SparkDLC#registerProtections}, at the place of
     * its classic hook: HEAD 1200, after the dormant Fiend and before the {@code KillPlayer.BEFORE} immunities; owner
     * ruling 3 of 2026-12-03: asked before the shields): a lethal attack on the Charon that it may hold is
     * {@code blocked} (the attacker pays what a kill costs, as when a shield takes it) and held for the window, or
     * answered with the gaze feign of a marked attacker; anything else passes. On the pool a hit counts as lethal when it
     * would leave the pool lethal as it is ({@code BodyDamageService.wouldBeLethal}): a wound is no kill to pardon. Its
     * classic hook, {@code GameFunctionsFerrymanPardonMixin}, asks it through {@code ClassicProtection}
     * ({@link #heldWith} hands it the kill call's {@code spawnBody}).
     * 宽恕作为一项免疫，两种伤害模式相同（{@code SparkDLC#registerProtections}，位于其原模式钩子的位置：HEAD 1200，休眠魔人之后、
     * {@code KillPlayer.BEFORE} 中的各项免疫之前；所有者 2026-12-03 裁决 3：先于护盾询问）：针对摆渡人、可被扣住的致命攻击答复
     * {@code blocked}（攻击者付出一次击杀的代价，与被护盾接下时相同）并在窗口期内扣住，或以被标记攻击者的「瞥视」假死作答；其余一律
     * 放行。在血量池上，受击按原样落下会让血量池致死时才算致命（{@code BodyDamageService.wouldBeLethal}）：一次伤势不是可宽恕的击杀。
     * 其原模式钩子 {@code GameFunctionsFerrymanPardonMixin} 经 {@code ClassicProtection} 询问它（{@link #heldWith} 把击杀调用的
     * {@code spawnBody} 交给它）。
     */
    public static ProtectionAnswer answer(Attack attack) {
        return hold(attack, askingSpawnBody) ? ProtectionAnswer.blocked() : ProtectionAnswer.pass();
    }

    /**
     * For the classic hook only: asks {@code ask} (its {@code ClassicProtection.cancels}) with the kill call's
     * {@code spawnBody} handed to {@link #answer}, which a window keeps for its replay.
     * 仅供原模式钩子使用：在把击杀调用的 {@code spawnBody} 交给 {@link #answer}（窗口会为重放保存它）的情况下执行 {@code ask}
     * （即其 {@code ClassicProtection.cancels}）。
     */
    public static boolean heldWith(boolean spawnBody, BooleanSupplier ask) {
        boolean previous = askingSpawnBody;
        askingSpawnBody = spawnBody;
        try {
            return ask.getAsBoolean();
        } finally {
            askingSpawnBody = previous;
        }
    }

    /**
     * Whether {@code attack} is held: true when it must be stopped. Victims other than Charon and the Saint return false at
     * once, so no other role, weapon or reason reaches the pardon path. A forced, trait-terminal or Savior-weapon kill,
     * a kill without an attacker, an unheld Wathe reason (train fall, disconnect…), a pool hit that would not kill and
     * the window's own replay pass untouched: no window, no feign, no gaze spent.
     * {@code attack} 是否被扣住：必须挡下时返回 true。凡不是摆渡人或圣徒的受害者立即返回 false，因此其他职业、武器与死因都不会进入宽恕
     * 路径。强制、词条终结或救世主武器击杀、没有攻击者的击杀、不扣住的 Wathe 死因（坠车、断线……）、不会致死的血量池受击以及窗口
     * 自身的重放一律放行：不开窗口、不假死、不消耗瞥视。
     */
    private static boolean hold(Attack attack, boolean spawnBody) {
        ServerPlayerEntity victim = attack.victim();
        ServerPlayerEntity killer = attack.killer();
        Identifier deathReason = attack.deathReason();
        if (victim == null || replayingDeath || attack.forced() || killer == null) {
            return false;
        }
        Role role = GameWorldComponent.KEY.get(victim.getServerWorld()).getRole(victim);
        if (!hasPardon(role)) {
            return false;
        }
        // Savior weapon kills stay unpardonable (the Hiro return rule does the same): they are terminal for the role
        // rules (SaviorRules.isTerminalKill) though not trait-terminal, so trait protections apply. The rule was made
        // when a Savior hit was retried up to ten times and would have killed through an open window; since 2026-12-03
        // a hit is one attack, and the rule is kept as it was.
        // 救世主武器击杀仍不可宽恕（与希罗回归规则一致）：它们对职业规则而言是终结死因（SaviorRules.isTerminalKill），但不是词条
        // 终结死因，因此词条保护照常生效。这条规则定于救世主一击会重试至多十次、可能直接穿过已开启的宽恕窗口之时；自 2026-12-03
        // 起一击就是一次攻击，规则保持不变。
        boolean terminal = SparkTraitsApi.isTerminalDeathReason(deathReason)
                || SaviorRules.isTerminalKill(deathReason);
        if (!FerrymanRules.mayHoldKill(replayingDeath, false, terminal, true, killer == victim, deathReason)) {
            return false;
        }
        boolean saint = SaintRules.isSaint(role);
        if (!GameFunctions.isPlayerPlayingAndAlive(victim) || NoellesTaotieSeekerBridge.isSwallowed(victim)
                || saint && !SaintPardonService.mayOpen(victim, killer, deathReason)) {
            return false;
        }
        // On the pool only a hit that would kill is a kill to pardon or answer (every classic attack is one).
        // 在血量池上，只有会致死的受击才是可宽恕或可回应的击杀（原模式的每次攻击都是）。
        if (attack instanceof BodyHit hit && !BodyDamageService.wouldBeLethal(hit)) {
            return false;
        }
        FerrymanPlayerComponent component = FerrymanPlayerComponent.KEY.get(victim);
        // A marked attacker's second strike is answered with 10 s of feign death instead of another pardon, and it
        // consumes the mark: the glance is spent the moment it pays off, never left hanging on the killer. An attacker
        // that cannot feign now keeps its mark and the hit falls through to the plain pardon below.
        // 被标记者再次攻击时，回答他的是 10 秒假死，而不是再一次宽恕；这层「瞥视」当场被消耗，不会一直挂在他头上。此刻无法
        // 假死的攻击者保留标记，这一击落回下面的普通宽恕。
        if (!saint && component.hasGaze(killer.getUuid()) && startFeign(killer)) {
            component.removeGaze(killer.getUuid());
            killer.sendMessage(Text.translatable(FEIGN_KEY), true);
            return true;
        }
        // A second lethal hit inside an open window kills normally (owner decision kept).
        // 窗口开启期间的第二次致命一击照常击杀（保留所有者决定）。
        if (component.isPardoning() || !FerrymanRules.canPardon(component.cooldownTicks())) {
            return false;
        }
        long now = victim.getServerWorld().getTime();
        component.openPardon(killer.getUuid(), deathReason, spawnBody, now + FerrymanRules.PARDON_WINDOW_TICKS);
        HELD.put(victim.getUuid(), new Held(attack,
                saint ? SaintPardonService.weaponAtHit(victim, killer, deathReason) : null));
        // The window opening is the cue the Charon listens for: a heartbeat, his alone, over a quieter one nearby.
        // 窗口开启是卡戎要靠耳朵抓的那一刻：心跳只给他一人，附近再叠一层更轻的。
        playCue(victim, SparkDlcSounds.FERRYMAN_PARDON_OPEN, 1.0F, 1.0F, 0.35F, 1.0F);
        victim.sendMessage(Text.translatable(PROMPT_KEY), true);
        return true;
    }

    /**
     * Whether a held kill is replaying right now, on this thread's synchronous replay call (and its same-victim
     * re-entries). The BEAR Rys-T ricochet reads this: the held kill already passed its earlier hook (priority 1050)
     * un-deflected, so the replay is that same attack, not a new roll. Server thread only.
     * 此刻是否正在重放被扣住的击杀，即本线程同步执行的那次重放调用（及其对同一受害者的重入）。BEAR Rys-T 跳弹读取此值：被扣住的
     * 击杀先前已经未被弹开地通过了它更早的钩子（优先级 1050），因此重放是同一次攻击，而不是新的掷骰。仅限服务端线程。
     */
    public static boolean isReplayingHeldKill() {
        return replayingDeath;
    }

    /** A failing feign never cancels the kill silently: it falls back to the pardon. / 假死出错绝不会静默取消击杀：改走宽恕。 */
    private static boolean startFeign(ServerPlayerEntity killer) {
        try {
            return FerrymanFeignService.start(killer);
        } catch (RuntimeException exception) {
            SparkDLC.LOGGER.error("Ferryman gaze feign failed for {}; falling back to the pardon.",
                    killer.getUuid(), exception);
            return false;
        }
    }

    private static void tick(MinecraftServer server) {
        // A replayed kill never adds or removes a player, so the live list is safe to walk.
        // 重放的击杀不会增删玩家，因此可以直接遍历实时列表。
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            FerrymanPlayerComponent component = FerrymanPlayerComponent.KEY.get(player);
            Role role = GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player);
            if (hasPardon(role)) {
                component.tickCooldown();
            }
            if (FerrymanRules.isFerryman(role)) {
                component.tickFerryCooldown();
            }
            // Checked for every player, so a window never outlives a re-role mid-window.
            // 对每名玩家检查，窗口因此不会因窗口期间换职业而残留。
            if (component.isPardoning() && player.getServerWorld().getTime() >= component.pardonDeadlineTick()) {
                resolveExpiredWindow(player, component);
            }
            if (component.hasPendingMark()) {
                resolvePendingMark(player, component);
            }
        }
    }

    /**
     * The window ran out without a press: the held kill is owed and replays exactly, but only while the Charon is still
     * playing and alive; a Charon that already died another way just loses the window.
     * 窗口到期且未按键：被扣住的击杀仍需偿还并原样重放，但仅在摆渡人仍在局内存活时；已经以其他方式死亡的摆渡人只是失去窗口。
     */
    private static void resolveExpiredWindow(ServerPlayerEntity victim, FerrymanPlayerComponent component) {
        UUID killerId = component.pendingKiller();
        Identifier reason = component.pendingDeathReason();
        boolean spawnBody = component.pendingSpawnBody();
        Runnable revolverPenalty = component.revolverPenalty();
        Held held = HELD.remove(victim.getUuid());
        component.closePardon();
        if (!GameFunctions.isPlayerPlayingAndAlive(victim)) {
            return;
        }
        // The window ran out: the held death is owed again. The same failure cue as a whiff, duller and quieter
        // (owner 2026-12-06); the death sound that follows is the real report.
        // 窗口过期：被扣住的死亡重新欠下。与空放同一条失败提示，但更闷更轻（所有者 2026-12-06）；真正报信的是随后的死亡音。
        playCue(victim, SparkDlcSounds.FERRYMAN_PARDON_FAILED, 0.8F, 0.8F, 0.15F, 0.8F);
        MinecraftServer server = victim.getServer();
        ServerPlayerEntity killer = killerId == null || server == null
                ? null
                : server.getPlayerManager().getPlayer(killerId);
        Identifier replayReason = reason == null ? SparkDlcDeathReasons.PARDON_EXPIRED : reason;
        // The original kill was never forced (forced kills are not held), so neither is its replay.
        // 原击杀从不是强制的（强制击杀不会被扣住），重放因此也不强制。
        Runnable kill = () -> GameFunctions.killPlayer(victim, spawnBody, killer, replayReason, false);
        replayingDeath = true;
        try {
            // The held attack again, in either damage mode an ordinary kill call: the immunities up to the pardon
            // answered it when it was made and stand down; the later immunities and every shield answer it now
            // (owner ruling 3 of 2026-12-03). / 再次进行被扣住的攻击，两种伤害模式下都是一次普通击杀调用：直到宽恕为止的
            // 免疫在攻击发起时已作答，此刻让位；之后的免疫与所有护盾此刻作答（所有者 2026-12-03 裁决 3）。
            if (held != null && held.attack().victim() == victim) {
                AttackScope.replayHeld(held.attack(), PARDON_PROTECTION, kill);
            } else {
                kill.run();
            }
        } finally {
            replayingDeath = false;
        }
        if (revolverPenalty != null && !GameFunctions.isPlayerPlayingAndAlive(victim)) {
            revolverPenalty.run();
        }
    }

    /**
     * Any committed death of a Charon (a second attacker inside the window, a kill without an attacker, a forced kill,
     * a disconnect) closes its pending window, so the window can never replay a second death. It also drops a glance
     * that was still on its way: an attacker who answers inside the mark delay and kills the Charon is never marked.
     * 摆渡人的任何已提交死亡（窗口内的第二名攻击者、无攻击者的击杀、强制击杀、断线）都会关闭其待决窗口，窗口因此绝不会重放
     * 第二次死亡。同时作废还在路上的「瞥视」：在标记延迟内反击并杀死摆渡人的攻击者不会被标记。
     */
    private static void afterKill(@Nullable ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                  @Nullable Identifier deathReason) {
        if (victim == null) {
            return;
        }
        FerrymanPlayerComponent component = FerrymanPlayerComponent.KEY.get(victim);
        if (component.isPardoning()) {
            component.closePardon();
        }
        HELD.remove(victim.getUuid());
        component.clearPendingMark();
    }

    /**
     * Shared ability key, server side. Returns true only for a press that refused a held death; a press during a
     * cooldown only reports it, and a press with nothing to refuse is a whiff that starts the long cooldown.
     * 共享技能键的服务端处理。只有拒绝了一次被扣住的死亡才返回 true；冷却中的按键只回报剩余时间，没有可拒绝的死亡时按键算
     * 空放并进入长冷却。
     */
    public static boolean onPress(ServerPlayerEntity player) {
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        Role role = GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player);
        if (!hasPardon(role)) {
            return false;
        }
        boolean saint = SaintRules.isSaint(role);
        FerrymanPlayerComponent component = FerrymanPlayerComponent.KEY.get(player);
        if (saint && component.isPardoning() && player.getServerWorld().getTime() >= component.pardonDeadlineTick()) {
            resolveExpiredWindow(player, component);
            return false;
        }
        if (!component.isPardoning()) {
            // A Charon held in a Taotie's stomach can never get a window (the pardon refuses him), and one that is
            // spectating while Wathe still holds him alive is out of the world and cannot be hit there: with no window
            // open, such a press is not a whiff and costs nothing.
            // 被饕餮吞在胃里的摆渡人不可能得到窗口（宽恕会拒绝），而 Wathe 仍视其存活但处于旁观状态的摆渡人不在世界中、
            // 在那里挨不到打：没有窗口开启时，这样的按键不算空放，也不付任何代价。
            if (NoellesTaotieSeekerBridge.isSwallowed(player) || player.isSpectator()) {
                return false;
            }
            // A press while the cooldown still runs only reports the remaining time: it must never extend a cooldown
            // the player already paid, or mashing the key would lock the skill at the long whiff timer.
            // 冷却期间按键只回报剩余时间：绝不能延长已经付过的冷却，否则连按会把技能锁在空放的长冷却里。
            int cooldown = component.cooldownTicks();
            if (cooldown > 0) {
                player.sendMessage(Text.translatable(COOLING_KEY, (cooldown + 19) / 20), true);
                return false;
            }
            if (saint) {
                SaintPardonService.resolveDueNeedle(player);
                if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                    return false;
                }
            }
        }
        if (saint && !SaintPardonService.tryPay(player)) {
            return false;
        }
        if (!component.isPardoning()) {
            component.setCooldown(saint ? SaintRules.PARDON_WHIFF_COOLDOWN_TICKS
                    : FerrymanRules.PARDON_WHIFF_COOLDOWN_TICKS);
            // Nothing was there to refuse: the failure cue (owner 2026-12-06).
            // 没有可拒绝之物：播放失败提示（所有者 2026-12-06）。
            playCue(player, SparkDlcSounds.FERRYMAN_PARDON_FAILED, 1.0F, 1.0F, 0.2F, 1.0F);
            player.sendMessage(Text.translatable(saint ? "message.sparkdlc.saint.pardon.whiff" : WHIFF_KEY), true);
            return false;
        }
        UUID killerId = component.pendingKiller();
        component.closePardon();
        Held held = HELD.remove(player.getUuid());
        component.setCooldown(saint ? SaintRules.PARDON_COOLDOWN_TICKS : FerrymanRules.PARDON_COOLDOWN_TICKS);
        if (saint) {
            SaintPardonService.counter(player, held.attack().killer(), held.weapon());
        } else if (killerId != null) {
            // The glance lands 1.5 s later, not now: the attacker keeps a short window to answer the Charon first.
            // The slot holds one mark; the 5 s block cooldown is longer than the delay, so an earlier glance has always
            // landed by the next block. Should a forced cooldown write ever break that, the earlier one lands now
            // instead of being overwritten.
            // 「瞥视」1.5 秒后才落下：攻击者因此先有一小段时间回应摆渡人。该槽位只存一层标记；5 秒的格挡冷却长于延迟，所以
            // 下一次格挡时上一层早已落下。万一强制冷却写入打破了这一点，上一层立即落下，而不是被覆盖。
            landPendingMark(player, component);
            component.scheduleGazeMark(killerId, player.getServerWorld().getTime() + FerrymanRules.GAZE_MARK_DELAY_TICKS);
        }
        // The key refused the held death: the shield that took it is the success cue (owner 2026-12-06).
        // 按键拒绝了被扣住的死亡：替它接下的盾牌就是成功提示（所有者 2026-12-06）。
        playCue(player, SparkDlcSounds.FERRYMAN_PARDON_BLOCKED, 0.9F, 1.0F, 0.5F, 1.0F);
        player.sendMessage(Text.translatable(saint ? "message.sparkdlc.saint.pardon.saved" : SAVED_KEY), true);
        return true;
    }

    /**
     * Applies a scheduled glance once its delay has run out, then tells the attacker. Only a Charon still playing and
     * alive lands it: a glance belongs to a living Charon, so one that died, left or was re-roled inside the delay
     * drops the mark instead of leaving it on a component nobody reads.
     * 延迟到期后落下一层已排定的「瞥视」，随后通知攻击者。只有仍在局内存活的摆渡人才会落下标记：「瞥视」属于活着的摆渡人，
     * 在延迟内死亡、离开或被换掉职业的摆渡人直接丢弃标记，而不是把它留在一个无人读取的组件上。
     */
    private static void resolvePendingMark(ServerPlayerEntity player, FerrymanPlayerComponent component) {
        if (!FerrymanParticipation.isActiveFerryman(player)) {
            component.clearPendingMark();
            return;
        }
        if (component.duePendingMark(player.getServerWorld().getTime()) != null) {
            landPendingMark(player, component);
        }
    }

    /** Lands the scheduled glance now, whatever its deadline, and tells the attacker. / 立即落下已排定的「瞥视」并通知攻击者。 */
    private static void landPendingMark(ServerPlayerEntity player, FerrymanPlayerComponent component) {
        UUID target = component.pendingMarkTarget();
        if (target == null) {
            return;
        }
        component.clearPendingMark();
        component.addGaze(target);
        // The marked attacker is the one who must hear the warning, not the Ferryman who already survived.
        // 该听到警告的是被标记的攻击者，而不是已经活下来的摆渡人。
        ServerPlayerEntity killer = player.getServer() == null
                ? null
                : player.getServer().getPlayerManager().getPlayer(target);
        if (killer != null) {
            killer.sendMessage(Text.translatable(MARKED_KEY), true);
        }
    }

    /**
     * Plays a pardon cue for the Charon and a quieter copy for everyone else nearby. The Charon always hears his own cue
     * through {@code playSoundToPlayer} (distance and other sources swallowed in a fight cannot hide it), while the
     * world call takes {@code except} = him, so he never hears it twice.
     * 给卡戎播一条宽恕提示，并给附近其他人播一条更轻的。卡戎自己那条经 {@code playSoundToPlayer} 播放（战斗中的距离与
     * 其它音源无法把它盖掉），世界那一条把 {@code except} 设为他本人，因此他不会听到两遍。
     */
    private static void playCue(ServerPlayerEntity charon, SoundEvent sound, float selfVolume, float selfPitch,
                                float nearVolume, float nearPitch) {
        charon.playSoundToPlayer(sound, SoundCategory.PLAYERS, selfVolume, selfPitch);
        charon.getServerWorld().playSound(charon, charon.getX(), charon.getY(), charon.getZ(), sound,
                SoundCategory.PLAYERS, nearVolume, nearPitch);
    }

    private static void onReset(ServerPlayerEntity player) {
        HELD.remove(player.getUuid());
        FerrymanPlayerComponent component = FerrymanPlayerComponent.KEY.get(player);
        if (!hasPardon(GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player))) {
            // A reset after a role change must not carry a window into the next round.
            // 转职后重置也不能把窗口带进下一局。
            if (component.isPardoning()) {
                component.closePardon();
            }
            component.clearPendingMark();
            return;
        }
        component.clearRoundState();
    }
}
