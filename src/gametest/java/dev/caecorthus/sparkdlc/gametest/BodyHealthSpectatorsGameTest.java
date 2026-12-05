package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthSpectators;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Who receives another player's body health and fractures (owner 2026-12-03: spectators of a running round may see the
 * living players' health): the owner always; an eliminated spectator and a spectator without a role while a round
 * runs, from the end of the tick that settles them; never a living participant, a dead player back in adventure mode
 * (an active Wraith), a player whose Last Stand is pending or anyone outside a round. The bleeding tiers still go to
 * everyone, the fractures only to the owner and the spectators.
 * 谁会收到其他玩家的部位血量与骨折（所有者 2026-12-03：进行中对局的旁观者可以查看存活玩家的血量）：拥有者始终会收到；对局进行时，
 * 已出局的旁观者与没有职业的旁观者会收到（从确认其身份的那一刻结束时起）；存活参与者、回到冒险模式的死者（活动中的冤魂）、背水一战
 * 待决的玩家以及对局之外的任何人都不会收到。出血等级
 * 仍发给所有人，骨折只发给拥有者与旁观者。
 */
public final class BodyHealthSpectatorsGameTest implements FabricGameTest {
    /**
     * Its own batch: the round has to run across server ticks (a new spectator is served from the end of the tick that
     * settles them), and while a round runs Wathe puts every other player of the world in spectator mode, so no other
     * test may run beside it. A living killer, time on the clock and a play area around the structure keep Wathe from
     * ending it or killing its players.
     * 单独一批：对局需要跨服务端刻运行（新旁观者从确认其身份的那一刻结束时起才会收到），而对局进行时 Wathe 会把世界中其他所有玩家
     * 设为旁观模式，因此不能有其他测试与之同时运行。一名存活的杀手、剩余时间与围绕结构的游玩区域使 Wathe 既不会结束它，也不会杀死其中
     * 的玩家。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "body_health_spectators")
    public void onlyRoundSpectatorsReceiveOtherPlayersHealth(TestContext test) {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GameTimeComponent clock = GameTimeComponent.KEY.get(world);
        MapVariablesWorldComponent map = MapVariablesWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        int oldTime = clock.getTime();
        Box oldPlayArea = map.getPlayArea();
        List<FakePlayer> players = new ArrayList<>();
        Runnable cleanUp = () -> {
            for (FakePlayer player : players) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
            clock.setTime(oldTime);
            map.setPlayArea(oldPlayArea);
        };
        FakePlayer living;
        FakePlayer other;
        FakePlayer victim;
        FakePlayer watcher;
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            clock.setTime(20 * 60 * 10);
            // The test structure may lie below Wathe's play area, whose floor kills ("fell out of the train").
            // 测试结构可能位于 Wathe 游玩区域之下，而低于其底面会致死（“掉出列车”）。
            map.setPlayArea(new Box(test.getAbsolutePos(BlockPos.ORIGIN)).expand(32.0));
            add(test, players, "Killer", WatheRoles.KILLER, GameMode.ADVENTURE);
            living = add(test, players, "Living", WatheRoles.CIVILIAN, GameMode.ADVENTURE);
            other = add(test, players, "Other", WatheRoles.CIVILIAN, GameMode.ADVENTURE);
            victim = add(test, players, "Victim", WatheRoles.CIVILIAN, GameMode.ADVENTURE);
            watcher = add(test, players, "Watcher", null, GameMode.SPECTATOR);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(living);

            check(body.shouldSyncWith(living), "the owner receives their own pool");
            check(!BodyHealthSpectators.watches(other) && !body.shouldSyncWith(other),
                    "a living participant never receives another pool");
            check(!BodyHealthSpectators.watches(victim) && !body.shouldSyncWith(victim), "the victim before the kill");
            check(format(world, living, other) == BodyConditionComponent.FORMAT_PARTS,
                    "a living participant gets the bleeding tiers only");
            check(format(world, living, living) == BodyConditionComponent.FORMAT_PARTS_FULL,
                    "the owner gets the fractures");

            GameFunctions.killPlayer(victim, false, null, GameConstants.DeathReasons.KNIFE, true);
            check(victim.isSpectator() && game.isPlayerDead(victim.getUuid()), "the kill made the victim a dead spectator");
            check(BodyHealthSpectators.watches(victim), "the victim watches once dead");
            check(!body.shouldSyncWith(victim) && format(world, living, victim) == BodyConditionComponent.FORMAT_PARTS,
                    "nothing is sent before the end of the tick settles the new spectator (a Wraith turns there)");
        } catch (RuntimeException | Error failure) {
            cleanUp.run();
            throw failure;
        }
        test.waitAndRun(2, () -> {
            try {
                BodyHealthComponent body = BodyHealthComponent.KEY.get(living);
                check(BodyHealthSpectators.receives(victim) && body.shouldSyncWith(victim),
                        "an eliminated spectator receives a living player's pool");
                check(format(world, living, victim) == BodyConditionComponent.FORMAT_PARTS_FULL,
                        "an eliminated spectator gets the fractures");
                check(BodyHealthSpectators.watches(watcher) && body.shouldSyncWith(watcher),
                        "a spectator without a role receives a living player's pool");
                check(!BodyHealthSpectators.watches(other) && !body.shouldSyncWith(other),
                        "a living participant still never receives another pool: spectator " + other.isSpectator()
                                + ", dead " + game.isPlayerDead(other.getUuid()) + ", role " + game.getRole(other)
                                + ", running " + game.isRunning() + ", at " + other.getBlockPos());

                TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(victim);
                traits.setLastStandPending(true);
                check(!BodyHealthSpectators.watches(victim) && !body.shouldSyncWith(victim),
                        "a player whose Last Stand is pending receives nothing");
                traits.setLastStandPending(false);

                victim.changeGameMode(GameMode.ADVENTURE);
                check(!BodyHealthSpectators.watches(victim) && !body.shouldSyncWith(victim),
                        "a dead player back in adventure mode (an active Wraith) receives nothing");
                check(format(world, living, victim) == BodyConditionComponent.FORMAT_PARTS,
                        "an active Wraith gets the bleeding tiers only");
                victim.changeGameMode(GameMode.SPECTATOR);

                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
                check(!BodyHealthSpectators.watches(victim) && !body.shouldSyncWith(victim)
                        && !BodyHealthSpectators.watches(watcher) && !body.shouldSyncWith(watcher),
                        "outside a round no spectator receives another pool");

                check(BodyHealthSpectators.watches(true, true, false, false), "pure: a spectator of a running round");
                check(!BodyHealthSpectators.watches(false, true, false, false), "pure: no round");
                check(!BodyHealthSpectators.watches(true, false, false, false), "pure: not in spectator mode");
                check(!BodyHealthSpectators.watches(true, true, true, false), "pure: playing and alive");
                check(!BodyHealthSpectators.watches(true, true, false, true), "pure: Last Stand pending");
            } finally {
                cleanUp.run();
            }
            test.complete();
        });
    }

    private static FakePlayer add(TestContext test, List<FakePlayer> players, String name, @Nullable Role role,
                                  GameMode mode) {
        ServerWorld world = test.getWorld();
        FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name));
        // Inside the test structure (and the play area the test sets around it). / 位于测试结构之内（以及测试围绕它设定的游玩区域内）。
        player.setPosition(test.getAbsolutePos(new BlockPos(1, 1, 1 + players.size())).toCenterPos());
        world.onPlayerConnected(player);
        players.add(player);
        if (role != null) {
            GameWorldComponent.KEY.get(world).addRole(player.getUuid(), role);
        }
        player.changeGameMode(mode);
        return player;
    }

    /** The format byte of {@code owner}'s condition packet for {@code recipient}. / 发给 {@code recipient} 的伤病包格式字节。 */
    private static byte format(ServerWorld world, ServerPlayerEntity owner, ServerPlayerEntity recipient) {
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        try {
            BodyConditionComponent.KEY.get(owner).writeSyncPacket(buf, recipient);
            return buf.readByte();
        } finally {
            buf.release();
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new AssertionError(what);
        }
    }
}
