package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.sabotage.BlackoutBlindnessLedger;
import dev.caecorthus.sparkdlc.sabotage.BlackoutSightService;
import dev.caecorthus.sparkdlc.sabotage.LightsSabotageService;
import dev.caecorthus.sparkdlc.sabotage.OutageMode;
import dev.caecorthus.sparkdlc.sabotage.SabotageType;
import dev.caecorthus.sparkdlc.sabotage.SabotageWorldComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Blackout line vision, the server grant ({@code sabotage.BlackoutBlindnessLedger#granted}): who is told to draw block
 * edge lines in the dark. A lights sabotage outage blinds nobody, yet it is the only blackout a round can start, so
 * the players Wathe's effect pass would have blinded are granted the lines there too (owner 2026-12-05); a Wathe
 * blackout keeps granting them to those it blinds. Each test fakes a running round, fakes the blackout by Wathe's
 * private {@code ticks}, and runs Wathe's private {@code applyBlackoutEffects}, into which the mod's wrapper is woven,
 * by reflection, so everything happens inside the one server tick the ledger's marks stay fresh for.
 * 熄灯线条视野的服务端授权（{@code sabotage.BlackoutBlindnessLedger#granted}）：告诉谁在黑暗中绘制方块边线。灯光破坏的熄灯
 * 不致盲任何人，却是对局中唯一能发起的熄灯，因此 Wathe 的效果循环本会致盲的玩家在其中同样得到线条（所有者 2026-12-05）；
 * Wathe 的熄灯仍然把线条给被它致盲的玩家。每个测试都伪造一局进行中的对局，通过 Wathe 的私有字段 {@code ticks} 伪造熄灯，
 * 并用反射执行 Wathe 的私有方法 {@code applyBlackoutEffects}（本模组的包装已织入其中），因此一切都发生在记录表标记仍然有效的
 * 同一个服务端刻内。
 */
public final class BlackoutLineSightGameTest implements FabricGameTest {
    private static final int BLACKOUT_TICKS = 200;

    /**
     * A lights outage: Wathe's pass blinds nobody, and those it would have blinded get the lines, unless they have
     * Night Vision or a Blindness from anything else. / 灯光破坏的熄灯：Wathe 的效果循环不致盲任何人，而本会被它致盲的玩家得到
     * 线条，除非他们拥有夜视或带有其他来源的失明。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLightsOutageGrantsLineVisionToThoseItDarkens(TestContext context) {
        Round round = new Round(context, "outage");
        try {
            round.checkLit();
            ServerPlayerEntity civilian = round.player("civilian", WatheRoles.CIVILIAN, 0);
            ServerPlayerEntity killer = round.player("killer", WatheRoles.KILLER, 2);
            ServerPlayerEntity blinded = round.player("blinded", WatheRoles.CIVILIAN, 4);
            round.begin();
            // Blinded by something else before the lights go out. / 熄灯之前已被其他来源致盲。
            blind(blinded);

            round.lightsOutage(killer);
            round.blackout(BLACKOUT_TICKS);
            round.applyBlackoutEffects();

            check(!civilian.hasStatusEffect(StatusEffects.BLINDNESS), "a lights outage blinds nobody");
            check(BlackoutBlindnessLedger.granted(civilian, true),
                    "a civilian the outage darkens is granted line vision");
            check(killer.hasStatusEffect(StatusEffects.NIGHT_VISION), "the killer keeps Night Vision in an outage");
            check(!BlackoutBlindnessLedger.granted(killer, true), "the killer is granted no line vision");
            check(blinded.hasStatusEffect(StatusEffects.BLINDNESS), "the other Blindness is still on its player");
            check(!BlackoutBlindnessLedger.granted(blinded, true),
                    "a civilian blinded by another source stays fully blind in an outage");
            check(!BlackoutBlindnessLedger.granted(civilian, false), "no line vision is granted without a blackout");

            civilian.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, BLACKOUT_TICKS));
            check(!BlackoutBlindnessLedger.granted(civilian, true), "Night Vision takes the lines away");
            civilian.removeStatusEffect(StatusEffects.NIGHT_VISION);
            round.applyBlackoutEffects();
            check(BlackoutBlindnessLedger.granted(civilian, true), "the lines are back once Night Vision is gone");

            blind(civilian);
            check(!BlackoutBlindnessLedger.granted(civilian, true),
                    "a Blindness from another source takes the lines away in an outage");
            civilian.removeStatusEffect(StatusEffects.BLINDNESS);
            round.applyBlackoutEffects();
            check(BlackoutBlindnessLedger.granted(civilian, true), "the lines are back once that Blindness is gone");
        } finally {
            round.restore();
        }
        round.checkRestored();
        context.complete();
    }

    /**
     * The path that already existed: a Wathe blackout blinds the civilian, and that Blindness earns the lines.
     * 原有的路径：Wathe 的熄灯致盲平民，这份失明换来线条。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWatheBlackoutStillGrantsLineVisionToTheBlinded(TestContext context) {
        Round round = new Round(context, "wathe");
        try {
            round.checkLit();
            ServerPlayerEntity civilian = round.player("civilian", WatheRoles.CIVILIAN, 0);
            ServerPlayerEntity killer = round.player("killer", WatheRoles.KILLER, 2);
            round.begin();

            round.blackout(BLACKOUT_TICKS);
            round.applyBlackoutEffects();

            check(civilian.hasStatusEffect(StatusEffects.BLINDNESS), "a Wathe blackout blinds the civilian");
            check(BlackoutBlindnessLedger.granted(civilian, true),
                    "a civilian the blackout blinds is granted line vision");
            check(!BlackoutBlindnessLedger.granted(civilian, false), "no line vision is granted without a blackout");
            check(killer.hasStatusEffect(StatusEffects.NIGHT_VISION)
                    && !killer.hasStatusEffect(StatusEffects.BLINDNESS), "the killer gets Night Vision, not Blindness");
            check(!BlackoutBlindnessLedger.granted(killer, true), "the killer is granted no line vision");
        } finally {
            round.restore();
        }
        round.checkRestored();
        context.complete();
    }

    /**
     * Nobody is granted the lines while no blackout marks them, whatever the caller says about the blackout; and a
     * player who is not playing and alive is never granted them in an outage, not even one the outage's pass marked
     * a moment before they died. / 没有熄灯为其设下标记时，无论调用方怎么描述熄灯状态，都没有人得到线条；不是存活参与者的玩家
     * 在破坏熄灯中永远得不到线条，即使破坏熄灯的效果循环在其死亡前一瞬刚为其设下标记。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noLineVisionOutsideABlackout(TestContext context) {
        Round round = new Round(context, "none");
        try {
            round.checkLit();
            ServerPlayerEntity civilian = round.player("civilian", WatheRoles.CIVILIAN, 0);
            ServerPlayerEntity killer = round.player("killer", WatheRoles.KILLER, 2);
            ServerPlayerEntity dead = round.player("dead", WatheRoles.CIVILIAN, 4);
            ServerPlayerEntity late = round.player("late", WatheRoles.CIVILIAN, 6);
            // In the world, with no role in the round. / 在世界里，但在本局没有身份。
            ServerPlayerEntity bystander = round.player("bystander", null, 8);
            round.begin();
            round.game.markPlayerDead(dead.getUuid());
            check(!GameFunctions.isPlayerPlayingAndAlive(dead) && !GameFunctions.isPlayerPlayingAndAlive(bystander),
                    "the dead player and the bystander are not playing and alive");

            check(!round.blackout.isBlackoutActive(), "no blackout is on");
            for (ServerPlayerEntity player : round.players) {
                check(!BlackoutBlindnessLedger.granted(player, true) && !BlackoutBlindnessLedger.granted(player, false),
                        player.getNameForScoreboard() + " is granted nothing while no blackout marks them");
            }

            round.lightsOutage(killer);
            round.blackout(BLACKOUT_TICKS);
            round.applyBlackoutEffects();
            check(!BlackoutBlindnessLedger.granted(dead, true), "a dead player is granted nothing in an outage");
            check(!BlackoutBlindnessLedger.granted(bystander, true),
                    "a player outside the round is granted nothing in an outage");
            // Wathe's pass saw this one alive; the death right after it withholds the lines within the same tick.
            // Wathe 的效果循环执行时此人还活着；随后的死亡在同一刻内就让线条不再给予。
            check(BlackoutBlindnessLedger.granted(late, true), "alive, the late player is granted line vision");
            round.game.markPlayerDead(late.getUuid());
            check(!BlackoutBlindnessLedger.granted(late, true),
                    "a player who died after the outage's pass is granted nothing");
            check(!BlackoutBlindnessLedger.granted(civilian, false) && !BlackoutBlindnessLedger.granted(late, false),
                    "no line vision is granted without a blackout");
        } finally {
            round.restore();
        }
        round.checkRestored();
        context.complete();
    }

    /** A Blindness of another source, as a role or an item gives it. / 其他来源的失明，如同职业或物品所给予的。 */
    private static void blind(ServerPlayerEntity player) {
        check(player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, BLACKOUT_TICKS)),
                "the other Blindness lands on " + player.getNameForScoreboard());
    }

    /**
     * A faked running round around players made by the test, with Wathe's blackout and the sabotage outage of its
     * world at hand; {@link #restore} puts everything back. Modelled on {@code DeathCauseConsumersGameTest.Round}.
     * 围绕测试所建玩家伪造的进行中对局，并握有所在世界的 Wathe 熄灯与破坏熄灯；{@link #restore} 会恢复一切。
     * 以 {@code DeathCauseConsumersGameTest.Round} 为蓝本。
     */
    private static final class Round {
        final TestContext context;
        final ServerWorld world;
        final GameWorldComponent game;
        final WorldBlackoutComponent blackout;
        final SabotageWorldComponent sabotage;
        final String name;
        final List<ServerPlayerEntity> players = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        /** Wathe's private blackout countdown. / Wathe 的私有熄灯倒计时。 */
        private final Field ticks;
        /** Wathe's private effect pass, with the mod's wrapper woven in. / Wathe 的私有效果循环，已织入本模组的包装。 */
        private final Method effectPass;
        private final int ticksBefore;
        private final @Nullable SabotageWorldComponent.Outage outageBefore;
        /** The outage this test started, if any. / 本测试发起的破坏熄灯（若有）。 */
        private @Nullable SabotageWorldComponent.Outage outage;

        Round(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            blackout = WorldBlackoutComponent.KEY.get(world);
            sabotage = SabotageWorldComponent.KEY.get(world);
            try {
                ticks = WorldBlackoutComponent.class.getDeclaredField("ticks");
                ticks.setAccessible(true);
                effectPass = WorldBlackoutComponent.class.getDeclaredMethod("applyBlackoutEffects", ServerWorld.class);
                effectPass.setAccessible(true);
                ticksBefore = ticks.getInt(blackout);
            } catch (ReflectiveOperationException e) {
                throw new GameTestException("Wathe's blackout has no ticks / applyBlackoutEffects: " + e);
            }
            outageBefore = sabotage.outage();
            statusBefore = game.getGameStatus();
            // See BodyDamageGameTest.Round. / 见 BodyDamageGameTest.Round。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
        }

        /** The world is lit when the test starts. / 测试开始时世界没有熄灯。 */
        void checkLit() {
            check(outageBefore == null, "no sabotage outage is on when a test starts: " + outageBefore);
            check(ticksBefore == 0 && !blackout.isBlackoutActive(),
                    "no blackout is on when a test starts: " + ticksBefore);
        }

        /**
         * A new online player in the world, {@code east} blocks east, with {@code role} or outside the round.
         * 一名新的在线玩家，位于东侧 {@code east} 格，持有 {@code role} 或不在本局中。
         */
        ServerPlayerEntity player(String who, @Nullable Role role, int east) {
            UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-blackout-line-sight-" + name + "-" + who)
                    .getBytes(StandardCharsets.UTF_8));
            ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                    new GameProfile(uuid, name + "_" + who), SyncedClientOptions.createDefault());
            new SilentNetworkHandler(player);
            player.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(1 + east, 2, 1))));
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            onlinePlayers(world).put(uuid, player);
            if (role != null) {
                game.addRole(player, role);
            }
            players.add(player);
            return player;
        }

        void begin() {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity player : players) {
                check(GameFunctions.isPlayerPlayingAndAlive(player) == game.hasAnyRole(player.getUuid()),
                        "the faked round counts exactly its role holders as alive: " + player.getNameForScoreboard());
            }
        }

        /**
         * Registers a lights outage the way {@code LightsSabotageService.trigger} does before it asks Wathe for the
         * blackout; the empty test structure has no lamps for the real trigger.
         * 按 {@code LightsSabotageService.trigger} 在向 Wathe 请求熄灯之前的方式登记一次灯光破坏熄灯；空的测试结构里没有灯，
         * 无法使用真正的触发。
         */
        void lightsOutage(ServerPlayerEntity initiator) {
            check(sabotage.outage() == null, "the one outage slot is free");
            outage = sabotage.startOutage(SabotageType.LIGHTS, OutageMode.REPAIR, world.getTime(),
                    initiator.getUuid(), initiator.getGameProfile().getName(), false, false);
            check(LightsSabotageService.suppressesBlindness(world), "a lights outage is on");
        }

        /** Wathe's blackout with {@code remaining} ticks left. / 剩余 {@code remaining} 刻的 Wathe 熄灯。 */
        void blackout(int remaining) {
            setTicks(remaining);
            check(blackout.isBlackoutActive(), "Wathe's blackout is on");
        }

        /**
         * One run of Wathe's effect pass, as its tick does while a blackout lasts.
         * 执行一次 Wathe 的效果循环，如同熄灯期间它每刻所做。
         */
        void applyBlackoutEffects() {
            try {
                effectPass.invoke(blackout, world);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException failure) {
                    throw failure;
                }
                throw new GameTestException("Wathe's effect pass failed: " + e.getCause());
            } catch (IllegalAccessException e) {
                throw new GameTestException("Wathe's effect pass cannot be called: " + e);
            }
        }

        private void setTicks(int value) {
            try {
                ticks.setInt(blackout, value);
            } catch (IllegalAccessException e) {
                throw new GameTestException("Wathe's blackout ticks cannot be set: " + e);
            }
        }

        /** Never throws a check: it runs in a finally. / 不抛出检查失败：它在 finally 中执行。 */
        void restore() {
            try {
                // Only the outage this test started; one found at the start is not ours to end.
                // 只结束本测试发起的破坏熄灯；开始时就存在的不归我们结束。
                if (outage != null && sabotage.outage() == outage) {
                    sabotage.endOutage();
                }
                setTicks(ticksBefore);
            } finally {
                for (ServerPlayerEntity player : players) {
                    // Also drops the ledger's other-source records. / 同时清掉记录表中其他来源失明的记录。
                    player.clearStatusEffects();
                }
                // The round reset's own hook: forgets the ledger marks of every player still in the world.
                // 对局重置自己的入口：忘掉仍在世界中的每名玩家在记录表里的标记。
                BlackoutSightService.clear(world);
                Map<UUID, ServerPlayerEntity> online = onlinePlayers(world);
                for (ServerPlayerEntity player : players) {
                    ResetPlayer.EVENT.invoker().onReset(player);
                }
                if (game.getGameStatus() != statusBefore) {
                    game.setGameStatus(statusBefore);
                }
                for (ServerPlayerEntity player : players) {
                    UUID uuid = player.getUuid();
                    game.getRoles().remove(uuid);
                    game.getGameProfiles().remove(uuid);
                    ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                    online.remove(uuid, player);
                    world.removePlayer(player, Entity.RemovalReason.DISCARDED);
                }
            }
        }

        /**
         * After {@link #restore}: no outage and no blackout were left behind.
         * 在 {@link #restore} 之后：没有留下破坏熄灯与熄灯。
         */
        void checkRestored() {
            check(sabotage.outage() == outageBefore, "the test leaves no outage behind: " + sabotage.outage());
            int ticksNow;
            try {
                ticksNow = ticks.getInt(blackout);
            } catch (IllegalAccessException e) {
                throw new GameTestException("Wathe's blackout ticks cannot be read: " + e);
            }
            check(ticksNow == ticksBefore && !blackout.isBlackoutActive(),
                    "the test leaves no blackout behind: " + ticksNow);
            check(game.getGameStatus() == statusBefore, "the game status is back: " + game.getGameStatus());
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }

    /** Sends nothing: the fake players have no client. / 不发送任何数据：伪造的玩家没有客户端。 */
    private static final class SilentNetworkHandler extends ServerPlayNetworkHandler {
        SilentNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
