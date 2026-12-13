package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Owner rules of 2026-12-01: a living Lone Dancer holds up nobody else's win (the sworn pair's curtain and harvest
 * still do, inside the win event), and the dancer's feigned victims still count as alive; a partner's death nobody
 * else caused, or a revenge target who leaves, spends the survivor's anger; the shadow oath's linked death reaches an
 * offline partner when they rejoin.
 * 所有者 2026-12-01 的规则：存活的独舞者不拖住任何其他胜利（影誓搭档的谢幕与收割仍会在胜负事件内阻断），独舞者的假死受害者仍算存活；无人负责的搭档死亡或
 * 复仇对象离开都会使幸存者愤怒平息；影誓同归会在离线搭档重新加入时补上。
 */
public final class DualFacedOwnerRulesGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void killersWinWhileTheDancerLives(TestContext context) throws ReflectiveOperationException {
        new Round(context).run((round, game) -> {
            ServerPlayerEntity dancer = round.join(DualFacedRoles.resolve(DualFacedRoles.DANCER));
            ServerPlayerEntity killer = round.join(WatheRoles.KILLER);
            ServerPlayerEntity civilian = round.join(WatheRoles.CIVILIAN);
            GameFunctions.killPlayer(civilian, false, killer, GameConstants.DeathReasons.KNIFE, true);
            round.tickWinCheck();
            check(game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING, "the dancer no longer blocks the round");
            check(round.results.getWinStatus() == GameFunctions.WinStatus.KILLERS, "the killers win normally");
            check(!round.results.didWin(dancer.getUuid()), "the dancer does not share the killers' win");
        });
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void feignedCiviliansStillCountAsAlive(TestContext context) throws ReflectiveOperationException {
        new Round(context).run((round, game) -> {
            ServerPlayerEntity dancer = round.join(DualFacedRoles.resolve(DualFacedRoles.DANCER));
            ServerPlayerEntity killer = round.join(WatheRoles.KILLER);
            ServerPlayerEntity feigned = round.join(WatheRoles.CIVILIAN);
            ServerPlayerEntity civilian = round.join(WatheRoles.CIVILIAN);
            check(DancerFeignService.tryFeign(dancer, feigned, GameConstants.DeathReasons.GUN), "the dancer feigns a civilian");
            GameFunctions.killPlayer(civilian, false, killer, GameConstants.DeathReasons.KNIFE, true);
            round.tickWinCheck();
            check(game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "a feigned civilian is alive, so the killers have not won");
            check(!game.isPlayerDead(feigned.getUuid()), "the feigned civilian is not counted dead");
            GameFunctions.killPlayer(dancer, false, killer, GameConstants.DeathReasons.KNIFE, true);
            check(!DancerFeignService.isFeigned(feigned), "the dancer's death releases the victim");
        });
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCurtainHoldsTheRoundInsideTheWinEvent(TestContext context) throws ReflectiveOperationException {
        new Round(context).run((round, game) -> {
            ServerPlayerEntity gun = round.join(DualFacedRoles.resolve(DualFacedRoles.INITIAL));
            ServerPlayerEntity blade = round.join(DualFacedRoles.resolve(DualFacedRoles.INITIAL));
            ServerPlayerEntity killer = round.join(WatheRoles.KILLER);
            ServerPlayerEntity civilian = round.join(WatheRoles.CIVILIAN);
            round.state.reset(18);
            DualFacedService.onOath(gun, blade);
            round.state.kills = 4;
            GameFunctions.killPlayer(civilian, false, killer, GameConstants.DeathReasons.KNIFE, true);
            check(round.state.phase == DualFacedRound.Phase.CURTAIN, "the curtain started");
            round.tickWinCheck();
            check(game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "the curtain holds the killers' win while the killer lives");
            GameFunctions.killPlayer(killer, false, gun, GameConstants.DeathReasons.GUN, true);
            round.tickWinCheck();
            check(game.getGameStatus() == GameWorldComponent.GameStatus.STOPPING
                    && round.results.didWin(gun.getUuid()) && round.results.didWin(blade.getUuid()),
                    "with only the pair left, both members win");
        });
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPartnerNobodyKilledSpendsTheSurvivorsAnger(TestContext context) throws ReflectiveOperationException {
        new Round(context).run((round, game) -> {
            Role initial = DualFacedRoles.resolve(DualFacedRoles.INITIAL);
            ServerPlayerEntity survivor = round.join(initial);
            ServerPlayerEntity fallen = round.join(initial);
            round.join(WatheRoles.KILLER);
            round.pair(survivor, fallen);
            GameFunctions.killPlayer(fallen, false, null, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN, true);
            check(game.isPlayerDead(survivor.getUuid()), "a fall kills the survivor too (anger spent)");
            check(!DualFacedRoles.is(game.getRole(survivor), DualFacedRoles.AVENGER), "no avenger without a target");

            ServerPlayerEntity second = round.join(initial);
            ServerPlayerEntity suicide = round.join(initial);
            round.pair(second, suicide);
            GameFunctions.killPlayer(suicide, false, suicide, GameConstants.DeathReasons.GUN, true);
            check(game.isPlayerDead(second.getUuid()), "the partner's own hand spends the survivor's anger");
        });
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRevengeTargetWhoLeavesSpendsTheAvengersAnger(TestContext context) throws ReflectiveOperationException {
        new Round(context).run((round, game) -> {
            Role initial = DualFacedRoles.resolve(DualFacedRoles.INITIAL);
            ServerPlayerEntity survivor = round.join(initial);
            ServerPlayerEntity fallen = round.join(initial);
            ServerPlayerEntity target = round.join(WatheRoles.KILLER);
            round.join(WatheRoles.CIVILIAN);
            round.pair(survivor, fallen);
            GameFunctions.killPlayer(fallen, false, target, GameConstants.DeathReasons.KNIFE, true);
            check(target.getUuid().equals(DualFacedService.revengeTarget(survivor)), "the survivor hunts the killer");
            round.leave(target);
            DualFacedService.tick(round.world);
            check(game.isPlayerDead(survivor.getUuid()), "the target left without dying to the avenger: anger spent");
            check(DualFacedService.revengeTarget(survivor) == null, "the hunt is over");
        });
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theOathDeathWaitsForAnOfflinePartner(TestContext context) throws ReflectiveOperationException {
        new Round(context).run((round, game) -> {
            Role initial = DualFacedRoles.resolve(DualFacedRoles.INITIAL);
            ServerPlayerEntity gun = round.join(initial);
            ServerPlayerEntity blade = round.join(initial);
            ServerPlayerEntity killer = round.join(WatheRoles.KILLER);
            round.join(WatheRoles.CIVILIAN);
            round.state.reset(18);
            DualFacedService.onOath(gun, blade);
            round.leave(blade);
            GameFunctions.killPlayer(gun, false, killer, GameConstants.DeathReasons.KNIFE, true);
            check(round.state.phase == DualFacedRound.Phase.UNBOUND, "the pair ends with the first death");
            check(!game.isPlayerDead(blade.getUuid()), "the offline partner is not marked dead behind their back");
            ServerPlayerEntity back = round.rejoin(blade);
            DualFacedService.onJoin(back);
            check(game.isPlayerDead(blade.getUuid()), "the linked death lands on rejoin");
        });
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theOathDeathEndsALoneDancersFeign(TestContext context) throws ReflectiveOperationException {
        new Round(context).run((round, game) -> {
            Role initial = DualFacedRoles.resolve(DualFacedRoles.INITIAL);
            ServerPlayerEntity dancer = round.join(DualFacedRoles.resolve(DualFacedRoles.DANCER));
            ServerPlayerEntity gun = round.join(initial);
            ServerPlayerEntity blade = round.join(initial);
            ServerPlayerEntity killer = round.join(WatheRoles.KILLER);
            round.state.reset(18);
            DualFacedService.onOath(gun, blade);
            check(DancerFeignService.tryFeign(dancer, blade, GameConstants.DeathReasons.KNIFE), "the blade is feigned");
            GameFunctions.killPlayer(gun, false, killer, GameConstants.DeathReasons.KNIFE, true);
            check(game.isPlayerDead(blade.getUuid()), "a forced terminal penalty passes the feign");
            check(!DancerFeignService.isFeigned(blade), "the feign is over");
        });
        context.complete();
    }

    /**
     * Only the registered penalties end a feign: another forced terminal death, such as the Bell's toll, is still
     * refused, as before PR #21. 只有登记过的惩罚能终结假死：其他强制终结死亡（如钟声）仍与 PR #21 之前一样被拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void otherForcedTerminalDeathsStillBounceOffAFeign(TestContext context) throws ReflectiveOperationException {
        new Round(context).run((round, game) -> {
            ServerPlayerEntity dancer = round.join(DualFacedRoles.resolve(DualFacedRoles.DANCER));
            ServerPlayerEntity civilian = round.join(WatheRoles.CIVILIAN);
            round.join(WatheRoles.KILLER);
            check(DancerFeignService.tryFeign(dancer, civilian, GameConstants.DeathReasons.KNIFE), "the civilian is feigned");
            GameFunctions.killPlayer(civilian, false, null, SparkDlcDeathReasons.BELL_TOLL, true);
            check(!game.isPlayerDead(civilian.getUuid()), "a forced Bell toll does not pass the feign");
            check(DancerFeignService.isFeigned(civilian), "the feign holds");
        });
        context.complete();
    }

    /**
     * Owner 2026-12-12: no identity of the pair drops the gun. Shooting an innocent with any Wathe revolver is not
     * punished, and Wathe's death drop keeps every gun (the Oath gun among them) on the dead; a Civilian still is
     * punished and still drops. / 所有者 2026-12-12：这对搭档的任何身份都不掉枪。用任何 Wathe 左轮射杀无辜者都不受罚，Wathe 的
     * 死亡掉落把所有枪（包括影誓之枪）留在死者身上；平民仍会受罚、仍会掉枪。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noDualFacedIdentityDropsTheGun(TestContext context) throws ReflectiveOperationException {
        new Round(context).run((round, game) -> {
            ServerPlayerEntity victim = round.join(WatheRoles.CIVILIAN);
            ServerPlayerEntity civilian = round.join(WatheRoles.CIVILIAN);
            civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.REVOLVER));
            ShouldPunishGunShooter.PunishResult plain =
                    ShouldPunishGunShooter.EVENT.invoker().shouldPunish(civilian, victim);
            check(plain == null || plain.shouldPunish(), "a Civilian is still punished");
            check(GameFunctions.shouldDropOnDeath(new ItemStack(WatheItems.REVOLVER), civilian),
                    "a Civilian's revolver still drops on death");
            for (Identifier id : List.of(DualFacedRoles.INITIAL, DualFacedRoles.GUN, DualFacedRoles.BLADE,
                    DualFacedRoles.AVENGER, DualFacedRoles.DANCER)) {
                ServerPlayerEntity shooter = round.join(DualFacedRoles.resolve(id));
                shooter.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.REVOLVER));
                ShouldPunishGunShooter.PunishResult result =
                        ShouldPunishGunShooter.EVENT.invoker().shouldPunish(shooter, victim);
                check(result != null && !result.shouldPunish() && !result.hasCustomPunishment(),
                        id + " is not punished for shooting an innocent");
                check(!GameFunctions.shouldDropOnDeath(new ItemStack(WatheItems.REVOLVER), shooter)
                                && !GameFunctions.shouldDropOnDeath(DualFacedWeapons.oathGun(), shooter)
                                && !GameFunctions.shouldDropOnDeath(DualFacedWeapons.dancerGun(), shooter),
                        id + " keeps its guns on death");
            }
        });
        context.complete();
    }

    private interface Body {
        void run(Round round, GameWorldComponent game);
    }

    /** One isolated round on the test world, restored afterwards. / 测试世界上一局隔离的对局，结束后还原。 */
    private static final class Round {
        final TestContext context;
        final ServerWorld world;
        final PlayerManager manager;
        final Map<UUID, ServerPlayerEntity> online;
        final GameRoundEndComponent results;
        final DualFacedRound state;
        final List<ServerPlayerEntity> actors = new ArrayList<>();

        @SuppressWarnings("unchecked")
        Round(TestContext context) throws ReflectiveOperationException {
            this.context = context;
            this.world = context.getWorld();
            this.manager = world.getServer().getPlayerManager();
            // Connectionless actors join the online lookup production uses, without a login or handshake.
            // 无连接测试玩家登记到生产代码使用的在线索引，不走登录或握手。
            var field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            this.online = (Map<UUID, ServerPlayerEntity>) field.get(manager);
            this.results = GameRoundEndComponent.KEY.get(world.getScoreboard());
            this.state = DualFacedRound.KEY.get(world);
        }

        void run(Body body) {
            GameWorldComponent game = GameWorldComponent.KEY.get(world);
            GameTimeComponent time = GameTimeComponent.KEY.get(world);
            NbtCompound previousGame = new NbtCompound();
            NbtCompound previousResults = new NbtCompound();
            NbtCompound previousRound = new NbtCompound();
            game.writeToNbt(previousGame, world.getRegistryManager());
            results.writeToNbt(previousResults, world.getRegistryManager());
            state.writeToNbt(previousRound, world.getRegistryManager());
            int previousTime = time.time;
            try {
                game.clearRoleMap();
                state.reset(0);
                game.setGameMode(WatheGameModes.MURDER);
                game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                time.time = 20 * 60 * 10;
                body.run(this, game);
            } finally {
                time.time = previousTime;
                game.clearRoleMap();
                game.readFromNbt(previousGame, world.getRegistryManager());
                results.readFromNbt(previousResults, world.getRegistryManager());
                state.readFromNbt(previousRound, world.getRegistryManager());
                for (ServerPlayerEntity actor : actors) remove(actor);
            }
        }

        ServerPlayerEntity join(Role role) {
            return join(UUID.randomUUID(), "df-owner-" + actors.size(), role);
        }

        private ServerPlayerEntity join(UUID id, String name, @org.jetbrains.annotations.Nullable Role role) {
            ServerPlayerEntity player = FakePlayer.get(world, new GameProfile(id, name));
            actors.add(player);
            online.put(player.getUuid(), player);
            manager.getPlayerList().add(player);
            player.setPosition(context.getAbsolutePos(new BlockPos(1, 1, 1)).toCenterPos());
            world.onPlayerConnected(player);
            player.changeGameMode(GameMode.ADVENTURE);
            if (role != null) GameWorldComponent.KEY.get(world).addRole(player.getUuid(), role);
            return player;
        }

        void pair(ServerPlayerEntity first, ServerPlayerEntity second) {
            DualFacedPair.KEY.get(first).reset(second.getUuid());
            DualFacedPair.KEY.get(second).reset(first.getUuid());
        }

        /** Leaves the world without a death, like a disconnect whose ESCAPED kill never landed.
         * 不经死亡离开世界，如同断线后 ESCAPED 击杀未能生效。 */
        void leave(ServerPlayerEntity player) {
            online.remove(player.getUuid());
            manager.getPlayerList().remove(player);
            world.removePlayer(player, Entity.RemovalReason.UNLOADED_WITH_PLAYER);
        }

        /** A fresh entity with the same UUID, as a real reconnect creates. / 同一 UUID 的新实体，与真实重连一致。 */
        ServerPlayerEntity rejoin(ServerPlayerEntity player) {
            return join(player.getUuid(), player.getGameProfile().getName() + "-back", null);
        }

        void tickWinCheck() {
            GameWorldComponent game = GameWorldComponent.KEY.get(world);
            game.getGameMode().tickServerGameLoop(world, game);
        }

        private void remove(ServerPlayerEntity actor) {
            online.remove(actor.getUuid());
            manager.getPlayerList().remove(actor);
            if (!actor.isRemoved()) world.removePlayer(actor, Entity.RemovalReason.DISCARDED);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestException(message);
    }
}
