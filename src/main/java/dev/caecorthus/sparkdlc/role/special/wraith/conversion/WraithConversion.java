package dev.caecorthus.sparkdlc.role.special.wraith.conversion;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerLootWorldComponent;
import dev.caecorthus.sparkdlc.round.mapreset.api.RunningMapDividends;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.component.WraithRoundComponent;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianDecoyBodies;
import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendFakeBodies;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithRules;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithSettings;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithState;
import dev.caecorthus.sparkdlc.role.special.wraith.progression.WraithProgression;
import dev.caecorthus.sparkdlc.role.special.wraith.runtime.WraithLifecycle;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaLifecycleService;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.config.datapack.RoomConfig;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.index.WatheEntities;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Owns the complete capture, confirmation, deferred activation, corpse, and round-quota conversion flow.
 * 负责完整的捕获、确认、延迟激活、尸体与本局名额转化流程。
 */
public final class WraithConversion {
    private static final Map<UUID, WraithDeathSnapshot> CAPTURED = new HashMap<>();
    private static final Map<UUID, PendingDeath> PENDING = new HashMap<>();
    private static boolean registered;

    private WraithConversion() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        WraithSwapperFallAttribution.register();
        ServerTickEvents.END_SERVER_TICK.register(WraithConversion::finishActivations);
    }

    /**
     * Captures the pre-mutation snapshot at the GameFunctions HEAD mixin seam.
     * 在 GameFunctions HEAD Mixin seam 捕获修改前快照。
     */
    public static void captureBeforeMutation(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        UUID uuid = victim.getUuid();
        WraithPlayerComponent wraith = WraithPlayerComponent.KEY.get(victim);
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        Role role = game.getRole(victim);
        if (wraith.isActive() || role == null) {
            CAPTURED.remove(uuid);
            return;
        }
        UUID creditedKillerUuid = resolveCreditedKiller(victim, killer, deathReason);
        WraithState.Alignment alignment;
        try {
            alignment = WraithRules.alignmentFor(SparkFactionApi.resolveEffectiveFaction(victim, game));
        } catch (IllegalArgumentException ignored) {
            CAPTURED.remove(uuid);
            return;
        }
        if (!WraithRules.isEligibleDeath(alignment, deathReason, creditedKillerUuid != null)) {
            CAPTURED.remove(uuid);
            return;
        }

        CAPTURED.put(uuid, new WraithDeathSnapshot(
                role.identifier(),
                role.getFaction(),
                WraithProgression.capture(victim),
                SparkTraitsApi.captureWraithTraitSnapshot(victim),
                alignment,
                SparkTraitsApi.hasLastStandTriggeredThisRound(victim.getServerWorld(), uuid),
                creditedKillerUuid,
                (int) victim.getServerWorld().getTime()
        ));
    }

    /** Queues only deaths that reached Wathe's confirmed AFTER seam. */
    public static void afterKill(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        if (dev.doctor4t.wathe.game.GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)) {
            // The provider entry survives canceled BEFORE attempts and is consumed only at confirmed AFTER.
            // 归因会跨过被取消的 BEFORE 尝试，只在确认到达 AFTER 后消费。
            WraithSwapperFallAttribution.consumeResponsibleUuid(victim);
        }
        WraithDeathSnapshot snapshot = CAPTURED.remove(victim.getUuid());
        // A final death (round.revive.FinalDeaths) converts into no Wraith. / 终局死亡不会转化为冤魂。
        if (snapshot != null && !FinalDeaths.isSealed(victim.getUuid())) {
            PENDING.put(victim.getUuid(), new PendingDeath(deathReason, snapshot));
        }
    }

    public static void beginRound(ServerWorld world, int startingPlayerCount) {
        WraithSettings server = WitchWorldComponent.wraithSettingsStore(world.getServer()).getWraithSettings();
        WraithRoundComponent.KEY.get(world).beginRound(startingPlayerCount, new WraithSettings(
                server.chance(), server.minimum(), RunningMapDividends.ghost(world, server.dividend())));
    }

    public static void clearPlayer(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        CAPTURED.remove(uuid);
        PENDING.remove(uuid);
    }

    public static void clearRound(ServerWorld world) {
        CAPTURED.clear();
        PENDING.clear();
        WraithSwapperFallAttribution.clear();
        WraithRoundComponent.KEY.get(world).clearRound();
    }

    private static void finishActivations(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        for (UUID uuid : new ArrayList<>(PENDING.keySet())) {
            PendingDeath pending = PENDING.remove(uuid);
            ServerPlayerEntity victim = server.getPlayerManager().getPlayer(uuid);
            if (pending != null && victim != null) {
                activate(victim, pending.deathReason(), pending.snapshot());
            }
        }
    }

    private static boolean activate(
            ServerPlayerEntity victim,
            Identifier deathReason,
            WraithDeathSnapshot snapshot
    ) {
        // A Last Stand that fired after the death was captured owns this death: no conversion.
        // 在死亡被捕获之后才触发的背水一战接管了这次死亡：不进行转化。
        if (WraithRules.didLastStandTrigger(snapshot.lastStandTriggeredBefore(),
                SparkTraitsApi.hasLastStandTriggeredThisRound(victim.getServerWorld(), victim.getUuid()))) {
            return false;
        }
        WraithPlayerComponent wraith = WraithPlayerComponent.KEY.get(victim);
        WraithRoundComponent round = WraithRoundComponent.KEY.get(victim.getServerWorld());
        if (wraith.isActive()
                || !WraithRules.isEligibleDeath(
                        snapshot.alignment(), deathReason, snapshot.creditedKillerUuid() != null)) {
            return false;
        }
        boolean fellOutOfTrain =
                dev.doctor4t.wathe.game.GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason);
        // A train fall converts only into the victim's own room; checked before the quota, roll, or announcement.
        // 坠车只能在受害者自己的房间转化；在名额、概率与公告之前检查。
        @Nullable RoomConfig.SpawnPoint roomSpawn = fellOutOfTrain ? WraithRoomDestination.resolve(victim) : null;
        if (fellOutOfTrain && roomSpawn == null) {
            return false;
        }
        if (!round.hasCapacity()
                || !WraithRules.passesChance(
                        victim.getRandom().nextDouble(), round.getSettingsSnapshot().chance())
                || !round.tryConsume(victim.getUuid())) {
            return false;
        }

        if (roomSpawn == null) {
            // Wathe leaves no body for a train fall, so a room conversion never spawns one.
            // Wathe 不为坠车留尸体，因此房间转化也绝不生成尸体。
            ensureDeathBody(victim, deathReason, snapshot.deathGameTime(), snapshot.originalRoleId());
        }
        SparkTraitsApi.restoreWraithTraitSnapshot(victim, snapshot.traitSnapshot());
        VendettaLifecycleService.captureCreditedKiller(victim, snapshot.creditedKillerUuid());
        wraith.activate(snapshot.alignment());
        WraithLifecycle.activateConvertedPlayer(victim, snapshot.taskSnapshot());
        if (roomSpawn != null) {
            // Moved within this END_SERVER_TICK, so the next END_WORLD_TICK fall check sees the room, not the drop.
            // 在本次 END_SERVER_TICK 内移动，下一次 END_WORLD_TICK 的坠落检查看到的是房间而非坠落处。
            WraithRoomDestination.placeInRoom(victim, roomSpawn);
        }
        clearPsychoState(victim);
        victim.closeHandledScreen();
        JunkerLootWorldComponent.KEY.get(victim.getServerWorld()).detachWraithLoot(victim);
        victim.getInventory().clear();
        victim.currentScreenHandler.sendContentUpdates();
        return true;
    }

    private static void clearPsychoState(ServerPlayerEntity player) {
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
        if (psycho.getPsychoTicks() > 0) {
            psycho.stopPsycho();
        }
        psycho.sync();
    }

    private static void ensureDeathBody(
            ServerPlayerEntity player,
            Identifier deathReason,
            int deathGameTime,
            Identifier originalRoleId
    ) {
        ServerWorld world = player.getServerWorld();
        PlayerBodyEntity existingBody = world.getEntitiesByType(
                WatheEntities.PLAYER_BODY,
                body -> isDeathBody(body, player.getUuid(), deathGameTime)
        ).stream().findFirst().orElse(null);
        if (existingBody != null) {
            ((WraithBodyRoleAccess) existingBody).sparkdlc$setDeathRole(originalRoleId);
            return;
        }

        PlayerBodyEntity body = WatheEntities.PLAYER_BODY.create(world);
        if (body == null) {
            return;
        }
        body.setPlayerUuid(player.getUuid());
        // setPlayerUuid snapshots the live role, which may have changed during deferred listeners.
        // setPlayerUuid 会快照当前身份，但延迟监听期间该身份可能已经改变。
        ((WraithBodyRoleAccess) body).sparkdlc$setDeathRole(originalRoleId);
        body.setDeathReason(deathReason);
        body.setDeathGameTime(deathGameTime);
        Vec3d spawnPos = player.getPos().add(player.getRotationVector().normalize());
        body.refreshPositionAndAngles(spawnPos.getX(), player.getY(), spawnPos.getZ(), player.getHeadYaw(), 0.0F);
        body.setYaw(player.getHeadYaw());
        body.setHeadYaw(player.getHeadYaw());
        world.spawnEntity(body);
    }

    private static boolean isDeathBody(PlayerBodyEntity body, UUID playerUuid, int deathGameTime) {
        // A Magician decoy or a Fiend feign-death corpse of this player from the same tick is never the real body.
        // 同一刻的该玩家的魔术师诱饵尸体或魔人假死尸体绝不是真尸体。
        return playerUuid.equals(body.getPlayerUuid()) && body.getDeathGameTime() == deathGameTime
                && !MagicianDecoyBodies.isDecoy(body)
                && !FiendFakeBodies.isFake(body)
                // Nor is the fake corpse of a 二阶堂希罗 victim. / 二阶堂希罗受害者的假尸体同样不是真尸体。
                && !FeigningVictims.isFakeBody(body);
    }

    private static @Nullable UUID resolveCreditedKiller(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        UUID victimUuid = victim.getUuid();
        if (killer != null && !victimUuid.equals(killer.getUuid())) {
            return killer.getUuid();
        }
        if (!dev.doctor4t.wathe.game.GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)) {
            return null;
        }
        UUID responsibleUuid = WraithSwapperFallAttribution.peekResponsibleUuid(victim);
        return victimUuid.equals(responsibleUuid) ? null : responsibleUuid;
    }

    private record PendingDeath(Identifier deathReason, WraithDeathSnapshot snapshot) {
    }
}
