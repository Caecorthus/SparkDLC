package dev.caecorthus.sparkdlc.role.killer.bomber;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyWorldComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKind;
import dev.caecorthus.sparkdlc.health.condition.BodyWoundKinds;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.BearRicochetRules;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardProtectionRules;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMurderProtection;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetDeathCauseGroup;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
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
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.ModItems;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.bomber.BomberPlayerComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Bomber sidegrade (owner 2026-12-14, 炸弹客平调), in a faked classic round: the timed bomb's 20 s item cooldown
 * after each use (whoever made it), the 75 coins for an attachment, the 100 in all for a timed-bomb kill, and the
 * drone's own death reason with its 25-coin bonus.
 * 炸弹客平调（所有者 2026-12-14），在伪造的原模式对局中：定时炸弹每次使用后的 20 秒物品冷却（不问使用者）、安装炸弹的 75 金币、
 * 定时炸弹击杀一共 100 金币，以及无人机自有的死因与 25 金币奖励。
 */
public final class BomberSidegradeGameTest implements FabricGameTest {
    private static final int COOLDOWN = BomberRules.TIMED_BOMB_USE_COOLDOWN_TICKS;

    /**
     * A plant cools the bomb down 20 s and pays the Bomber 75 for a victim of another faction, once: a second plant
     * during the cooldown does nothing, a teammate pays nothing, a player who already carries a bomb takes none (and
     * the refused use sets no cooldown), and a trap that attaches a bomb pays like a plant.
     * 一次放置让炸弹冷却 20 秒，并为其他阵营的受害者付给炸弹客 75，只付一次：冷却中的第二次放置无效，队友不付钱，已带着炸弹的人
     * 装不上（被拒绝的使用也不设冷却），陷阱把炸弹装到人身上与放置一样付钱。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlantCoolsTheBombAndPaysOnceForAnEnemy(TestContext test) throws ReflectiveOperationException {
        Stage stage = new Stage(test);
        try {
            ServerPlayerEntity bomber = stage.add(Noellesroles.BOMBER);
            ServerPlayerEntity ally = stage.add(WatheRoles.KILLER);
            ServerPlayerEntity first = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity second = stage.add(WatheRoles.CIVILIAN);
            stage.add(WatheRoles.CIVILIAN);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(bomber);
            shop.setBalance(0);
            ItemStack bombs = stage.arm(bomber, 4);

            check(bombs.useOnEntity(bomber, first, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(first).hasBomb(), "the Bomber plants a bomb");
            check(ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB) == COOLDOWN,
                    "the plant cools the bomb down 20 s: " + ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB));
            check(shop.getBalance() == BomberRules.BOMB_ATTACHED_REWARD, "an enemy carrying the bomb pays 75: "
                    + shop.getBalance());
            check(bombs.getCount() == 3, "the plant spends one bomb");

            ActionResult cooling = bombs.useOnEntity(bomber, second, Hand.MAIN_HAND);
            check(!cooling.isAccepted() && !BomberPlayerComponent.KEY.get(second).hasBomb() && bombs.getCount() == 3
                    && shop.getBalance() == BomberRules.BOMB_ATTACHED_REWARD, "nothing is planted while cooling");

            bomber.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            check(bombs.useOnEntity(bomber, ally, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(ally).hasBomb(), "the Bomber plants on a teammate");
            check(ExactItemCooldowns.remainingTicks(bomber, ModItems.TIMED_BOMB) == COOLDOWN,
                    "a plant on a teammate is a use too");
            check(shop.getBalance() == BomberRules.BOMB_ATTACHED_REWARD, "a teammate carrying the bomb pays nothing: "
                    + shop.getBalance());

            bomber.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            check(!bombs.useOnEntity(bomber, first, Hand.MAIN_HAND).isAccepted() && bombs.getCount() == 2
                    && !bomber.getItemCooldownManager().isCoolingDown(ModItems.TIMED_BOMB)
                    && shop.getBalance() == BomberRules.BOMB_ATTACHED_REWARD,
                    "a carrier takes no second bomb, and the refused use costs nothing");

            check(BomberTrapService.tryAttachTimedBomb(second, bomber.getUuid())
                    && shop.getBalance() == 2 * BomberRules.BOMB_ATTACHED_REWARD, "a trap attaching the bomb pays 75");
            check(!BomberTrapService.tryAttachTimedBomb(second, bomber.getUuid())
                    && shop.getBalance() == 2 * BomberRules.BOMB_ATTACHED_REWARD, "a carrier triggers no second trap");
        } finally {
            stage.close();
        }
        test.complete();
    }

    /**
     * The cooldown belongs to the item: a Coroner in the Bomber's disguise (a player of another role) who plants the
     * bomb gets the same 20 s, and no attachment coins (the bounty stays with the real Bomber). Passing a beeping bomb
     * on is no use: the passer gets no 20 s cooldown, the receiver NoellesRoles' 3 s, and nobody is paid.
     * 冷却属于物品：扮成炸弹客的验尸官（其他职业的玩家）放置炸弹同样冷却 20 秒，且拿不到安装金币（赏金留给真正的炸弹客）。传出滴滴响的
     * 炸弹不算使用：传出者没有 20 秒冷却，接手者是 NoellesRoles 的 3 秒，谁也不付钱。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anotherRoleUsingTheBombGetsTheCooldown(TestContext test) throws ReflectiveOperationException {
        Stage stage = new Stage(test);
        try {
            ServerPlayerEntity coroner = stage.add(Noellesroles.CORONER);
            ServerPlayerEntity carrier = stage.add(WatheRoles.KILLER);
            ServerPlayerEntity receiver = stage.add(WatheRoles.CIVILIAN);
            stage.add(WatheRoles.CIVILIAN);
            CoronerPlayerComponent.KEY.get(coroner).setActiveDisguise(UUID.randomUUID(),
                    new CoronerPlayerComponent.BodySnapshot(Identifier.of("noellesroles", "bomber")));
            check(CoronerService.hasBomberDisguise(coroner), "the Coroner wears the Bomber's disguise");
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(coroner);
            shop.setBalance(0);
            ItemStack bombs = stage.arm(coroner, 2);

            check(bombs.useOnEntity(coroner, carrier, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(carrier).hasBomb(), "the disguised Coroner plants a bomb");
            check(ExactItemCooldowns.remainingTicks(coroner, ModItems.TIMED_BOMB) == COOLDOWN,
                    "a non-Bomber's plant cools the bomb down 20 s too: "
                            + ExactItemCooldowns.remainingTicks(coroner, ModItems.TIMED_BOMB));
            check(shop.getBalance() == 0, "the disguise earns no attachment coins: " + shop.getBalance());

            // The bomb starts beeping and lands in the carrier's inventory with NoellesRoles' 3 s pass cooldown.
            // 炸弹开始滴滴响并以 NoellesRoles 的 3 秒传递冷却出现在携带者背包里。
            BomberPlayerComponent carried = BomberPlayerComponent.KEY.get(carrier);
            for (int tick = 0; tick <= BomberPlayerComponent.BOMB_DELAY_TICKS && !carried.isBeeping(); tick++) {
                carried.serverTick();
            }
            check(carried.isBeeping(), "the bomb beeps");
            carrier.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            ItemStack beeping = new ItemStack(ModItems.TIMED_BOMB);
            check(beeping.useOnEntity(carrier, receiver, Hand.MAIN_HAND).isAccepted()
                    && BomberPlayerComponent.KEY.get(receiver).hasBomb() && !carried.hasBomb(), "the carrier passes it");
            check(!carrier.getItemCooldownManager().isCoolingDown(ModItems.TIMED_BOMB),
                    "a pass gives the passer no cooldown");
            check(ExactItemCooldowns.remainingTicks(receiver, ModItems.TIMED_BOMB)
                    == BomberPlayerComponent.TRANSFER_COOLDOWN_TICKS, "the receiver keeps NoellesRoles' 3 s: "
                    + ExactItemCooldowns.remainingTicks(receiver, ModItems.TIMED_BOMB));
            check(shop.getBalance() == 0, "a pass pays nobody");
        } finally {
            stage.close();
        }
        test.complete();
    }

    /**
     * A timed-bomb kill pays the Bomber 100 in all (Wathe's kill money; NoellesRoles' +50 is gone), the same 100 a
     * bomb-reason kill pays without a bomb attached; a drone explosion pays the Bomber 100 + 25, and a Wathe killer
     * who is no Bomber 100.
     * 定时炸弹击杀一共付给炸弹客 100（Wathe 的击杀奖金；NoellesRoles 的 +50 已去掉），与没有装炸弹的炸弹死因击杀一样是 100；
     * 无人机爆炸付给炸弹客 100 + 25，付给不是炸弹客的 Wathe 杀手 100。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTimedBombKillPaysOneHundredAndADroneKillOneHundredTwentyFive(TestContext test)
            throws ReflectiveOperationException {
        Stage stage = new Stage(test);
        try {
            ServerPlayerEntity bomber = stage.add(Noellesroles.BOMBER);
            ServerPlayerEntity killer = stage.add(WatheRoles.KILLER);
            ServerPlayerEntity bombed = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity byReason = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity byDrone = stage.add(WatheRoles.CIVILIAN);
            ServerPlayerEntity byOtherDrone = stage.add(WatheRoles.CIVILIAN);
            for (int spare = 0; spare < 3; spare++) {
                stage.add(WatheRoles.CIVILIAN);
            }
            PlayerShopComponent bomberShop = PlayerShopComponent.KEY.get(bomber);
            PlayerShopComponent killerShop = PlayerShopComponent.KEY.get(killer);
            ItemStack bombs = stage.arm(bomber, 1);

            check(bombs.useOnEntity(bomber, bombed, Hand.MAIN_HAND).isAccepted(), "the Bomber plants a bomb");
            int before = bomberShop.getBalance();
            BomberPlayerComponent carried = BomberPlayerComponent.KEY.get(bombed);
            int fuse = BomberPlayerComponent.BOMB_DELAY_TICKS + BomberPlayerComponent.BEEP_DURATION_TICKS + 5;
            for (int tick = 0; tick < fuse && !stage.game.isPlayerDead(bombed.getUuid()); tick++) {
                carried.serverTick();
            }
            check(stage.game.isPlayerDead(bombed.getUuid()), "the timed bomb kills its carrier");
            check(bomberShop.getBalance() - before == GameConstants.MONEY_PER_KILL,
                    "a timed-bomb kill pays the Bomber 100 in all: " + (bomberShop.getBalance() - before));

            before = bomberShop.getBalance();
            GameFunctions.killPlayer(byReason, true, bomber, Noellesroles.DEATH_REASON_BOMB);
            check(stage.game.isPlayerDead(byReason.getUuid())
                            && bomberShop.getBalance() - before == GameConstants.MONEY_PER_KILL,
                    "a bomb-reason kill pays 100: " + (bomberShop.getBalance() - before));

            before = bomberShop.getBalance();
            GameFunctions.killPlayer(byDrone, true, bomber, SparkDlcDeathReasons.DRONE_EXPLOSION);
            check(stage.game.isPlayerDead(byDrone.getUuid()), "the drone explosion kills");
            check(bomberShop.getBalance() - before == GameConstants.MONEY_PER_KILL + BomberRules.DRONE_KILL_BONUS,
                    "a drone kill pays the Bomber 125: " + (bomberShop.getBalance() - before));

            int killerBefore = killerShop.getBalance();
            GameFunctions.killPlayer(byOtherDrone, true, killer, SparkDlcDeathReasons.DRONE_EXPLOSION);
            check(killerShop.getBalance() - killerBefore == GameConstants.MONEY_PER_KILL,
                    "a drone kill pays a killer who is no Bomber only the kill money: "
                            + (killerShop.getBalance() - killerBefore));
        } finally {
            stage.close();
        }
        test.complete();
    }

    /**
     * The drone's own reason keeps every place the timed bomb's reason gave it before 2026-12-14.
     * 无人机的自有死因保留了 2026-12-14 之前定时炸弹死因给它的每一个位置。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDroneReasonKeepsTheBombReasonsPlaces(TestContext test) {
        Identifier drone = SparkDlcDeathReasons.DRONE_EXPLOSION;
        Identifier bomb = Noellesroles.DEATH_REASON_BOMB;
        check(ProphetDeathCauseGroup.classify(drone) == ProphetDeathCauseGroup.EXPLOSION
                && ProphetDeathCauseGroup.classify(bomb) == ProphetDeathCauseGroup.EXPLOSION, "Prophet: explosion");
        check(BodyWoundKinds.kindOf(drone) == BodyWoundKind.BLAST && BodyWoundKinds.kindOf(bomb) == BodyWoundKind.BLAST,
                "wound kind: blast");
        check(BodyguardProtectionRules.forReason(drone, true).equals(BodyguardProtectionRules.forReason(bomb, true))
                        && BodyguardProtectionRules.forReason(drone, true).shieldBlocks()
                        && !BodyguardProtectionRules.forReason(drone, false).shieldBlocks(),
                "the Bodyguard's shield faces the drone blast as before");
        check(BearRicochetRules.RANGED_REASONS.contains(drone) && BearRicochetRules.BLAST_REASONS.contains(drone),
                "Rys-T: ranged blast");
        check(DecreeMurderProtection.isDelayed(drone) && DecreeMurderProtection.isDelayed(bomb),
                "the Decree Mage's murder rule lets both pass as before");
        test.complete();
    }

    /**
     * A faked ACTIVE classic round of fake players inside the test structure; {@link #close} puts everything back.
     * 测试结构内由假玩家组成的伪造进行中原模式对局；{@link #close} 恢复一切。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        private final KillerTeamEconomyWorldComponent wallet;
        private final HealthModeComponent mode;
        private final boolean modeBefore;
        private final NbtCompound savedGame = new NbtCompound();
        private final NbtCompound savedWallet = new NbtCompound();
        private final Map<UUID, ServerPlayerEntity> online;
        private final BlockPos anchor;
        private final List<ServerPlayerEntity> players = new ArrayList<>();

        Stage(TestContext test) throws ReflectiveOperationException {
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            wallet = KillerTeamEconomyWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            modeBefore = mode.isEnabled();
            game.writeToNbt(savedGame, world.getRegistryManager());
            wallet.writeToNbt(savedWallet, world.getRegistryManager());
            online = playerMap(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            mode.setEnabled(false);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity add(Role role) {
            var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "bomber-test-" + players.size()));
            player.setPosition(anchor.east(players.size() % 3).south(players.size() / 3).toCenterPos());
            players.add(player);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            online.put(player.getUuid(), player);
            game.addRole(player, role);
            return player;
        }

        /** {@code count} timed bombs in the main hand, ready to use. / 主手 {@code count} 颗可立即使用的定时炸弹。 */
        ItemStack arm(ServerPlayerEntity player, int count) {
            ItemStack bombs = new ItemStack(ModItems.TIMED_BOMB, count);
            player.setStackInHand(Hand.MAIN_HAND, bombs);
            player.getItemCooldownManager().remove(ModItems.TIMED_BOMB);
            return bombs;
        }

        void close() {
            for (var player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
                UUID uuid = player.getUuid();
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            mode.setEnabled(modeBefore);
            wallet.readFromNbt(savedWallet, world.getRegistryManager());
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> playerMap(ServerWorld world) throws ReflectiveOperationException {
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
