/*
 * Derived from StarRailExpress RivalBladeCombat at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPresentation;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesCombatFxS2CPayload;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The duel combat of the awakened Rival Longblade (spec §2): the four-step combo (横斩, 逆撩, 突进刺, 终结劈) on the
 * vanilla attack, air swings and the step-3 lunge, the parry window, the mutual-swing clash trigger, the dodge (tier I)
 * and the heavy strike 破阵重击 (tier IV). Everything is decided by the duel state of the two players (the synced
 * {@link RivalDuelWorldComponent} pair and the {@link RivalBladesPlayerComponent} of each), never by a role: whoever
 * of a DUELING pair holds an awakened longblade strikes the other with it, and anybody else's blow with it does
 * nothing. The tier, stagger and i-frames read the striking or struck player's own component, which the duel clock
 * keeps. Damage lands through {@link RivalBladeHits}; clashes are {@link RivalBladeClashes}. Server thread only.
 *
 * <p>StarRailExpress keeps no windup or recovery frames on the server: a step lands at once on the vanilla attack
 * packet, paced by the 0.85 attack-charge gate, the stagger and the 3 s combo window.</p>
 *
 * 觉醒对立长刀的决斗战斗（规格 §2）：原版攻击上的四段连招（横斩、逆撩、突进刺、终结劈）、空挥与第 3 段突进、格挡窗口、同时挥刀
 * 触发的拼刀、闪避（阶位 I）与破阵重击（阶位 IV）。一切都由两名玩家的决斗状态决定（同步的 {@link RivalDuelWorldComponent} 配对，
 * 以及各自的 {@link RivalBladesPlayerComponent}），从不读职业：一对决斗中的玩家里谁持有觉醒长刀，谁就能用它攻击另一人，其他任何
 * 人用它的攻击都无效。阶位、僵直与无敌帧读取出招方或受击方自己的组件，由决斗时钟维护。伤害经 {@link RivalBladeHits} 落下；拼刀由
 * {@link RivalBladeClashes} 管理。仅在服务端线程。
 *
 * <p>StarRailExpress 在服务端没有前摇或收招帧：一段攻击在收到原版攻击包时立即落下，节奏只由 0.85 攻击蓄力门槛、僵直与 3 秒连招
 * 窗口决定。</p>
 */
public final class RivalBladeCombat {
    static final String DODGED_KEY = "message.sparkdlc.rival_blades.dodged";
    static final String NOT_DUELING_KEY = "message.sparkdlc.rival_blades.not_dueling";
    static final String SKILL_LOCKED_KEY = "message.sparkdlc.rival_blades.skill_locked";
    static final String SKILL_COOLDOWN_KEY = "message.sparkdlc.rival_blades.skill_cooldown";

    /** An active lunge thrust: until when it may still connect, and with whom. / 进行中的突进刺：何时之前仍可命中、对谁。 */
    private record Lunge(ServerWorld world, UUID rival, long until) {
    }

    private static final Map<UUID, Lunge> LUNGES = new HashMap<>();

    private RivalBladeCombat() {
    }

    // ---- Entries / 入口 ----

    /**
     * Server: {@code attacker}'s vanilla attack on {@code target} with an awakened longblade in the main hand. The
     * vanilla attack is always cancelled by the caller; this decides whether a duel blow happens. In a clash the
     * click is the clash's input A.
     * 服务端：{@code attacker} 以主手觉醒长刀对 {@code target} 的原版攻击。原版攻击总由调用方取消；这里决定是否发生决斗攻击。
     * 拼刀中这次点击是拼刀的 A 键。
     */
    public static void onAwakenedAttack(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        if (RivalBladeClashes.isInClash(attacker)) {
            RivalBladeClashes.handleInput(attacker, RivalBladesRules.CLASH_INPUT_A);
            return;
        }
        if (!RivalDuelWorldComponent.isDuelPair(attacker, target) || !mayFight(attacker) || !mayFight(target)
                || SparkTraitsApi.blocksWeaponAction(attacker, attacker.getMainHandStack())) {
            return;
        }
        long now = attacker.getServerWorld().getTime();
        RivalBladesPlayerComponent state = state(attacker);
        if (state.staggered(now) || attacker.getAttackCooldownProgress(0.5F) < RivalBladesRules.STRIKE_MIN_CHARGE) {
            return;
        }
        attacker.resetLastAttackedTicks();
        duelStrike(attacker, target, state, now);
    }

    /**
     * Server: a swing packet of {@code player} with an awakened longblade in the main hand (a swing that struck nobody
     * on the client, or the swing after a strike, which the gap gate drops). In a clash it is input A; at step 3 it
     * starts the lunge; near a rival who swung or parries it may start a clash; otherwise it only shows the swing.
     * 服务端：{@code player} 主手持觉醒长刀时的一次挥手包（客户端没有打中任何人的一挥，或出招之后的那一挥，后者被间隔门槛
     * 丢弃）。拼刀中它是 A 键；第 3 段时它开始突进；靠近刚挥过刀或正在格挡的宿敌时可能开始拼刀；否则只显示挥刀。
     */
    public static void onSwing(ServerPlayerEntity attacker) {
        if (!RivalLongbladeItem.isAwakened(attacker.getMainHandStack()) || !RivalDuelWorldComponent.isDueling(attacker)
                || !mayFight(attacker)) {
            return;
        }
        if (RivalBladeClashes.isInClash(attacker)) {
            RivalBladeClashes.handleInput(attacker, RivalBladesRules.CLASH_INPUT_A);
            return;
        }
        long now = attacker.getServerWorld().getTime();
        RivalBladesPlayerComponent state = state(attacker);
        if (state.staggered(now) || now - state.lastSwingTick() <= RivalBladesRules.AIR_SWING_MIN_GAP_TICKS
                || attacker.getAttackCooldownProgress(0.5F) < RivalBladesRules.STRIKE_MIN_CHARGE
                || SparkTraitsApi.blocksWeaponAction(attacker, attacker.getMainHandStack())) {
            return;
        }
        attacker.resetLastAttackedTicks();
        ServerPlayerEntity rival = aliveRival(attacker);
        if (rival != null && attacker.squaredDistanceTo(rival)
                <= RivalBladesRules.CLASH_AIR_SWING_RANGE * RivalBladesRules.CLASH_AIR_SWING_RANGE
                && isFacing(attacker, rival, RivalBladesRules.CLASH_AIR_SWING_MIN_DOT)
                && tryMutualClash(attacker, rival, now)) {
            return;
        }
        if (now > state.comboResetAt()) {
            state.setComboStep(0);
        }
        state.setLastSwingTick(now);
        if (state.comboStep() == 2 && !LUNGES.containsKey(attacker.getUuid())) {
            startLunge(attacker, state, now);
            return;
        }
        state.sync();
        int fx = switch (state.comboStep()) {
            case 1 -> RivalBladesCombatFxS2CPayload.FX_UP_SLASH;
            case 3 -> RivalBladesCombatFxS2CPayload.FX_CLEAVE;
            default -> RivalBladesCombatFxS2CPayload.FX_SWEEP;
        };
        Vec3d look = attacker.getRotationVector();
        RivalBladesPresentation.combatFx(attacker, fx, sideColor(attacker), attacker.getEyePos().add(look.multiply(1.1)),
                look, 0.0F);
        playAt(attacker, attacker, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.90F, 1.20F);
        playAt(attacker, attacker, SoundEvents.ITEM_TRIDENT_THROW, 0.45F, 1.55F);
    }

    /**
     * Server: the right click of an awakened longblade (its item use). Opens, extends or buffers the parry window (spec
     * §2.5); in a clash it is input B. True when the window opened or was extended (the item is then in use).
     * 服务端：觉醒长刀的右键（物品使用）。打开、续接或缓冲格挡窗口（规格 §2.5）；拼刀中是 B 键。窗口打开或续接时为 true
     * （此时物品处于使用中）。
     */
    public static boolean tryStartParry(ServerPlayerEntity player) {
        if (RivalBladeClashes.isInClash(player)) {
            RivalBladeClashes.handleInput(player, RivalBladesRules.CLASH_INPUT_B);
            return false;
        }
        if (!RivalDuelWorldComponent.isDueling(player) || !mayFight(player)) {
            return false;
        }
        RivalBladesPlayerComponent state = state(player);
        long now = player.getServerWorld().getTime();
        if (state.staggered(now)) {
            return false;
        }
        // Pressing again inside an open window extends it; a press in the cooldown's last ticks is buffered to its end.
        // 窗口未结束时再按即续接；冷却最后几刻内的按键被缓冲到冷却结束时。
        boolean extending = now <= state.parryUntil();
        boolean buffered = now < state.parryCooldownUntil()
                && state.parryCooldownUntil() - now <= RivalBladesRules.PARRY_INPUT_BUFFER_TICKS;
        if (!extending && now < state.parryCooldownUntil() && !buffered) {
            return false;
        }
        long start = buffered && !extending ? Math.max(now, state.parryCooldownUntil()) : now;
        if (extending) {
            state.setParryCooldownUntil(Math.max(state.parryCooldownUntil(),
                    start + RivalBladesRules.PARRY_REPRESS_GRACE_TICKS));
        } else {
            state.setParryCooldownUntil(start + RivalBladesRules.parryCooldownTicks(state.tier()));
        }
        state.setParryUntil(start + RivalBladesRules.PARRY_WINDOW_TICKS);
        state.setParryPerfectUntil(start + RivalBladesRules.PARRY_PERFECT_TICKS);
        state.sync();
        playAt(player, player, SparkDlcSounds.RIVAL_BLADES_SWORD_PARRY_2, 0.85F, 1.25F);
        Vec3d look = player.getRotationVector();
        Vec3d at = player.getEyePos().add(look.multiply(0.8));
        RivalBladesPresentation.parryTo(player, at, 0.55F);
        RivalBladesPresentation.combatFx(player, RivalBladesCombatFxS2CPayload.FX_PARRY, sideColor(player), at, look,
                0.0F);
        return true;
    }

    /**
     * Server: the dodge (tier I, DUELING; spec §2.8): a dash along the movement (else the look) with i-frames.
     * 服务端：闪避（阶位 I，决斗中；规格 §2.8）：沿移动方向（否则沿视线）冲刺并获得无敌帧。
     */
    public static void dodge(ServerPlayerEntity player) {
        RivalBladesPlayerComponent state = state(player);
        long now = player.getServerWorld().getTime();
        if (!skillReady(player, state, RivalBladesRules.DODGE_MIN_TIER, state.dodgeCooldownRemaining(now))) {
            return;
        }
        Vec3d moved = new Vec3d(player.getX() - player.prevX, 0.0, player.getZ() - player.prevZ);
        Vec3d velocity = player.getVelocity();
        Vec3d horizontal = new Vec3d(velocity.x, 0.0, velocity.z);
        Vec3d dir;
        if (horizontal.lengthSquared() > 0.01) {
            dir = horizontal.normalize();
        } else if (moved.lengthSquared() > 0.005) {
            // A server player's velocity is mostly the client's business; its last step tells where it walks.
            // 服务端玩家的速度大多由客户端决定；它上一步的位移说明它在往哪走。
            dir = moved.normalize();
        } else {
            dir = horizontalLook(player);
        }
        launch(player, dir, RivalBladesRules.DODGE_SPEED, RivalBladesRules.DODGE_MIN_VERTICAL);
        state.setDodgeIFramesUntil(now + RivalBladesRules.dodgeIFrameTicks(state.tier()));
        state.setDodgeReadyTick(now + RivalBladesRules.dodgeCooldownTicks(state.tier()));
        state.sync();
        RivalBladesPresentation.combatFx(player, RivalBladesCombatFxS2CPayload.FX_DODGE, sideColor(player),
                player.getPos().add(0.0, 0.9, 0.0), dir, 0.15F);
        playAt(player, player, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 0.85F, 1.55F);
    }

    /**
     * Server: 破阵重击 (tier IV, DUELING; spec §2.9): a 5-block cone blow with stagger; into an open parry it starts a
     * clash in the striker's favour. The cooldown is spent on a miss too.
     * 服务端：破阵重击（阶位 IV，决斗中；规格 §2.9）：5 格扇形内的一击并造成僵直；撞上打开的格挡时以出招方占优开始拼刀。落空也消耗
     * 冷却。
     */
    public static void heavy(ServerPlayerEntity player) {
        RivalBladesPlayerComponent state = state(player);
        long now = player.getServerWorld().getTime();
        if (!skillReady(player, state, RivalBladesRules.HEAVY_MIN_TIER, state.heavyCooldownRemaining(now))) {
            return;
        }
        state.setHeavyReadyTick(now + RivalBladesRules.HEAVY_COOLDOWN_TICKS);
        state.setLastSwingTick(now);
        state.sync();
        Vec3d look = player.getRotationVector();
        RivalBladesPresentation.combatFx(player, RivalBladesCombatFxS2CPayload.FX_HEAVY, sideColor(player),
                player.getEyePos().add(look.multiply(1.4)), look, 0.85F);
        playAt(player, player, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.25F, 0.70F);
        playAt(player, player, SoundEvents.ENTITY_WITHER_BREAK_BLOCK, 0.80F, 1.40F);
        playAt(player, player, SparkDlcSounds.RIVAL_BLADES_SWORD_PARRY_1, 1.05F, 0.72F);

        ServerPlayerEntity rival = aliveRival(player);
        if (rival == null || player.squaredDistanceTo(rival) > RivalBladesRules.HEAVY_RANGE * RivalBladesRules.HEAVY_RANGE
                || !isFacing(player, rival, RivalBladesRules.HEAVY_MIN_DOT)) {
            return;
        }
        RivalBladesPlayerComponent rivalState = state(rival);
        if (rivalState.inDodgeIFrames(now)) {
            player.sendMessage(Text.translatable(DODGED_KEY).formatted(Formatting.AQUA), true);
            return;
        }
        if (rivalState.parrying(now) && state.clashReady(now)
                && RivalBladeClashes.start(player, rival, RivalBladesRules.CLASH_FAVOR_HEAVY)) {
            return;
        }
        int damage = RivalBladesRules.heavyDamage(state.tier());
        rivalState.setStaggerUntil(now + RivalBladesRules.scaledStaggerTicks(RivalBladesRules.HEAVY_STAGGER_TICKS,
                rivalState.tier()));
        rivalState.sync();
        RivalBladeHits.strike(player, rival, damage, RivalBladesRules.HEAVY_KNOCKBACK, true, 0.95F);
    }

    // ---- The combo / 连招 ----

    private static void duelStrike(ServerPlayerEntity attacker, ServerPlayerEntity rival, RivalBladesPlayerComponent state,
                                   long now) {
        if (tryMutualClash(attacker, rival, now)) {
            return;
        }
        if (dodged(attacker, rival, now)) {
            return;
        }
        if (now > state.comboResetAt()) {
            state.setComboStep(0);
        }
        int step = state.comboStep();
        state.setLastSwingTick(now);
        if (step == 2) {
            startLunge(attacker, state, now);
            // Already close: the thrust connects at once. / 已贴身：突刺立即命中。
            if (attacker.squaredDistanceTo(rival)
                    <= RivalBladesRules.LUNGE_IMMEDIATE_RANGE * RivalBladesRules.LUNGE_IMMEDIATE_RANGE) {
                LUNGES.remove(attacker.getUuid());
                resolveLunge(attacker, rival, now);
            }
            return;
        }
        state.setComboStep(step + 1);
        state.setComboResetAt(now + RivalBladesRules.COMBO_WINDOW_TICKS);
        state.sync();
        int fx = switch (step) {
            case 1 -> RivalBladesCombatFxS2CPayload.FX_UP_SLASH;
            case 3 -> RivalBladesCombatFxS2CPayload.FX_CLEAVE;
            default -> RivalBladesCombatFxS2CPayload.FX_SWEEP;
        };
        Vec3d look = attacker.getRotationVector();
        RivalBladesPresentation.combatFx(attacker, fx, sideColor(attacker), attacker.getEyePos().add(look.multiply(1.15)),
                look, RivalBladesRules.COMBO_SHAKE[step]);
        boolean cleave = step == 3;
        float pitch = switch (step) {
            case 1 -> 1.25F;
            case 3 -> 0.80F;
            default -> 1.10F;
        };
        playAt(attacker, rival, cleave ? SoundEvents.ENTITY_PLAYER_ATTACK_CRIT : SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP,
                1.10F, pitch);
        playAt(attacker, rival, SparkDlcSounds.RIVAL_BLADES_SWORD_PARRY_2, cleave ? 1.0F : 0.60F, cleave ? 0.78F : 1.45F);
        if (cleave) {
            playAt(attacker, rival, SoundEvents.BLOCK_ANVIL_LAND, 0.45F, 1.60F);
        }
        int damage = RivalBladesRules.comboDamage(step, state.tier());
        RivalBladeHits.strike(attacker, rival, damage, RivalBladesRules.COMBO_KNOCKBACK[step], cleave,
                RivalBladeHits.strengthOf(damage));
    }

    private static void startLunge(ServerPlayerEntity attacker, RivalBladesPlayerComponent state, long now) {
        Vec3d dir = horizontalLook(attacker);
        launch(attacker, dir, RivalBladesRules.LUNGE_SPEED, RivalBladesRules.LUNGE_MIN_VERTICAL);
        state.setComboStep(3);
        state.setComboResetAt(now + RivalBladesRules.COMBO_WINDOW_TICKS);
        state.sync();
        RivalBladesPresentation.combatFx(attacker, RivalBladesCombatFxS2CPayload.FX_THRUST, sideColor(attacker),
                attacker.getEyePos(), dir, 0.35F);
        playAt(attacker, attacker, SoundEvents.ITEM_TRIDENT_RIPTIDE_2, 0.9F, 1.35F);
        UUID rival = RivalDuelWorldComponent.rivalOf(attacker);
        if (rival != null) {
            LUNGES.put(attacker.getUuid(), new Lunge(attacker.getServerWorld(), rival,
                    now + RivalBladesRules.LUNGE_ACTIVE_TICKS));
        }
    }

    private static void resolveLunge(ServerPlayerEntity attacker, ServerPlayerEntity rival, long now) {
        if (state(rival).inDodgeIFrames(now) || tryMutualClash(attacker, rival, now)) {
            return;
        }
        int damage = RivalBladesRules.lungeDamage(state(attacker).tier());
        RivalBladesPresentation.combatFx(attacker, RivalBladesCombatFxS2CPayload.FX_THRUST, sideColor(attacker),
                rival.getPos().add(0.0, 1.0, 0.0), attacker.getRotationVector(), 0.45F);
        playAt(attacker, rival, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.0F, 1.25F);
        RivalBladeHits.strike(attacker, rival, damage, RivalBladesRules.LUNGE_KNOCKBACK, true, 0.72F);
    }

    /**
     * Server, once per world tick: every running lunge connects when the attacker's box (inflated 0.85) meets the
     * rival's, and ends at a wall ahead, after its 8 ticks, or when either leaves the duel. A frozen attacker's lunge
     * waits. / 服务端，每个世界刻一次：攻击者的碰撞箱（外扩 0.85）碰到宿敌时突进命中；前方有墙、8 刻结束或任一方离开决斗时
     * 突进结束。被冻结的攻击者的突进会等待。
     */
    static void tickLunges(ServerWorld world) {
        if (LUNGES.isEmpty()) {
            return;
        }
        long now = world.getTime();
        for (Map.Entry<UUID, Lunge> entry : List.copyOf(LUNGES.entrySet())) {
            Lunge lunge = entry.getValue();
            if (lunge.world() != world) {
                continue;
            }
            UUID id = entry.getKey();
            if (!(world.getPlayerByUuid(id) instanceof ServerPlayerEntity attacker)
                    || !(world.getPlayerByUuid(lunge.rival()) instanceof ServerPlayerEntity rival)
                    || !RivalDuelWorldComponent.isDuelPair(attacker, rival) || !mayFight(attacker) || !mayFight(rival)
                    || now > lunge.until()) {
                LUNGES.remove(id, lunge);
                continue;
            }
            if (TimeStops.isFrozen(attacker)) {
                LUNGES.put(id, new Lunge(world, lunge.rival(), lunge.until() + 1));
                continue;
            }
            Vec3d eyes = attacker.getEyePos();
            Vec3d ahead = eyes.add(horizontalLook(attacker).multiply(RivalBladesRules.LUNGE_WALL_CHECK));
            if (world.raycast(new RaycastContext(eyes, ahead, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, attacker)).getType() == HitResult.Type.BLOCK) {
                LUNGES.remove(id, lunge);
                continue;
            }
            Box reach = attacker.getBoundingBox().expand(RivalBladesRules.LUNGE_HIT_INFLATE);
            if (reach.intersects(rival.getBoundingBox())) {
                LUNGES.remove(id, lunge);
                resolveLunge(attacker, rival, now);
            }
        }
    }

    // ---- Shared rules / 共用规则 ----

    /**
     * A clash between a striker and its rival: the rival's open parry window (a perfect one favours it more), else a
     * swing of the rival within the last 6 ticks. Both must be off their clash cooldown.
     * 出招方与其宿敌之间的拼刀：宿敌打开着格挡窗口（完美格挡更占优），否则宿敌在最近 6 刻内挥过刀。双方都必须不在拼刀冷却中。
     */
    static boolean tryMutualClash(ServerPlayerEntity attacker, ServerPlayerEntity rival, long now) {
        RivalBladesPlayerComponent mine = state(attacker);
        RivalBladesPlayerComponent theirs = state(rival);
        if (!mine.clashReady(now) || !theirs.clashReady(now)) {
            return false;
        }
        if (theirs.parrying(now)) {
            int favour = theirs.perfectParry(now) ? RivalBladesRules.CLASH_FAVOR_PERFECT_PARRY
                    : RivalBladesRules.CLASH_FAVOR_PARRY;
            return RivalBladeClashes.start(attacker, rival, favour);
        }
        if (theirs.lastSwingTick() > 0 && now - theirs.lastSwingTick() <= RivalBladesRules.CLASH_MUTUAL_SWING_TICKS) {
            return RivalBladeClashes.start(attacker, rival, 0);
        }
        return false;
    }

    /**
     * The rival is inside its dodge i-frames: the blow does nothing, it shows the dodge and the attacker is told.
     * 宿敌处于闪避无敌帧中：这一击无效，显示闪避并告知攻击者。
     */
    private static boolean dodged(ServerPlayerEntity attacker, ServerPlayerEntity rival, long now) {
        if (!state(rival).inDodgeIFrames(now)) {
            return false;
        }
        playAt(attacker, rival, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 0.7F, 1.6F);
        RivalBladesPresentation.combatFx(rival, RivalBladesCombatFxS2CPayload.FX_DODGE, sideColor(rival),
                rival.getPos().add(0.0, 1.0, 0.0), rival.getRotationVector(), 0.0F);
        attacker.sendMessage(Text.translatable(DODGED_KEY).formatted(Formatting.AQUA), true);
        return true;
    }

    /**
     * Both a fight's players: alive in the round, not a spectator, not frozen by a time stop.
     * 战斗双方的共同条件：在局存活、不是旁观者、未被时停冻结。
     */
    static boolean mayFight(ServerPlayerEntity player) {
        return player.isAlive() && !player.isSpectator() && GameFunctions.isPlayerPlayingAndAlive(player)
                && !TimeStops.isFrozen(player);
    }

    /**
     * The dodge's and heavy strike's gates, with the refusal shown: DUELING, the tier, a fighter, no clash, no stagger,
     * no role-skill lock, no Fear, not riding, off cooldown. / 闪避与破阵重击的门槛，并显示拒绝原因：决斗中、阶位、能战斗、
     * 不在拼刀、无僵直、无职业技能锁、无恐惧、未骑乘、冷却结束。
     */
    private static boolean skillReady(ServerPlayerEntity player, RivalBladesPlayerComponent state, int minTier,
                                      int cooldownLeft) {
        if (!RivalDuelWorldComponent.isDueling(player)) {
            if (RivalDuelWorldComponent.phase(player) != null) {
                player.sendMessage(Text.translatable(NOT_DUELING_KEY).formatted(Formatting.GRAY), true);
            }
            return false;
        }
        if (!mayFight(player) || player.hasVehicle() || player.isSleeping() || RivalBladeClashes.isInClash(player)
                || state.staggered(player.getServerWorld().getTime()) || SparkTraitsApi.isRoleSkillBlocked(player)) {
            return false;
        }
        if (state.tier() < minTier) {
            player.sendMessage(Text.translatable(SKILL_LOCKED_KEY).formatted(Formatting.YELLOW), true);
            return false;
        }
        if (GrandWitchFearService.isPlayerFeared(player)) {
            GrandWitchFearService.sendSkillBlocked(player);
            return false;
        }
        if (cooldownLeft > 0) {
            player.sendMessage(Text.translatable(SKILL_COOLDOWN_KEY, (cooldownLeft + 19) / 20)
                    .formatted(Formatting.GRAY), true);
            return false;
        }
        return true;
    }

    /**
     * Marks both players in combat now (the duel clock's "in combat" window and drain counter read it).
     * 把双方标记为此刻交战（决斗时钟的“交战中”窗口与脱战计数读取它）。
     */
    public static void markCombat(ServerPlayerEntity a, ServerPlayerEntity b, long now) {
        // MERGE(core): call RivalDuelService.markCombat(a, b) here instead (wip/rb-core; it does exactly this).
        // MERGE（核心）：合并后改为调用 RivalDuelService.markCombat(a, b)（wip/rb-core；做的正是这件事）。
        state(a).markCombat(now);
        state(b).markCombat(now);
    }

    /** The living, DUELING rival of {@code player} in its world, or null. / 玩家在其世界中存活且决斗中的宿敌，没有则为 null。 */
    static @Nullable ServerPlayerEntity aliveRival(ServerPlayerEntity player) {
        UUID rival = RivalDuelWorldComponent.rivalOf(player);
        if (rival != null && player.getServerWorld().getPlayerByUuid(rival) instanceof ServerPlayerEntity found
                && RivalDuelWorldComponent.isDuelPair(player, found) && mayFight(found)) {
            return found;
        }
        return null;
    }

    static boolean isFacing(ServerPlayerEntity attacker, ServerPlayerEntity target, double minDot) {
        Vec3d toTarget = target.getEyePos().subtract(attacker.getEyePos());
        if (toTarget.lengthSquared() < 1.0E-6) {
            return true;
        }
        return attacker.getRotationVector().normalize().dotProduct(toTarget.normalize()) >= minDot;
    }

    static Vec3d horizontalLook(ServerPlayerEntity player) {
        Vec3d look = player.getRotationVector();
        Vec3d horizontal = new Vec3d(look.x, 0.0, look.z);
        return horizontal.lengthSquared() > 1.0E-4 ? horizontal.normalize() : new Vec3d(0.0, 0.0, 1.0);
    }

    /** Sets the player's velocity and tells its own client at once. / 设置玩家速度并立即告知其客户端。 */
    static void launch(ServerPlayerEntity player, Vec3d dir, double speed, double minVertical) {
        player.setVelocity(dir.x * speed, Math.max(player.getVelocity().y, minVertical), dir.z * speed);
        sendVelocity(player);
    }

    static void sendVelocity(ServerPlayerEntity player) {
        player.velocityModified = true;
        player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
    }

    static RivalBladesPlayerComponent state(ServerPlayerEntity player) {
        return RivalBladesPlayerComponent.KEY.get(player);
    }

    static int sideColor(ServerPlayerEntity player) {
        return RivalBladesRules.sideColor(RivalDuelWorldComponent.side(player), true);
    }

    static void playAt(ServerPlayerEntity source, ServerPlayerEntity at, SoundEvent sound, float volume, float pitch) {
        source.getServerWorld().playSound(null, at.getX(), at.getY() + 1.0, at.getZ(), sound, SoundCategory.PLAYERS,
                volume, pitch);
    }

    static void playAt(ServerPlayerEntity source, ServerPlayerEntity at, RegistryEntry<SoundEvent> sound, float volume,
                       float pitch) {
        playAt(source, at, sound.value(), volume, pitch);
    }

    /** Forgets every lunge (round edges, server stop). / 遗忘所有突进（回合两端、停服）。 */
    static void clearLunges() {
        LUNGES.clear();
    }

    /** Forgets one player's lunge (disconnect). / 遗忘某名玩家的突进（断线）。 */
    static void forget(UUID player) {
        LUNGES.remove(player);
    }
}
