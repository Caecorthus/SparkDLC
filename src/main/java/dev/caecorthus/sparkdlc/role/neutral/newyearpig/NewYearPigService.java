package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.event.ServerRoundStart;
import dev.caecorthus.sparkdlc.item.gun.PistolShotTarget;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.minecraft.block.entity.SkullBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/** One guest per selected murder round, never part of the deal. / 抽中的推理局只有一位访客，不参与发牌。 */
public final class NewYearPigService {
    private static final UUID DESULTORY = UUID.fromString("3e70f8a5-ff32-45fb-9f10-17bae265949e");
    private static final UUID TECHNOBLADE = UUID.fromString("b876ec32-e396-476b-a115-8438d83c67d4");
    private static final Map<ServerWorld, NewYearPigService> ROUNDS = new IdentityHashMap<>();
    private @Nullable CompletableFuture<Optional<GameProfile>> skin;
    private @Nullable NewYearPigPlayer pig;
    private @Nullable NewYearPigGrillEntity grill;

    private NewYearPigService(CompletableFuture<Optional<GameProfile>> skin) {
        this.skin = skin;
    }

    public static void register() {
        SettlementExclusions.registerRole(NewYearPigRules.ROLE_ID);
        PistolShotTarget.registerNpcRole(NewYearPigRules.ROLE_ID);
        SparkTraitsApi.registerRoleExcludedTraits(NewYearPigRules::isNewYearPig, TraitRegistry.values().stream()
                .map(Trait::id).filter(id -> !id.equals(TraitIds.PIG)).collect(Collectors.toSet()));
        NewYearPigLives.register();
        ServerRoundStart.registerAfterDefault(NewYearPigRules.ROLE_ID, NewYearPigService::start);
        ServerTickEvents.END_WORLD_TICK.register(NewYearPigService::tick);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                clear(serverWorld);
            }
        });
        ServerWorldEvents.UNLOAD.register((server, world) -> clear(world));
        // A remote player needs its profile before the spawn packet. Omit UPDATE_LISTED so it never occupies Tab.
        // 远端玩家需要先收到档案再收到生成包。省略 UPDATE_LISTED，不占用 Tab 名单。
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof NewYearPigPlayer guest) {
                viewer.networkHandler.sendPacket(new PlayerListS2CPacket(EnumSet.of(PlayerListS2CPacket.Action.ADD_PLAYER,
                        PlayerListS2CPacket.Action.UPDATE_GAME_MODE), List.of(guest)));
            }
        });
        EntityTrackingEvents.STOP_TRACKING.register((entity, viewer) -> {
            if (entity instanceof NewYearPigPlayer) {
                viewer.networkHandler.sendPacket(new PlayerRemoveS2CPacket(List.of(entity.getUuid())));
            }
        });
    }

    private static void start(ServerWorld world, GameWorldComponent game) {
        clear(world);
        if (game.getGameMode() instanceof MurderGameMode
                && NewYearPigRules.spawns(LocalDate.now(NewYearPigRules.ZONE), world.random.nextInt(100))) {
            invite(world, profile(DESULTORY).thenCompose(first -> first.isPresent()
                    ? CompletableFuture.completedFuture(first) : profile(TECHNOBLADE)));
        }
    }

    static void invite(ServerWorld world, CompletableFuture<Optional<GameProfile>> skin) {
        ROUNDS.put(world, new NewYearPigService(skin));
    }

    // Don't time out vanilla's shared profile future itself. / 超时仅限本次查询，不能让原版共享的档案请求也超时。
    private static CompletableFuture<Optional<GameProfile>> profile(UUID id) {
        return SkullBlockEntity.fetchProfileByUuid(id)
                .thenApply(result -> result.filter(profile -> profile.getProperties().containsKey("textures")))
                .completeOnTimeout(Optional.empty(), 3, TimeUnit.SECONDS).exceptionally(error -> Optional.empty());
    }

    static void tick(ServerWorld world) {
        NewYearPigService round = ROUNDS.get(world);
        if (round == null) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!game.isRunning()) {
            clear(world);
        } else if (round.pig != null) {
            if (game.isPlayerDead(round.pig.getUuid())) {
                round.removePlayer(world);
            }
        } else if (round.skin != null && round.skin.isDone()
                && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
            List<ServerPlayerEntity> players = world.getPlayers(GameFunctions::isPlayerPlayingAndAlive);
            if (!players.isEmpty()) {
                ServerPlayerEntity host = players.get(world.random.nextInt(players.size()));
                round.spawn(host, round.skin.join().orElse(host.getGameProfile()));
                round.skin = null;
            }
        }
    }

    private void spawn(ServerPlayerEntity host, GameProfile texture) {
        ServerWorld world = host.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        // Borrow only the skin, not the account's identity, permissions or saved data.
        // 只借用皮肤，不继承账号身份、权限和存档。
        GameProfile guest = new GameProfile(UUID.randomUUID(), "年猪");
        guest.getProperties().putAll("textures", texture.getProperties().get("textures"));
        pig = new NewYearPigPlayer(world, guest);
        pig.refreshPositionAndAngles(host.getX(), host.getY(), host.getZ(), host.getYaw(), 0.0F);
        pig.changeGameMode(GameMode.ADVENTURE);
        world.onPlayerConnected(pig);
        game.addRole(pig, SparkDlcRoles.newYearPig());
        SparkTraitsApi.grantActiveTraitForRuntime(pig, TraitIds.PIG);
        pig.prepare();
        game.sync();
    }

    static void died(NewYearPigPlayer pig) {
        ServerWorld world = pig.getServerWorld();
        NewYearPigService round = ROUNDS.get(world);
        if (round != null && round.pig == pig && round.grill == null) {
            for (PlayerBodyEntity body : world.getEntitiesByClass(PlayerBodyEntity.class, pig.getBoundingBox().expand(2.0D),
                    body -> pig.getUuid().equals(body.getPlayerUuid()))) {
                body.discard();
            }
            round.grill = NewYearPigGrillEntity.spawn(pig);
        }
    }

    static void clear(ServerWorld world) {
        NewYearPigService round = ROUNDS.remove(world);
        if (round != null) {
            round.removePlayer(world);
            if (round.grill != null) {
                round.grill.discard();
            }
        }
    }

    private void removePlayer(ServerWorld world) {
        if (pig != null) {
            world.removePlayer(pig, Entity.RemovalReason.DISCARDED);
            pig = null;
        }
    }
}
