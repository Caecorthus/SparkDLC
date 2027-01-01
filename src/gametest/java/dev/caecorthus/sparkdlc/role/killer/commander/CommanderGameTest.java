package dev.caecorthus.sparkdlc.role.killer.commander;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyRules;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyWorldComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.item.m67.M67ShopService;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.tablet.TabletAnonymousAliases;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoleRules;
import dev.caecorthus.sparkdlc.tablet.TabletChannel;
import dev.caecorthus.sparkdlc.tablet.TabletStateService;
import dev.caecorthus.sparkdlc.tablet.TabletWorldComponent;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionFakeKillCooldowns;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CommanderGameTest implements FabricGameTest {
    private static boolean tabletHasNotice(ServerPlayerEntity player, String suffix) throws ReflectiveOperationException {
        var rowsMethod = TabletStateService.class.getDeclaredMethod("chatRows", ServerPlayerEntity.class,
                TabletWorldComponent.class, TabletChannel.class, Set.class);
        rowsMethod.setAccessible(true);
        var rows = (List<?>) rowsMethod.invoke(null, player, TabletWorldComponent.KEY.get(player.getWorld()),
                TabletChannel.KILLER, Set.of());
        return rows.stream().map(TabletSnapshot.ChatRow.class::cast)
                .anyMatch(row -> row.message().contains("message.sparkdlc.commander." + suffix));
    }

    private record WeaponContext(MinecraftServer server, ServerPlayerEntity player,
                                 PacketSender responseSender) implements ServerPlayNetworking.Context {}

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void threatsRewardsAndLastKillerPsycho(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        var wallet = KillerTeamEconomyWorldComponent.KEY.get(world);
        var savedGame = new NbtCompound();
        var savedWallet = new NbtCompound();
        game.writeToNbt(savedGame, world.getRegistryManager());
        wallet.writeToNbt(savedWallet, world.getRegistryManager());
        var clock = world.getServer().getSaveProperties().getMainWorldProperties();
        long start = world.getTime();
        List<ServerPlayerEntity> players = new ArrayList<>();
        Map<UUID, ServerPlayerEntity> online = playerMap(world);
        BlockPos anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            wallet.initializeRound(2);
            var commander = add(world, game, online, players, WatheRoles.getRole(CommanderRole.ID), anchor);
            var ally = add(world, game, online, players, WatheRoles.KILLER, anchor);
            var first = add(world, game, online, players, WatheRoles.CIVILIAN, anchor);
            var second = add(world, game, online, players, WatheRoles.CIVILIAN, anchor);
            var third = add(world, game, online, players, WatheRoles.CIVILIAN, anchor);
            var fourth = add(world, game, online, players, WatheRoles.CIVILIAN, anchor);
            var fifth = add(world, game, online, players, WatheRoles.CIVILIAN, anchor);
            var sixth = add(world, game, online, players, WatheRoles.CIVILIAN, anchor);

            var opening = ShopUtils.getShopEntriesForPlayer(commander);
            // Four Commander rows and the static rope deployer every killer gets. / 四个指挥官条目与所有杀手都有的包芯静力绳放置器。
            test.assertEquals(5, opening.size(), "Commander has five opening shop entries");
            test.assertEquals(StaticRopeRules.SHOP_ENTRY_ID, opening.get(4).id(), "the rope deployer is the fifth row");
            test.assertEquals(200, find(opening, "revolver").price(), "opening revolver price");
            test.assertEquals(50, find(opening, "body_bag").price(), "opening body bag price");
            test.assertFalse(CommanderRole.mark(commander, first), "marks are locked at round start");
            clock.setTime(start + CommanderRole.OPENING_COOLDOWN - 1);
            test.assertFalse(CommanderRole.mark(commander, first), "marks stay locked until the full 50 seconds");
            clock.setTime(start + CommanderRole.OPENING_COOLDOWN);
            test.assertTrue(CommanderRole.mark(commander, first), "first mark");
            test.assertTrue(CommanderRole.mark(commander, second), "second mark");
            test.assertFalse(CommanderRole.mark(commander, first), "a repeated mark does not reorder targets");
            test.assertTrue(CommanderRole.mark(commander, third), "third mark replaces the oldest");
            kill(first, ally);
            int ordinaryTeamIncome = wallet.getBalance();
            test.assertTrue(ordinaryTeamIncome > 0 && ordinaryTeamIncome < 75,
                    "the evicted target yields only the normal kill share");
            test.assertFalse(CommanderRole.mark(commander, second), "the second mark is still present");

            var shield = PlayerPsychoComponent.KEY.get(third);
            shield.setPsychoTicks(100);
            shield.setArmour(1);
            kill(third, ally);
            test.assertFalse(game.isPlayerDead(third.getUuid()), "shield prevents real death");
            test.assertEquals(ordinaryTeamIncome, wallet.getBalance(), "the shielded hit yields no bounty");
            test.assertFalse(CommanderRole.mark(commander, third), "the shielded hit leaves the third mark intact");

            ExactItemCooldowns.setPastModifiers(ally, WatheItems.REVOLVER, 200);
            killWithWeapon(second, ally, WatheItems.KNIFE, 400, world);
            test.assertTrue(game.isPlayerDead(second.getUuid()), "marked player really dies");
            test.assertTrue(tabletHasNotice(commander, "cleared"), "the Commander receives the threat notice");
            test.assertTrue(tabletHasNotice(ally, "cleared"), "the partner receives the threat notice");
            test.assertFalse(tabletHasNotice(fifth, "cleared"), "a civilian receives no killer notice");
            test.assertEquals(ordinaryTeamIncome, wallet.getBalance() - ordinaryTeamIncome - 75,
                    "two living killers produce a 75-coin team bounty in addition to the normal kill share");
            test.assertEquals(200, ExactItemCooldowns.remainingTicks(ally, WatheItems.KNIFE), "kill weapon is halved");
            test.assertEquals(200, ExactItemCooldowns.remainingTicks(ally, WatheItems.REVOLVER), "another weapon is untouched");
            test.assertFalse(CommanderRole.mark(commander, fourth), "a marked death starts the 30-second skill cooldown");

            wallet.clearRoundState();
            killWithWeapon(third, ally, WatheItems.KNIFE, 400, world);
            test.assertEquals(0, wallet.getBalance(), "a disabled wallet receives no bounty");
            test.assertEquals(200, ExactItemCooldowns.remainingTicks(ally, WatheItems.KNIFE), "cooldown reward still applies");

            ExactItemCooldowns.setPastModifiers(commander, WatheItems.REVOLVER, 400);
            int publicPsychoCount = game.getPsychosActive();
            test.assertFalse(PlayerShopComponent.usePsychoMode(commander), "psycho is locked with another killer alive");
            ally.changeGameMode(GameMode.SPECTATOR);
            CommanderRole.tick(world);
            test.assertFalse(CommanderRole.lastKillerUnlocked(commander),
                    "temporary spectator mode without a committed death does not unlock the kit");
            ally.changeGameMode(GameMode.SURVIVAL);
            kill(ally, fifth);
            test.assertTrue(CommanderRole.lastKillerUnlocked(commander), "the last killer immediately unlocks the kit");
            test.assertEquals(280, ExactItemCooldowns.remainingTicks(commander, WatheItems.REVOLVER),
                    "existing revolver cooldown is shortened by 30 percent");
            commander.getItemCooldownManager().set(WatheItems.REVOLVER, 400);
            test.assertEquals(280, ExactItemCooldowns.remainingTicks(commander, WatheItems.REVOLVER),
                    "new revolver cooldowns also get the 30 percent reduction");
            // The cooldown modifier hook sees ordinary writes only; an exact write keeps its length.
            // 冷却修正钩子只处理普通写入；精确写入保持原时长。
            ExactItemCooldowns.setPastModifiers(commander, WatheItems.REVOLVER, 400);
            test.assertEquals(400, ExactItemCooldowns.remainingTicks(commander, WatheItems.REVOLVER),
                    "an exact revolver write is not shortened");
            commander.getItemCooldownManager().set(WatheItems.REVOLVER, 400);
            commander.getItemCooldownManager().set(WatheItems.KNIFE, 400);
            test.assertEquals(400, ExactItemCooldowns.remainingTicks(commander, WatheItems.KNIFE),
                    "outside psycho the knife keeps its cooldown");
            commander.getItemCooldownManager().remove(WatheItems.KNIFE);
            commander.getItemCooldownManager().set(WatheItems.REVOLVER, 400);
            ally.getItemCooldownManager().set(WatheItems.REVOLVER, 400);
            test.assertEquals(400, ExactItemCooldowns.remainingTicks(ally, WatheItems.REVOLVER),
                    "another player's revolver is untouched");

            var unlocked = ShopUtils.getShopEntriesForPlayer(commander);
            test.assertEquals(opening.stream().map(ShopEntry::id).toList(),
                    unlocked.subList(0, opening.size()).stream().map(ShopEntry::id).toList(), "normal shop indices stay stable");
            test.assertEquals(7, unlocked.size(), "only grenade and psycho unlock");
            // The M67 exclusion hook keeps the M67 out although the grenade row is sellable.
            // M67 排除钩子使 M67 不出现，尽管手雷条目可购买。
            test.assertTrue(unlocked.stream().noneMatch(entry -> M67ShopService.ENTRY_ID.equals(entry.id())),
                    "the Commander's shop never appends the M67");
            test.assertEquals(350, find(unlocked, "grenade").price(), "grenade keeps the native price");
            int psychoIndex = unlocked.indexOf(find(unlocked, "psycho_mode"));
            test.assertEquals(350, unlocked.get(psychoIndex).price(), "psycho keeps the native price");
            var shop = PlayerShopComponent.KEY.get(commander);
            shop.initializeShop(unlocked);
            shop.setBalance(1000);
            commander.getInventory().selectedSlot = 2;
            shop.tryBuy(psychoIndex);
            var psycho = PlayerPsychoComponent.KEY.get(commander);
            test.assertEquals(GameConstants.PSYCHO_TIMER, psycho.getPsychoTicks(), "native psycho duration");
            test.assertEquals(1, psycho.getArmour(), "native psycho shield");
            test.assertEquals(publicPsychoCount + 1, game.getPsychosActive(), "native public psycho music path");
            test.assertFalse(commander.getInventory().contains(WatheItems.BAT.getDefaultStack()), "no bat is granted");
            test.assertEquals(2, commander.getInventory().selectedSlot, "selected hotbar slot is preserved");
            commander.getInventory().setStack(0, WatheItems.BAT.getDefaultStack());
            psycho.clientTick();
            test.assertEquals(2, commander.getInventory().selectedSlot, "psycho client tick does not force the bat slot");
            test.assertEquals(0, ExactItemCooldowns.remainingTicks(commander, WatheItems.REVOLVER),
                    "starting psycho refreshes the revolver immediately");

            clock.setTime(start + CommanderRole.OPENING_COOLDOWN + CommanderRole.THREAT_DEATH_COOLDOWN);
            test.assertTrue(CommanderRole.mark(commander, fourth), "skill reopens after 30 seconds");
            fourth.setPosition(commander.getPos().add(0, 0, 2));
            commander.setStackInHand(Hand.MAIN_HAND, WatheItems.KNIFE.getDefaultStack());
            var context = new WeaponContext(world.getServer(), commander, ServerPlayNetworking.getSender(commander));
            new KnifeStabPayload.Receiver().receive(new KnifeStabPayload(fourth.getId()), context);
            DepressionFakeKillCooldowns.flushAll(world.getServer());
            test.assertTrue(game.isPlayerDead(fourth.getUuid()), "the native knife stab commits a marked kill");
            test.assertEquals(50, ExactItemCooldowns.remainingTicks(commander, WatheItems.KNIFE),
                    "threat kill halves the five-second psycho knife cooldown to 2.5 seconds");
            commander.getItemCooldownManager().set(WatheItems.REVOLVER, 400);
            test.assertEquals(100, ExactItemCooldowns.remainingTicks(commander, WatheItems.REVOLVER),
                    "revolver cooldown is five seconds during psycho");
            psycho.stopPsycho();
            test.assertEquals(publicPsychoCount, game.getPsychosActive(), "public psycho counter is released");
            test.assertTrue(commander.getInventory().contains(WatheItems.BAT.getDefaultStack()), "a pre-existing bat survives");

            clock.setTime(world.getTime() + CommanderRole.THREAT_DEATH_COOLDOWN);
            test.assertTrue(CommanderRole.mark(commander, sixth), "a live mark remains before the Commander dies");
            var replacement = add(world, game, online, players, WatheRoles.KILLER, anchor);
            Role undercoverRole = WatheRoles.getRole(UndercoverRoleRules.UNDERCOVER_ID);
            var undercover = add(world, game, online, players, undercoverRole, anchor);
            var survivingUndercover = add(world, game, online, players, undercoverRole, anchor);
            kill(undercover, fifth);
            test.assertTrue(tabletHasNotice(commander, "undercover_dead"), "the Commander learns of the undercover death");
            test.assertFalse(tabletHasNotice(replacement, "undercover_dead"), "ordinary killers see no private intelligence");
            test.assertFalse(tabletHasNotice(survivingUndercover, "undercover_dead"), "the other undercover sees no private intelligence");
            kill(commander, fifth);
            test.assertTrue(tabletHasNotice(replacement, "died"), "the living killer receives the Commander death notice");
            test.assertTrue(tabletHasNotice(survivingUndercover, "died"), "the living undercover receives the Commander death notice");
            test.assertFalse(tabletHasNotice(ally, "died"), "the dead killer does not receive new intelligence");
            test.assertFalse(tabletHasNotice(fifth, "died"), "a civilian receives no Commander death notice");
            wallet.initializeRound(2);
            var replacementShop = PlayerShopComponent.KEY.get(replacement);
            int initialPersonalBalance = replacementShop.getBalance();
            killWithWeapon(sixth, replacement, WatheItems.KNIFE, 400, world);
            int normalShare = KillerTeamEconomyRules.contribution(
                    replacementShop.getBalance() - initialPersonalBalance, 2);
            test.assertEquals(normalShare, wallet.getBalance(), "Commander death immediately clears the remaining marks");
            test.assertEquals(400, ExactItemCooldowns.remainingTicks(replacement, WatheItems.KNIFE),
                    "cleared marks yield no cooldown reward");

            // A Lone Walker rewind revives an unchanged role without firing RoleAssigned.
            // 孤行者回溯时，原身份复活不会触发 RoleAssigned。
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(commander.getUuid());
            commander.changeGameMode(GameMode.ADVENTURE);
            kill(replacement, fifth);
            CommanderRole.tick(world);
            test.assertTrue(ShopUtils.getShopEntriesForPlayer(commander).stream()
                    .anyMatch(entry -> entry.id().equals("psycho_mode")),
                    "a revived last Commander unlocks psycho without opening the threat menu");
        } finally {
            DepressionFakeKillCooldowns.flushAll(world.getServer());
            for (var player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            clock.setTime(start);
            wallet.readFromNbt(savedWallet, world.getRegistryManager());
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
        test.complete();
    }

    /**
     * Review fixes: the Commander marks neither himself nor a teammate; a killer who is alive but offline keeps him
     * from becoming the last killer; psycho caps a cooldown without lengthening a shorter one; the killer tablet
     * channel reads an unlinked Commander as his alias key and never carries a name for anyone else.
     * 审查修复：指挥官既不能标记自己也不能标记队友；存活但离线的杀手使其不会成为最后的杀手；疯魔只为冷却设上限而不延长更短的
     * 冷却；杀手平板频道把未互认的指挥官显示为别名键，且绝不为其他人携带名字。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void marksOnlyOpponentsAndCountsOfflineKillers(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        var savedGame = new NbtCompound();
        game.writeToNbt(savedGame, world.getRegistryManager());
        var clock = world.getServer().getSaveProperties().getMainWorldProperties();
        long start = world.getTime();
        List<ServerPlayerEntity> players = new ArrayList<>();
        Map<UUID, ServerPlayerEntity> online = playerMap(world);
        BlockPos anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
        UUID offlineKiller = UUID.randomUUID();
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            var commander = add(world, game, online, players, WatheRoles.getRole(CommanderRole.ID), anchor);
            var ally = add(world, game, online, players, WatheRoles.KILLER, anchor);
            var civilian = add(world, game, online, players, WatheRoles.CIVILIAN, anchor);
            test.assertFalse(CommanderRole.mark(commander, civilian), "marks are locked at round start");
            clock.setTime(start + CommanderRole.OPENING_COOLDOWN);
            test.assertFalse(CommanderRole.isMarkable(commander, commander, game), "the Commander is not his own threat");
            test.assertFalse(CommanderRole.mark(commander, commander), "self mark is rejected");
            test.assertFalse(CommanderRole.mark(commander, ally), "a living teammate cannot be marked");
            test.assertTrue(CommanderRole.mark(commander, civilian), "a civilian can be marked");

            // A teammate who is alive in the round's record but not online (Wathe keeps a leaver alive).
            // 本局记录中存活但不在线的队友（Wathe 让退出者保持存活）。
            game.addRole(offlineKiller, WatheRoles.KILLER);
            kill(ally, civilian);
            CommanderRole.tick(world);
            test.assertFalse(CommanderRole.lastKillerUnlocked(commander),
                    "an offline living killer keeps the Commander from being the last killer");
            game.markPlayerDead(offlineKiller);
            CommanderRole.tick(world);
            test.assertTrue(CommanderRole.lastKillerUnlocked(commander), "the kit unlocks once that killer is dead");

            // Wathe restores the active roster without rerunning the role assignment or round opening.
            // Wathe 恢复进行中的对局名单时不会重发身份或重跑开局。
            var clear = CommanderRole.class.getDeclaredMethod("clearRound", ServerWorld.class);
            clear.setAccessible(true);
            clear.invoke(null, world);
            CommanderRole.tick(world);
            var entries = ShopUtils.getShopEntriesForPlayer(commander);
            var shop = PlayerShopComponent.KEY.get(commander);
            shop.setBalance(350);
            shop.tryBuy(entries.indexOf(find(entries, "psycho_mode")));
            var psycho = PlayerPsychoComponent.KEY.get(commander);
            test.assertTrue(psycho.getPsychoTicks() > 0, "a restored last Commander can buy psycho before marking");
            psycho.stopPsycho();
            psycho.setPsychoTicks(100);
            test.assertEquals(60, CommanderShop.weaponCooldown(commander, WatheItems.KNIFE, 60),
                    "psycho never lengthens a shorter knife cooldown");
            test.assertEquals(CommanderShop.PSYCHO_WEAPON_COOLDOWN,
                    CommanderShop.weaponCooldown(commander, WatheItems.KNIFE, 400), "psycho caps the knife at five seconds");
            psycho.setPsychoTicks(0);

            test.assertEquals(CommanderRole.NAME_KEY,
                    TabletAnonymousAliases.aliasFor(game, TabletChannel.KILLER, commander.getUuid()),
                    "an unlinked Commander reads as his alias in the killer channel");
            test.assertTrue(TabletAnonymousAliases.aliasFor(game, TabletChannel.POLICE, commander.getUuid()) == null,
                    "no alias outside the killer channel");
            test.assertTrue(TabletAnonymousAliases.aliasFor(game, TabletChannel.KILLER, ally.getUuid()) == null,
                    "another killer stays \"???\"");
            test.assertEquals(CommanderRole.NAME_KEY,
                    new TabletSnapshot.ChatRow(null, CommanderRole.NAME_KEY, "hi").senderName(),
                    "an anonymous chat row keeps an alias key");
            test.assertEquals("", new TabletSnapshot.ChatRow(null, commander.getGameProfile().getName(), "hi").senderName(),
                    "an anonymous chat row never keeps a player name");
            test.assertTrue(TabletSnapshot.PlayerRow.anonymousAlias(CommanderRole.NAME_KEY).isAnonymousAlias(),
                    "the synthetic member row is recognised as an alias row");
        } finally {
            game.getRoles().remove(offlineKiller);
            for (var player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            clock.setTime(start);
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
        test.complete();
    }

    /**
     * Owner ruling 5 (2026-12-03): a threat who bleeds out of a killer's knife wound is the knife's kill, so the
     * Commander's settlement halves the cooldown of the knife that wounded (its item judged when the wound was dealt;
     * the hand holds something else by the time it bleeds out), and no other weapon's.
     * 所有者裁决 5（2026-12-03）：因杀手的刀伤流血而死的威胁算作这把刀的击杀，因此指挥官的结算把造成伤口的那把刀的冷却减半（其物品
     * 在伤口落下时判定；流血致死时手里已拿着别的东西），而不动其他武器。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aThreatWhoBleedsOutHalvesTheWoundingWeapon(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        var wallet = KillerTeamEconomyWorldComponent.KEY.get(world);
        var mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
        boolean modeBefore = mode.isEnabled();
        var savedGame = new NbtCompound();
        var savedWallet = new NbtCompound();
        game.writeToNbt(savedGame, world.getRegistryManager());
        wallet.writeToNbt(savedWallet, world.getRegistryManager());
        var clock = world.getServer().getSaveProperties().getMainWorldProperties();
        long start = world.getTime();
        List<ServerPlayerEntity> players = new ArrayList<>();
        Map<UUID, ServerPlayerEntity> online = playerMap(world);
        BlockPos anchor = test.getAbsolutePos(new BlockPos(1, 12, 1));
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            wallet.initializeRound(2);
            mode.setEnabled(true);
            var commander = add(world, game, online, players, WatheRoles.getRole(CommanderRole.ID), anchor);
            var ally = add(world, game, online, players, WatheRoles.KILLER, anchor);
            var threat = add(world, game, online, players, WatheRoles.CIVILIAN, anchor);
            add(world, game, online, players, WatheRoles.CIVILIAN, anchor);
            test.assertFalse(CommanderRole.mark(commander, threat), "marks are locked at round start");
            clock.setTime(start + CommanderRole.OPENING_COOLDOWN);
            test.assertTrue(CommanderRole.mark(commander, threat), "the threat is marked");

            ally.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.KNIFE));
            BodyHit stab = BodyHit.of(threat, world.getDamageSources().playerAttack(ally), ally,
                    GameConstants.DeathReasons.KNIFE).on(EnumSet.of(BodyPart.CHEST), 7.0F).build();
            test.assertEquals(AttackOutcome.WOUNDED, Attacks.strike(stab,
                    () -> GameFunctions.killPlayer(threat, true, ally, GameConstants.DeathReasons.KNIFE)),
                    "the stab only wounds the threat");
            BodyConditionService.settleWounds();
            BodyConditionComponent condition = BodyConditionComponent.KEY.get(threat);
            test.assertTrue(condition.isBleeding(BodyPart.CHEST), "the threat bleeds from the knife wound");
            ally.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.APPLE));
            ally.getItemCooldownManager().set(WatheItems.KNIFE, 400);
            ally.getItemCooldownManager().set(WatheItems.REVOLVER, 400);

            BodyHealthComponent.KEY.get(threat).setHealth(BodyPart.CHEST, 1);
            int interval = BodyConditionRules.bleedInterval(condition.bleedingTier(BodyPart.CHEST));
            for (int tick = 0; tick < interval && GameFunctions.isPlayerPlayingAndAlive(threat); tick++) {
                BodyConditionService.tick(threat);
            }
            test.assertTrue(game.isPlayerDead(threat.getUuid()), "the threat bled out");
            DepressionFakeKillCooldowns.flushAll(world.getServer());
            test.assertEquals(200, ExactItemCooldowns.remainingTicks(ally, WatheItems.KNIFE),
                    "the knife that wounded is halved by the bleed-out");
            test.assertEquals(400, ExactItemCooldowns.remainingTicks(ally, WatheItems.REVOLVER),
                    "another weapon is untouched");
        } finally {
            for (var player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
                BodyConditionService.reset(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
                UUID uuid = player.getUuid();
                world.getEntitiesByClass(PlayerBodyEntity.class, new Box(player.getPos(), player.getPos()).expand(16.0),
                        corpse -> uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            mode.setEnabled(modeBefore);
            clock.setTime(start);
            wallet.readFromNbt(savedWallet, world.getRegistryManager());
            game.readFromNbt(savedGame, world.getRegistryManager());
        }
        test.complete();
    }

    private static ShopEntry find(List<ShopEntry> entries, String id) {
        return entries.stream().filter(entry -> entry.id().equals(id)).findFirst().orElseThrow();
    }

    private static void kill(ServerPlayerEntity victim, ServerPlayerEntity killer) {
        GameFunctions.killPlayer(victim, false, killer, GameConstants.DeathReasons.KNIFE);
    }

    private static void killWithWeapon(ServerPlayerEntity victim, ServerPlayerEntity killer, Item weapon, int ticks,
                                       ServerWorld world) {
        DepressionFakeKillCooldowns.withWeaponHint(weapon, () -> kill(victim, killer));
        killer.getItemCooldownManager().set(weapon, ticks);
        DepressionFakeKillCooldowns.flushAll(world.getServer());
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> playerMap(ServerWorld world) throws ReflectiveOperationException {
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
    }

    private static ServerPlayerEntity add(ServerWorld world, GameWorldComponent game, Map<UUID, ServerPlayerEntity> online,
                                          List<ServerPlayerEntity> players, Role role, BlockPos anchor) {
        var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "commander-" + players.size()));
        player.setPosition(anchor.east(players.size()).toCenterPos());
        players.add(player);
        player.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(player);
        online.put(player.getUuid(), player);
        game.addRole(player, role);
        return player;
    }
}
