package dev.caecorthus.sparkdlc.role.neutral.jester;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.replay.role.RoleKitReplayFormatters;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Server side of the Jester Moment tweaks. An innocent's shot freezes everyone (no movement, locked view, no items or
 * skills: the Engineer stun lock) through the Jester's fake death. When the Jester revives and starts transforming,
 * everyone, the Jester included, is shuffled onto someone else's spot and set free to run before the moment begins;
 * NoellesRoles' everyone-looks-like-the-Jester view starts at the same time (synced below and in the client mixin).
 * The Jester is cut off from voice throughout, and nothing kills its fake corpse. The kill-driven grayscale is
 * client-only.
 * 小丑时刻调整的服务端部分。好人一枪打中小丑后，全员立即定身（不能移动、视角锁定、不能用物品和技能，复用工程师定身），
 * 持续整个假死阶段。小丑复活开始转变时，所有人（含小丑）被打乱到别人的位置并解除定身，可以在时刻开始前逃跑；
 * NoellesRoles 的“所有人都像小丑”视角同时开启（见下方同步与客户端 mixin）。小丑全程听不到也说不出，假死期间不会被杀死。
 * 按击杀的灰度只在客户端。
 */
public final class JesterMomentService {
    /**
     * The Jester lying still (fake corpse, stasis) as a protection (an immunity). Not saved, not on the wire.
     * 小丑静止不动（假尸体、禁锢）作为一项保护（免疫）。不保存，也不上线路。
     */
    public static final Identifier STILLNESS_PROTECTION = SparkDLC.id("jester_stillness");

    private JesterMomentService() {
    }

    /**
     * Voice thread: whether this player is a Jester whose moment has been triggered, so they can neither speak nor hear.
     * The component flags are checked first, so ordinary players never touch the role map off-thread.
     * 语音线程：该玩家是否为已触发小丑时刻的小丑（既不能说话也听不到）。先查组件标记，普通玩家不会在主线程外读取角色表。
     */
    public static boolean isVoiceBlocked(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return false;
        }
        JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(player);
        boolean inPsychoMode = jester.inPsychoMode;
        boolean transitioning = jester.isTransitioning();
        if (!inPsychoMode && !transitioning) {
            return false;
        }
        boolean isJester = GameWorldComponent.KEY.get(player.getWorld()).isRole(player, Noellesroles.JESTER);
        return JesterMomentRules.isVoiceBlocked(isJester, inPsychoMode, transitioning);
    }

    /**
     * Server, at the head of every kill: whether to drop it because the victim is a Jester lying in its fake death.
     * NoellesRoles guards only the stasis after the revive, and Wathe still counts the spectating Jester as alive, so a
     * bomb, poison, grenade or curse could finish off the fake corpse. Leaving the game still kills: the transition is
     * reset first, so the Jester dies as an ordinary player and NoellesRoles' after-kill reset can't put it back in
     * adventure mode.
     * 服务端，每次击杀开头：受害者是处于假死的小丑时是否丢弃本次击杀。NoellesRoles 只保护复活后的禁锢阶段，
     * Wathe 也仍把旁观中的小丑视为存活，所以炸弹、毒、手雷、诅咒都能杀死这具假尸体。离开游戏仍会死亡：先重置转变，
     * 小丑按普通玩家死亡，NoellesRoles 的死后重置不会把它切回冒险模式。
     */
    public static boolean blocksFakeDeathKill(ServerPlayerEntity victim, Identifier deathReason) {
        JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(victim);
        if (jester.spectatorTicks <= 0) {
            return false;
        }
        boolean isJester = GameWorldComponent.KEY.get(victim.getWorld()).isRole(victim, Noellesroles.JESTER);
        boolean leavingGame = leavesGame(deathReason);
        if (!JesterMomentRules.blocksKillDuringFakeDeath(isJester, jester.spectatorTicks, leavingGame)) {
            if (isJester && leavingGame) {
                jester.reset();
            }
            return false;
        }

        NbtCompound extra = new NbtCompound();
        extra.putString("death_reason", deathReason.toString());
        GameRecordManager.recordGlobalEvent(victim.getServerWorld(),
                RoleKitReplayFormatters.JESTER_FAKE_DEATH_KILL_BLOCKED, victim, extra);
        return true;
    }

    /**
     * The Jester's two still states as immunities of the body-health pool ({@code SparkDLC#registerProtections}),
     * each by the test of the kill hook that guards it, with nothing written: the fake corpse
     * ({@link JesterMomentRules#blocksKillDuringFakeDeath}, the test of {@link #blocksFakeDeathKill}; the corpse is a
     * spectator, so in practice only what vanilla lets hurt a spectator reaches it), and NoellesRoles' stasis after
     * the revive ({@link #inStasis}). Leaving the game is not blocked by either, as for the kill. A voided hit records
     * nothing and resets nothing: the kill hooks do that when a death is refused.
     * 小丑的两种静止状态作为部位血量池的免疫（{@code SparkDLC#registerProtections}），各自沿用守护它的击杀钩子的判定，且不写入
     * 任何东西：假尸体（{@link JesterMomentRules#blocksKillDuringFakeDeath}，即 {@link #blocksFakeDeathKill} 的判定；假尸体是
     * 旁观者，因此实际上只有原版允许伤及旁观者的来源才会到达这里），以及 NoellesRoles 复活后的禁锢（{@link #inStasis}）。与击杀
     * 相同，两者都不阻止离开游戏。被判无效的受击不做记录、不做重置：拒绝死亡时由击杀钩子负责这些。
     */
    public static ProtectionAnswer answerHit(Attack hit) {
        ServerPlayerEntity victim = hit.victim();
        if (!GameWorldComponent.KEY.get(victim.getWorld()).isRole(victim, Noellesroles.JESTER)) {
            return ProtectionAnswer.pass();
        }
        JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(victim);
        boolean leavingGame = leavesGame(hit.deathReason());
        return JesterMomentRules.blocksKillDuringFakeDeath(true, jester.spectatorTicks, leavingGame)
                || inStasis(jester, hit.deathReason())
                ? ProtectionAnswer.voided()
                : ProtectionAnswer.pass();
    }

    /**
     * NoellesRoles' stasis guard, read as it is written in its one {@code KillPlayer.BEFORE} listener: a Jester in
     * stasis is spared every death but a fall out of the train and leaving the game (compared there by reference to
     * the same constants).
     * NoellesRoles 禁锢守卫，按其唯一的 {@code KillPlayer.BEFORE} 监听中的写法读取：处于禁锢中的小丑免于一切死亡，坠车与离开
     * 游戏除外（那里按引用与相同的常量比较）。
     */
    static boolean inStasis(JesterPlayerComponent jester, Identifier deathReason) {
        return jester.inStasis && !GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)
                && !GameConstants.DeathReasons.ESCAPED.equals(deathReason);
    }

    private static boolean leavesGame(Identifier deathReason) {
        return GameConstants.DeathReasons.ESCAPED.equals(deathReason)
                || GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason);
    }

    /**
     * Server: an innocent's shot just put the Jester into its fake death. Everyone else freezes until it revives.
     * 服务端：好人的一枪刚让小丑进入假死。其余所有人定身，直到小丑复活。
     */
    public static void onFakeDeathStarted(ServerPlayerEntity jester, int fakeDeathTicks) {
        int ticks = JesterMomentRules.freezeTicks(fakeDeathTicks);
        for (ServerPlayerEntity player : participants(jester.getServerWorld())) {
            if (player != jester) {
                EngineerStunnedPlayerComponent.KEY.get(player).freeze(ticks);
            }
        }
    }

    /**
     * Server: the Jester has revived at its death spot and is about to enter stasis (the transformation). Everyone,
     * the Jester included, moves to someone else's frozen spot and is released, so the others can run before the moment
     * starts. Runs before NoellesRoles records the stasis point, so the Jester's stasis lock holds its new spot.
     * Everyone gets up first and every spot is one a player can stand on: Wathe couches and ottomans sink a seated
     * player's feet into the floor, and whoever was sent there fell through it and out of the train. Someone who left
     * their seat while frozen is pulled back to the riding spot the freeze locked at the shot, so there is no seat to
     * get up from and their spot is still at seat height, inside the couch; it is raised onto the seat.
     * 服务端：小丑已在死亡处复活，即将进入禁锢（转变）。所有人（含小丑）移到别人被定住的位置并解除定身，
     * 其他人可以在时刻开始前逃跑。在 NoellesRoles 记录禁锢点之前执行，因此小丑的禁锢会锁在新位置。
     * 所有人先起身，每个位置都能站住：Wathe 的沙发和脚凳让坐着的玩家脚陷进地板，被换过去的人会穿过地板掉出列车。
     * 定身期间离座的人会被拉回中枪时锁定的乘坐位置，已无座可起，其位置仍在坐姿高度、沙发里面；该位置会被抬到座位上。
     */
    public static void onTransformationStarted(ServerPlayerEntity jester) {
        ServerWorld world = jester.getServerWorld();
        List<ServerPlayerEntity> players = participants(world);
        if (!players.contains(jester)) {
            players.add(jester);
        }
        List<Spot> spots = new ArrayList<>(players.size());
        for (ServerPlayerEntity player : players) {
            standUp(player);
            spots.add(new Spot(standingSpot(world, player), player.getYaw(), player.getPitch()));
        }
        int[] targets = JesterMomentRules.shuffleSpots(players.size(), bound -> world.getRandom().nextInt(bound));
        for (int i = 0; i < players.size(); i++) {
            ServerPlayerEntity player = players.get(i);
            Spot spot = spots.get(targets[i]);
            // Release before moving: a frozen player is pulled back to their lock point every tick.
            // 先解除再传送：定身中的玩家每 tick 都会被拉回锁定点。
            EngineerStunnedPlayerComponent.KEY.get(player).clear();
            player.teleport(world, spot.pos().x, spot.pos().y, spot.pos().z, spot.yaw(), spot.pitch());
            player.fallDistance = 0.0F;
            if (player != jester) {
                player.sendMessage(Text.translatable("message.sparkdlc.jester_moment.shuffled")
                        .formatted(Formatting.LIGHT_PURPLE), true);
            }
        }

        NbtCompound extra = new NbtCompound();
        extra.putInt("players", players.size());
        GameRecordManager.recordGlobalEvent(world, RoleKitReplayFormatters.JESTER_POSITIONS_SHUFFLED, jester, extra);
    }

    /**
     * Server: out of bed and off any seat, as NoellesRoles' Swapper does before a swap. A sleeper would otherwise be
     * moved still lying down, and a seated player's position is not a standing spot. Vanilla puts a sleeper beside its
     * bed and a sitter on top of its seat.
     * 服务端：下床、离座，与 NoellesRoles 换位者交换前的做法相同。否则睡着的人会躺着被传走，坐着的人的位置也不是站立点。
     * 原版会把睡着的人放到床边，把坐着的人放到座位上面。
     */
    private static void standUp(ServerPlayerEntity player) {
        if (player.isSleeping()) {
            player.wakeUp();
        }
        if (player.hasVehicle()) {
            player.stopRiding();
        }
    }

    /**
     * The player's position with the feet raised out of any block they are inside or standing in (see
     * {@link JesterMomentRules#standingFeetY}). The footprint is pulled in a hair so a wall the player is pressed
     * against does not count.
     * 玩家位置，脚从陷入或站在其中的方块中抬出（见 {@link JesterMomentRules#standingFeetY}）。站立范围略微内缩，
     * 贴着的墙不算在内。
     */
    private static Vec3d standingSpot(ServerWorld world, ServerPlayerEntity player) {
        Vec3d pos = player.getPos();
        Box footprint = PlayerEntity.STANDING_DIMENSIONS.getBoxAt(pos).contract(1.0E-4D, 0.0D, 1.0E-4D);
        Box scan = footprint.withMinY(pos.y).withMaxY(pos.y + JesterMomentRules.MAX_FEET_LIFT);
        List<JesterMomentRules.Span> spans = new ArrayList<>();
        for (VoxelShape shape : world.getBlockCollisions(player, scan)) {
            shape.forEachBox((minX, minY, minZ, maxX, maxY, maxZ) -> {
                if (maxX > scan.minX && minX < scan.maxX && maxZ > scan.minZ && minZ < scan.maxZ) {
                    spans.add(new JesterMomentRules.Span(minY, maxY));
                }
            });
        }
        return new Vec3d(pos.x, JesterMomentRules.standingFeetY(pos.y, spans), pos.z);
    }

    /**
     * Living, in-round survival players; a player swallowed by a Taotie is inside it and stays there.
     * 局内存活的生存模式玩家；被饕餮吞下的玩家在其腹中，不参与。
     */
    private static List<ServerPlayerEntity> participants(ServerWorld world) {
        List<ServerPlayerEntity> players = new ArrayList<>();
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (GameFunctions.isPlayerPlayingAndAlive(player)
                    && GameFunctions.isPlayerAliveAndSurvival(player)
                    && !SwallowedPlayerComponent.isPlayerSwallowed(player)) {
                players.add(player);
            }
        }
        return players;
    }

    private record Spot(Vec3d pos, float yaw, float pitch) {
    }
}
