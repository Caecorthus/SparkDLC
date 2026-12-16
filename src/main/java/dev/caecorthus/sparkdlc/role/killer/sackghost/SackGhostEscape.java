/*
 * Derived from StarRailExpress MaChenXuRoleData (tryEscape, the substitute death) at commit
 * 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelService;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDazeComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * The substitute death (替死): one recharging death-saver. At Wathe's death-commit point, after every veto, shield and
 * earlier death-saver had its turn ({@code mixin.role.killer.sackghost.GameFunctionsSackGhostEscapeMixin}), a death of
 * a Sack Ghost whose charge is ready is cancelled and the ghost becomes an untouchable shade for 12 seconds (form
 * {@link SackGhostFormComponent#SHADE}, speed x1.75): it cannot attack, draw, cast an art or open the realm. The
 * charge comes back 150 s after it fired. It does not answer an assassination, a forced kill, a trait-terminal reason, a death of
 * position (a fall from the train, an escape, drowning: the shade would die of it again at once), a swallowed ghost,
 * or, on the realm ghost form, what {@link SackGhostTrueDamage#countersRealmForm} names (owner 2026-12-09: true damage
 * — the Savior Pistol, the Savior Lightsaber, the Ceremonial Sword, the Mighty Force — the Tofana retaliation, and any
 * attack of a Loose End of the Final Moment kill the realm ghost); outside the realm those are answered like any
 * kill, and the Loose End can then strike the shade. A member of a Rain-Prayer Village round has none: that mode
 * brings its dead ghost back to life. An open
 * realm is ended as interrupted by the same hook, whether it answers or not, so the ghost (or its corpse) is at its
 * body.
 * 替死：一次可恢复的保命。在 Wathe 的死亡落定点、所有否决、护盾与更早的保命效果都已结算之后，充能就绪的布袋鬼的死亡被取消，布袋鬼
 * 化为 12 秒不可触碰的鬼影（{@link SackGhostFormComponent#SHADE} 形态，速度 x1.75）：不能攻击、抽取、施放诡物或开启里世界。触发
 * 150 秒后恢复充能。它不对刺客猜杀、强制击杀、词条终结死因、位置性死亡（坠车、逃离、溺水：鬼影会立刻再次因此而死）、被吞下的布袋鬼以及里世界
 * 鬼形态下 {@link SackGhostTrueDamage#countersRealmForm} 点名的死亡作答（所有者 2026-12-09：真实伤害——救世主手枪、救世主光剑、
 * 仪式剑、巨力——托法娜反噬，以及终局时刻亡命徒的任何攻击，都能杀死里世界中的布袋鬼）；在里世界之外，它们与其他击杀一样会被
 * 替死接下，而亡命徒随后仍能击中鬼影。祈雨村对局的成员没有替死：该模式会让死去的布袋鬼复活。无论是否作答，同一个钩子都会先把开启中的里世界按中断结束，因此布袋鬼（或其尸体）位于本体处。
 */
public final class SackGhostEscape {
    /** Deaths of position: cancelling one changes nothing, the next tick kills again. / 位置性死亡：取消也无济于事，下一刻会再次致死。 */
    private static final Set<Identifier> POSITIONAL_REASONS = Set.of(
            GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
            GameConstants.DeathReasons.ESCAPED,
            GameConstants.DeathReasons.DROWNED);

    /** One instalment of the shade's hands lock, and when the next one is due. / 鬼影锁手的一段时长，以及续上下一段的时机。 */
    private static final int SHADE_LOCK_TICKS = 20;
    private static final int SHADE_LOCK_RENEW_BELOW_TICKS = 5;

    private SackGhostEscape() {
    }

    /**
     * Whether {@code player} is the shade right now: it cannot attack, draw, cast an art or open the realm. Safe on
     * both sides (reads the form component, which every client receives).
     * {@code player} 此刻是否为鬼影：不能攻击、抽取、施放诡物或开启里世界。两端可用（读取所有客户端都会收到的形态组件）。
     */
    public static boolean inShade(@Nullable PlayerEntity player) {
        return SackGhostForms.has(player, SackGhostFormComponent.SHADE);
    }

    /**
     * The death-commit seam. Returns true when the death is taken over: the caller cancels the rest of
     * {@code killPlayer} (no death mark, corpse, reward, drops or {@code KillPlayer.AFTER}). Every victim who is no
     * Sack Ghost returns false at once.
     * 死亡落定接缝。返回 true 表示接管这次死亡：调用方取消 {@code killPlayer} 的剩余部分（没有死亡标记、尸体、奖励、掉落与
     * {@code KillPlayer.AFTER}）。不是布袋鬼的受害者立即返回 false。
     */
    public static boolean onDeathCommit(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                        @Nullable Identifier reason, boolean force) {
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (!SackGhostRules.isSackGhost(game.getRole(victim))) {
            return false;
        }
        SackGhostComponent state = SackGhostComponent.KEY.get(victim);
        boolean answers = !RainVillageRoundComponent.KEY.get(victim.getWorld()).isMember(victim)
                && !SackGhostTrueDamage.isAssassination(reason)
                && answers(game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE, force,
                state.escapeCooldown(), inShade(victim), NoellesTaotieSeekerBridge.isSwallowed(victim),
                reason != null && SparkTraitsApi.isTerminalDeathReason(reason),
                reason != null && POSITIONAL_REASONS.contains(reason),
                SackGhostForms.has(victim, SackGhostFormComponent.REALM) && reason != null
                        && countersRealmForm(DeathCause.of(victim, reason), killer));
        // Interrupted either way: a ghost that dies lies at its body, and a ghost that escapes stands there.
        // 无论如何都按中断结束：死去的布袋鬼倒在本体处，替死成功的布袋鬼也站在那里。
        SackGhostRealmService.end(victim, false);
        if (!answers) {
            return false;
        }
        begin(victim, state);
        return true;
    }

    /** The weapon and the attacker of a committed death, a bleed-out read as its wound. / 已落定死亡的武器与攻击者，流血致死按其伤口读取。 */
    private static boolean countersRealmForm(DeathCause cause, @Nullable ServerPlayerEntity killer) {
        return SackGhostTrueDamage.countersRealmForm(cause.weapon(), cause.attacker() != null ? cause.attacker() : killer);
    }

    /** The rule of the substitute death (see the class comment). / 替死的规则（见类注释）。 */
    static boolean answers(boolean activeRound, boolean forced, int cooldown, boolean alreadyShade, boolean swallowed,
                           boolean terminalReason, boolean positionalReason, boolean counterOnRealmForm) {
        return activeRound && !forced && cooldown <= 0 && !alreadyShade && !swallowed && !terminalReason
                && !positionalReason && !counterOnRealmForm;
    }

    private static void begin(ServerPlayerEntity ghost, SackGhostComponent state) {
        SackGhostForms.breakShroud(ghost);
        // A pending Echo is over: the shade does not snap back. / 待返回的回响就此结束：鬼影不会被拉回。
        state.setEchoRemaining(0);
        state.clearEcho();
        ghost.stopUsingItem();
        state.setEscapeCooldown(SackGhostRules.ESCAPE_COOLDOWN_TICKS);
        state.setEscapeRemaining(SackGhostRules.ESCAPE_DURATION_TICKS);
        SackGhostForms.set(ghost, SackGhostFormComponent.SHADE);
        SackGhostRealmService.setSpeed(ghost, SackGhostRules.SHADE_SPEED_MODIFIER_ID, SackGhostRules.SHADE_SPEED_BONUS);
        lockHands(ghost);
        // What Wathe does right after the commit point, which the takeover skips (the Schrödinger's Cat precedent): a
        // spent poison never kills again and its poisoner is forgotten; a Knight duel ends for a duelist taken over.
        // Wathe 在落定点之后会做、而接管跳过的事（沿用薛定谔之猫的先例）：用尽的毒不会再次致死，下毒者一并清除；被接管的决斗者
        // 的骑士决斗就此结束。
        PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(ghost);
        poison.reset();
        poison.poisoner = null;
        poison.sync();
        KnightDuelService.endForTakenOverDeath(ghost);
        // On the body-part pool the landing has already rolled the lethal hit back; the wounds from before stop
        // bleeding, so the ghost does not bleed out the moment the shade ends (StarRailExpress: "health raised to at
        // least 1"). / 在部位血量池上，落点已经撤回了那次致命受击；此前的伤口停止出血，使布袋鬼不至于在鬼影结束的瞬间流血而死。
        BodyConditions.stopAllBleeding(ghost);
        ghost.setVelocity(Vec3d.ZERO);
        ghost.velocityModified = true;
        ghost.fallDistance = 0.0F;
        SackGhostEffects.send(ghost.getServerWorld(), SackGhostEffect.ESCAPE, ghost.getPos(),
                SackGhostRules.ESCAPE_DURATION_TICKS, ghost.getId());
        ghost.getServerWorld().playSound(null, ghost.getX(), ghost.getY(), ghost.getZ(),
                SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 0.5F, 1.3F);
        ghost.sendMessage(Text.translatable("message.sparkdlc.sack_ghost.escape_triggered"), true);
    }

    /**
     * The shade cannot attack or use anything it holds, a knife or a gun included: the mod's one "hands locked" state
     * (the Taotie head daze: no attack, no item use, no weapon payload; walking is free) is kept up in short
     * instalments while the shade lasts, so it runs out by itself within a second of any end of the shade and a daze
     * somebody else gave is never cut short.
     * 鬼影不能攻击，也不能使用手中的任何东西，刀与枪也不例外：在鬼影持续期间，以短时分段的方式维持本模组唯一的“双手被锁”状态
     * （饕餮头部眩晕：不能攻击、不能使用物品、不能发送武器数据包；行走不受影响），因此鬼影无论以何种方式结束，它都会在一秒内
     * 自行消失，且绝不会截短他人施加的眩晕。
     */
    private static void lockHands(ServerPlayerEntity ghost) {
        if (TaotieHeadDazeComponent.KEY.get(ghost).getDazeTicks() <= SHADE_LOCK_RENEW_BELOW_TICKS) {
            TaotieHeadDaze.apply(ghost, SHADE_LOCK_TICKS);
        }
    }

    /**
     * Called by the role's ticker once per unpaused tick for a living Sack Ghost, before the realm's upkeep: counts
     * the recharge and the shade down and ends the shade.
     * 由职业计时器对存活的布袋鬼每个未暂停刻调用一次，先于里世界维护：给恢复时间与鬼影倒数，并结束鬼影。
     */
    public static void tick(ServerPlayerEntity ghost, SackGhostComponent state) {
        state.tickDown(SackGhostComponent.Counter.ESCAPE_COOLDOWN);
        if (state.escapeRemaining() > 0) {
            if (state.tickDown(SackGhostComponent.Counter.ESCAPE_REMAINING)) {
                end(ghost);
            } else {
                lockHands(ghost);
            }
        } else if (inShade(ghost)) {
            end(ghost);
        }
    }

    /**
     * Drops a running shade at once (role lost, death, round end); does not touch the recharge.
     * 立即解除进行中的鬼影（失去身份、死亡、回合结束）；不改变恢复时间。
     */
    public static void end(ServerPlayerEntity ghost) {
        SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
        boolean shade = SackGhostForms.clear(ghost, SackGhostFormComponent.SHADE);
        if (state.escapeRemaining() > 0) {
            state.setEscapeRemaining(0);
        }
        SackGhostRealmService.clearSpeed(ghost, SackGhostRules.SHADE_SPEED_MODIFIER_ID);
        if (shade) {
            // Duration 0 cancels the 240-tick world effect. / 时长 0 用于取消 240 刻的世界特效。
            SackGhostEffects.send(ghost.getServerWorld(), SackGhostEffect.ESCAPE, ghost.getPos(), 0, ghost.getId());
        }
    }
}
