/*
 * Derived from StarRailExpress RivalBladeClashManager at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPresentation;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesClashStateS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesCombatFxS2CPayload;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The clash 拼刀 (spec §2.6): a blow meeting an open parry, two swings within 6 ticks or a heavy strike into a parry
 * locks the two duellists into a 2.5 s A/B prompt duel. A correct press moves the gauge 11 (+1 per streak, to +4) its
 * owner's way, a wrong one 4 back; at ±100 or the end, |gauge| &lt; 8 is a tie (both thrown back), otherwise the winner
 * throws the loser back with a 14-point blade blow and a stagger. Both then wait 8 s for the next clash. While a
 * clash runs both are pulled to 1.7 blocks apart and their vanilla blows and skills are input A / refused. A time stop
 * freezing either holds the clash (its end moves). Sessions are keyed by player and dropped at round edges, disconnect
 * and death. Server thread only.
 *
 * <p>The session's {@code gauge} is from A's view (A = the player passed first to {@link #start}); B's HUD gets its
 * negation. A negative favour therefore favours B (the parrier).</p>
 *
 * 拼刀（规格 §2.6）：一击撞上打开的格挡、两人 6 刻内各挥一刀、或破阵重击撞上格挡时，两名决斗者被锁进 2.5 秒的 A/B 提示角力。
 * 按对一次把角力条向自己推 11（连对每次 +1，最多 +4），按错退回 4；到 ±100 或时间结束时，|角力值| &lt; 8 为平局（双方震开），否则
 * 胜者以一记 14 点刀伤和僵直把败者斩退。之后双方都要等 8 秒才能再拼刀。拼刀期间双方被拉到相距 1.7 格，原版攻击作为 A 键，技能被
 * 拒绝。时停冻结任一方时拼刀暂停（结束时间顺延）。会话按玩家记录，在回合两端、断线与死亡时丢弃。仅在服务端线程。
 *
 * <p>会话的 {@code gauge} 以 A（第一个传入 {@link #start} 的玩家）的视角记录；B 的 HUD 收到其相反数。因此负的倾向有利于
 * B（格挡方）。</p>
 */
public final class RivalBladeClashes {
    static final String TIE_KEY = "message.sparkdlc.rival_blades.clash_tie";
    static final String WIN_KEY = "message.sparkdlc.rival_blades.clash_win";
    static final String LOSE_KEY = "message.sparkdlc.rival_blades.clash_lose";

    static final class Session {
        final UUID a;
        final UUID b;
        long end;
        int gauge;
        int expectedA;
        int expectedB;
        int streakA;
        int streakB;
        long lastInputA = -10L;
        long lastInputB = -10L;
        /** Settled and removed: guards the re-entry of the loser's death. / 已结算并移除：防止败者死亡回调重入。 */
        boolean resolved;

        Session(UUID a, UUID b, long now, int favourA) {
            this.a = a;
            this.b = b;
            this.end = now + RivalBladesRules.CLASH_DURATION_TICKS;
            this.gauge = MathHelper.clamp(favourA, -RivalBladesRules.CLASH_INITIAL_GAUGE_CLAMP,
                    RivalBladesRules.CLASH_INITIAL_GAUGE_CLAMP);
            this.expectedA = ThreadLocalRandom.current().nextInt(2);
            this.expectedB = ThreadLocalRandom.current().nextInt(2);
        }

        boolean involves(UUID id) {
            return a.equals(id) || b.equals(id);
        }
    }

    private static final List<Session> ACTIVE = new ArrayList<>();

    private RivalBladeClashes() {
    }

    public static boolean isInClash(ServerPlayerEntity player) {
        return find(player.getUuid()) != null;
    }

    /**
     * Starts a clash between {@code a} and {@code b} with the gauge leaning {@code favourA} towards A. False when they
     * are no living duel pair, either is already clashing or on its clash cooldown.
     * 以向 A 倾斜 {@code favourA} 的角力值开始 {@code a} 与 {@code b} 的拼刀。二人不是存活的决斗对、任一方已在拼刀或处于拼刀冷却
     * 时为 false。
     */
    public static boolean start(ServerPlayerEntity a, ServerPlayerEntity b, int favourA) {
        if (a == b || a.getServerWorld() != b.getServerWorld() || !RivalDuelWorldComponent.isDuelPair(a, b)
                || isInClash(a) || isInClash(b)) {
            return false;
        }
        RivalBladesPlayerComponent stateA = RivalBladeCombat.state(a);
        RivalBladesPlayerComponent stateB = RivalBladeCombat.state(b);
        long now = a.getServerWorld().getTime();
        if (!stateA.clashReady(now) || !stateB.clashReady(now)) {
            return false;
        }
        // Who held the blow must be read before the parry windows are cleared below.
        // 必须在下面清空格挡窗口之前记下谁架住了这一刀。
        boolean aParried = stateA.parrying(now);
        boolean bParried = stateB.parrying(now);
        a.stopUsingItem();
        b.stopUsingItem();
        for (RivalBladesPlayerComponent state : new RivalBladesPlayerComponent[]{stateA, stateB}) {
            state.setParryUntil(0L);
            state.setParryPerfectUntil(0L);
            state.setInClash(true);
            state.sync();
        }
        RivalBladeCombat.markCombat(a, b, now);
        Session session = new Session(a.getUuid(), b.getUuid(), now, favourA);
        ACTIVE.add(session);

        Vec3d mid = middle(a, b);
        RivalBladesPresentation.combatFx(a, RivalBladesCombatFxS2CPayload.FX_CLASH_SPARK, RivalBladesRules.GOLD, mid,
                a.getRotationVector(), 0.75F);
        play(a.getServerWorld(), mid, SparkDlcSounds.RIVAL_BLADES_SWORD_PARRY_1, 1.3F, 1.0F);
        play(a.getServerWorld(), mid, SoundEvents.BLOCK_ANVIL_LAND, 0.7F, 1.4F);
        // Only the side that held the blow shakes; on two swings, the side the gauge leans against.
        // 只有架住这一刀的一方震屏；双方对劈时，由角力倾向判断被压制的一方。
        if (bParried) {
            RivalBladesPresentation.parryTo(b, mid, 0.85F);
        } else if (aParried) {
            RivalBladesPresentation.parryTo(a, mid, 0.85F);
        } else {
            RivalBladesPresentation.parryTo(favourA <= 0 ? b : a, mid, 0.6F);
        }
        syncHud(a, b, session, now);
        return true;
    }

    /**
     * A clash press of {@code player} ({@link RivalBladesRules#CLASH_INPUT_A} / {@code _B}); ignored outside a clash,
     * faster than one per 2 ticks, or while either side is frozen.
     * {@code player} 的一次拼刀按键；不在拼刀中、快于每 2 刻一次或任一方被冻结时忽略。
     */
    public static void handleInput(ServerPlayerEntity player, int input) {
        if (input != RivalBladesRules.CLASH_INPUT_A && input != RivalBladesRules.CLASH_INPUT_B) {
            return;
        }
        Session session = find(player.getUuid());
        if (session == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        ServerPlayerEntity pA = player(world, session.a);
        ServerPlayerEntity pB = player(world, session.b);
        if (pA == null || pB == null || TimeStops.isFrozen(pA) || TimeStops.isFrozen(pB)) {
            return;
        }
        long now = world.getTime();
        boolean isA = session.a.equals(player.getUuid());
        long last = isA ? session.lastInputA : session.lastInputB;
        if (now - last < RivalBladesRules.CLASH_INPUT_RATE_TICKS) {
            return;
        }
        if (isA) {
            session.lastInputA = now;
        } else {
            session.lastInputB = now;
        }
        int expected = isA ? session.expectedA : session.expectedB;
        if (input == expected) {
            int streak = isA ? ++session.streakA : ++session.streakB;
            int delta = RivalBladesRules.clashCorrectStep(streak);
            session.gauge = clampGauge(session.gauge + (isA ? delta : -delta));
            int next = ThreadLocalRandom.current().nextInt(2);
            if (isA) {
                session.expectedA = next;
            } else {
                session.expectedB = next;
            }
            play(world, player.getPos().add(0.0, 1.0, 0.0), SparkDlcSounds.RIVAL_BLADES_SWORD_PARRY_2, 1.0F,
                    1.0F + Math.min(streak, 6) * 0.09F);
            ServerPlayerEntity other = isA ? pB : pA;
            RivalBladesPresentation.combatFx(player, RivalBladesCombatFxS2CPayload.FX_CLASH_SPARK,
                    RivalBladeCombat.sideColor(player), middle(player, other).add(0.0, 0.05, 0.0),
                    player.getRotationVector(), 0.35F);
        } else {
            if (isA) {
                session.streakA = 0;
                session.gauge = clampGauge(session.gauge - RivalBladesRules.CLASH_WRONG_STEP);
            } else {
                session.streakB = 0;
                session.gauge = clampGauge(session.gauge + RivalBladesRules.CLASH_WRONG_STEP);
            }
            play(world, player.getPos().add(0.0, 1.0, 0.0), SoundEvents.ITEM_SHIELD_BLOCK, 0.7F, 0.65F);
        }
        if (Math.abs(session.gauge) >= RivalBladesRules.CLASH_GAUGE_MAX) {
            finish(session, pA, pB, now);
        } else {
            syncHud(pA, pB, session, now);
        }
    }

    /**
     * Server, once per world tick: holds both at 1.7 blocks, sends the HUD and sparks, ends a clash at its time, and
     * drops one whose players are gone, dead or out of the duel. / 服务端，每个世界刻一次：把双方保持在 1.7 格，发送 HUD 与
     * 火花，到时结束拼刀，并丢弃玩家已离开、死亡或不再决斗的拼刀。
     */
    static void tick(ServerWorld world) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        long now = world.getTime();
        // Settling can kill the loser, whose death hook cancels clashes: walk a snapshot.
        // 结算可能杀死败者，其死亡回调会取消拼刀：遍历快照。
        for (Session session : List.copyOf(ACTIVE)) {
            if (session.resolved || !ACTIVE.contains(session)) {
                continue;
            }
            ServerPlayerEntity pA = world.getServer().getPlayerManager().getPlayer(session.a);
            ServerPlayerEntity pB = world.getServer().getPlayerManager().getPlayer(session.b);
            if (pA != null && pA.getServerWorld() != world) {
                continue;
            }
            if (pA == null || pB == null || pB.getServerWorld() != world || !alive(pA) || !alive(pB)
                    || !RivalDuelWorldComponent.isDuelPair(pA, pB)) {
                drop(session, pA, pB, now);
                continue;
            }
            if (TimeStops.isFrozen(pA) || TimeStops.isFrozen(pB)) {
                session.end++;
                continue;
            }
            pull(pA, pB);
            if (now % 4L == 0L) {
                RivalBladesPresentation.combatFx(pA, RivalBladesCombatFxS2CPayload.FX_CLASH_SPARK,
                        RivalBladesRules.GOLD, middle(pA, pB), pA.getRotationVector(), 0.25F);
            }
            syncHud(pA, pB, session, now);
            if (now >= session.end) {
                finish(session, pA, pB, now);
            }
        }
    }

    /** Ends every clash of {@code player} without a winner (death, disconnect). / 无胜负地结束玩家的所有拼刀（死亡、断线）。 */
    static void cancelFor(ServerPlayerEntity player) {
        long now = player.getServerWorld().getTime();
        for (Session session : List.copyOf(ACTIVE)) {
            if (!session.resolved && session.involves(player.getUuid())) {
                ServerWorld world = player.getServerWorld();
                drop(session, world.getServer().getPlayerManager().getPlayer(session.a),
                        world.getServer().getPlayerManager().getPlayer(session.b), now);
            }
        }
    }

    /** Forgets every clash (round edges, server stop). / 遗忘所有拼刀（回合两端、停服）。 */
    static void clearAll() {
        for (Session session : ACTIVE) {
            session.resolved = true;
        }
        ACTIVE.clear();
    }

    // ---- Settling / 结算 ----

    private static void finish(Session session, ServerPlayerEntity pA, ServerPlayerEntity pB, long now) {
        if (session.resolved) {
            return;
        }
        session.resolved = true;
        ACTIVE.remove(session);
        release(pA, pB, now);
        ServerWorld world = pA.getServerWorld();
        Vec3d mid = middle(pA, pB);
        if (Math.abs(session.gauge) < RivalBladesRules.CLASH_TIE_THRESHOLD) {
            Vec3d dir = horizontalBetween(pA, pB);
            knock(pA, dir.multiply(-RivalBladesRules.CLASH_TIE_PUSH));
            knock(pB, dir.multiply(RivalBladesRules.CLASH_TIE_PUSH));
            RivalBladesPresentation.combatFx(pA, RivalBladesCombatFxS2CPayload.FX_CLASH_FINISH, RivalBladesRules.GOLD,
                    mid, dir, 0.9F);
            play(world, mid, SoundEvents.BLOCK_ANVIL_LAND, 1.2F, 1.1F);
            RivalBladesPresentation.parryTo(pA, mid, 0.95F);
            RivalBladesPresentation.parryTo(pB, mid, 0.95F);
            pA.sendMessage(Text.translatable(TIE_KEY).formatted(Formatting.YELLOW), true);
            pB.sendMessage(Text.translatable(TIE_KEY).formatted(Formatting.YELLOW), true);
            return;
        }
        boolean aWon = session.gauge > 0;
        ServerPlayerEntity winner = aWon ? pA : pB;
        ServerPlayerEntity loser = aWon ? pB : pA;
        Vec3d dir = horizontalBetween(winner, loser);
        knock(loser, dir.multiply(RivalBladesRules.CLASH_LOSER_PUSH));
        knock(winner, dir.multiply(-RivalBladesRules.CLASH_WINNER_PUSH));
        RivalBladesPlayerComponent loserState = RivalBladeCombat.state(loser);
        loserState.setStaggerUntil(now + RivalBladesRules.scaledStaggerTicks(RivalBladesRules.CLASH_LOSS_STAGGER_TICKS,
                loserState.tier()));
        loserState.sync();
        RivalBladesPresentation.combatFx(winner, RivalBladesCombatFxS2CPayload.FX_CLASH_FINISH,
                RivalBladeCombat.sideColor(winner), mid, dir, 1.3F);
        play(world, mid, SoundEvents.ENTITY_WITHER_BREAK_BLOCK, 1.0F, 1.3F);
        play(world, mid, SparkDlcSounds.RIVAL_BLADES_SWORD_PARRY_1, 1.3F, 0.85F);
        // Only the winner gets the strong shake; the loser is the one thrown. / 只有胜者获得强力震屏；败者是被弹开的一方。
        RivalBladesPresentation.parryTo(winner, mid, 1.0F);
        winner.sendMessage(Text.translatable(WIN_KEY).formatted(Formatting.GOLD), true);
        loser.sendMessage(Text.translatable(LOSE_KEY).formatted(Formatting.RED), true);
        // The throw above already moved the loser; the blow adds no push of its own.
        // 上面的震退已经推开败者；这一击不再附加推力。
        RivalBladeHits.strike(winner, loser, RivalBladesRules.CLASH_WIN_DAMAGE, -1.0, false, 1.0F);
    }

    private static void drop(Session session, @Nullable ServerPlayerEntity pA, @Nullable ServerPlayerEntity pB,
                             long now) {
        session.resolved = true;
        ACTIVE.remove(session);
        release(pA, pB, now);
    }

    /** Clears the clash flags, starts the clash cooldown and closes the HUD. / 清除拼刀标记、开始拼刀冷却并关闭 HUD。 */
    private static void release(@Nullable ServerPlayerEntity pA, @Nullable ServerPlayerEntity pB, long now) {
        for (ServerPlayerEntity player : new ServerPlayerEntity[]{pA, pB}) {
            if (player == null) {
                continue;
            }
            RivalBladesPlayerComponent state = RivalBladeCombat.state(player);
            state.setInClash(false);
            state.setClashCooldownUntil(now + RivalBladesRules.CLASH_COOLDOWN_TICKS);
            state.sync();
            send(player, RivalBladesClashStateS2CPayload.inactive());
        }
    }

    private static void syncHud(ServerPlayerEntity pA, ServerPlayerEntity pB, Session session, long now) {
        int remaining = (int) Math.max(0L, session.end - now);
        send(pA, new RivalBladesClashStateS2CPayload(true, session.gauge, remaining,
                RivalBladesRules.CLASH_DURATION_TICKS, session.expectedA, session.streakA, pB.getName().getString(),
                RivalDuelWorldComponent.side(pA)));
        send(pB, new RivalBladesClashStateS2CPayload(true, -session.gauge, remaining,
                RivalBladesRules.CLASH_DURATION_TICKS, session.expectedB, session.streakB, pA.getName().getString(),
                RivalDuelWorldComponent.side(pB)));
    }

    private static void pull(ServerPlayerEntity pA, ServerPlayerEntity pB) {
        Vec3d delta = pB.getPos().subtract(pA.getPos());
        Vec3d horizontal = new Vec3d(delta.x, 0.0, delta.z);
        double distance = horizontal.length();
        if (distance > 0.05 && distance < RivalBladesRules.CLASH_PULL_MAX_DISTANCE) {
            double pull = (distance - RivalBladesRules.CLASH_SEPARATION) * RivalBladesRules.CLASH_PULL_FACTOR;
            if (Math.abs(pull) > 0.01) {
                Vec3d dir = horizontal.normalize();
                pA.setVelocity(dir.multiply(pull));
                pB.setVelocity(dir.multiply(-pull));
                RivalBladeCombat.sendVelocity(pA);
                RivalBladeCombat.sendVelocity(pB);
            }
        }
        pA.fallDistance = 0.0F;
        pB.fallDistance = 0.0F;
    }

    private static void knock(ServerPlayerEntity player, Vec3d horizontalPush) {
        player.setVelocity(horizontalPush.x, RivalBladesRules.CLASH_PUSH_VERTICAL, horizontalPush.z);
        RivalBladeCombat.sendVelocity(player);
    }

    private static Vec3d horizontalBetween(ServerPlayerEntity from, ServerPlayerEntity to) {
        Vec3d delta = to.getPos().subtract(from.getPos());
        Vec3d horizontal = new Vec3d(delta.x, 0.0, delta.z);
        return horizontal.lengthSquared() > 1.0E-4 ? horizontal.normalize() : RivalBladeCombat.horizontalLook(from);
    }

    private static Vec3d middle(ServerPlayerEntity a, ServerPlayerEntity b) {
        return a.getPos().add(b.getPos()).multiply(0.5).add(0.0, 1.0, 0.0);
    }

    private static boolean alive(ServerPlayerEntity player) {
        return player.isAlive() && !player.isSpectator()
                && dev.doctor4t.wathe.game.GameFunctions.isPlayerPlayingAndAlive(player);
    }

    private static int clampGauge(int gauge) {
        return MathHelper.clamp(gauge, -RivalBladesRules.CLASH_GAUGE_MAX, RivalBladesRules.CLASH_GAUGE_MAX);
    }

    private static @Nullable Session find(UUID id) {
        for (Session session : ACTIVE) {
            if (!session.resolved && session.involves(id)) {
                return session;
            }
        }
        return null;
    }

    private static @Nullable ServerPlayerEntity player(ServerWorld world, UUID id) {
        return world.getServer().getPlayerManager().getPlayer(id);
    }

    private static void play(ServerWorld world, Vec3d at, SoundEvent sound, float volume, float pitch) {
        world.playSound(null, at.x, at.y, at.z, sound, SoundCategory.PLAYERS, volume, pitch);
    }

    private static void send(ServerPlayerEntity player, RivalBladesClashStateS2CPayload payload) {
        if (ServerPlayNetworking.canSend(player, RivalBladesClashStateS2CPayload.ID)) {
            ServerPlayNetworking.send(player, payload);
        }
    }
}
