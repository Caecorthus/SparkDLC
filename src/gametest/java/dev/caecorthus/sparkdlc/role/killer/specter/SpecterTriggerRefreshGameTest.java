package dev.caecorthus.sparkdlc.role.killer.specter;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;

/**
 * Owner 2026-12-14: the Ghost Trigger costs 75, and a trigger that fires sets its placer's skill one (mark / shriek)
 * ready, never the Otherworld; a running mark is kept, and stepping on one's own trigger refreshes too but never
 * marks oneself.
 * 所有者 2026-12-14：鬼魂触发器 75 金币；触发器被踩中时放置者的技能一（标记/尖啸）立即就绪，里世界不刷新；进行中的标记
 * 保持不变；踩中自己的触发器同样刷新，但绝不标记自己。
 */
public final class SpecterTriggerRefreshGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void triggerCostsSeventyFiveAndRefreshesTheShriek(TestContext test) throws ReflectiveOperationException {
        ServerWorld world = test.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        NbtCompound oldGame = new NbtCompound();
        game.writeToNbt(oldGame, world.getRegistryManager());
        Map<UUID, ServerPlayerEntity> online = onlinePlayers(world);
        List<ServerPlayerEntity> players = new ArrayList<>();
        BlockPos anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            ServerPlayerEntity specter = add(world, game, online, players, SparkDlcRoles.specter(), anchor);
            ServerPlayerEntity victim = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(1, 0, 0));
            ServerPlayerEntity other = add(world, game, online, players, WatheRoles.CIVILIAN, anchor.add(0, 0, 1));

            ShopEntry trigger = ShopUtils.getShopEntriesForPlayer(specter).stream()
                    .filter(entry -> SpecterShopService.ENTRY_ID.equals(entry.id()))
                    .findFirst()
                    .orElse(null);
            test.assertTrue(trigger != null, "the Specter's shop sells the Ghost Trigger");
            test.assertEquals(75, trigger.price(), "the Ghost Trigger costs 75 coins");

            SpecterPlayerComponent skill = SpecterPlayerComponent.KEY.get(specter);
            SpecterSecondSkillComponent otherworld = SpecterSecondSkillComponent.KEY.get(specter);
            skill.setCooldownTicks(SpecterRules.SHRIEK_COOLDOWN_TICKS);
            otherworld.setForcedCooldownRemainingTicks(SpecterRules.SECOND_SKILL_COOLDOWN_TICKS);
            int otherworldBefore = otherworld.forcedCooldownRemainingTicks();

            SpecterTriggerService.applyTrigger(victim, specter.getUuid(), false);
            test.assertEquals(0, skill.getCooldownTicks(), "a fired trigger sets the placer's shriek ready");
            test.assertEquals(otherworldBefore, otherworld.forcedCooldownRemainingTicks(),
                    "the Otherworld keeps its cooldown");
            test.assertTrue(skill.isMarked(victim.getUuid()), "the refreshed skill marks the victim at once");

            // Stepping on one's own trigger refreshes too, but never marks oneself. / 踩中自己的触发器同样刷新，但不标记自己。
            skill.clearMark();
            skill.setCooldownTicks(SpecterRules.SHRIEK_COOLDOWN_TICKS);
            SpecterTriggerService.applyTrigger(specter, specter.getUuid(), false);
            test.assertEquals(0, skill.getCooldownTicks(), "the Specter's own step refreshes the shriek");
            test.assertFalse(skill.hasActiveMark(), "the Specter's own step marks nobody");

            // A running mark is kept: nothing to refresh, and the victim is not marked over it.
            // 进行中的标记保持不变：没有可刷新的冷却，踩中者也不会覆盖它。
            skill.setCooldownTicks(0);
            skill.mark(other.getUuid());
            SpecterTriggerService.applyTrigger(victim, specter.getUuid(), false);
            test.assertTrue(skill.isMarked(other.getUuid()), "a running mark stays on its target");
            test.assertEquals(0, skill.getCooldownTicks(), "a running mark has no cooldown");
        } finally {
            for (ServerPlayerEntity player : players) {
                online.remove(player.getUuid());
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.readFromNbt(oldGame, world.getRegistryManager());
        }
        test.complete();
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) throws ReflectiveOperationException {
        var field = PlayerManager.class.getDeclaredField("playerMap");
        field.setAccessible(true);
        return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
    }

    private static ServerPlayerEntity add(ServerWorld world, GameWorldComponent game,
                                          Map<UUID, ServerPlayerEntity> online, List<ServerPlayerEntity> players,
                                          Role role, BlockPos position) {
        var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "trigger-test-" + players.size()));
        players.add(player);
        player.setPosition(position.toCenterPos());
        player.changeGameMode(GameMode.SURVIVAL);
        world.onPlayerConnected(player);
        online.put(player.getUuid(), player);
        game.addRole(player, role);
        return player;
    }
}
