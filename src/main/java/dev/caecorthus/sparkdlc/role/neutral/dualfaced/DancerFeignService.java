package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.event.InteractionLockGuards;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.util.GroundAnchor;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.compat.TrainVoicePlugin;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.ServerTask;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DancerFeignService {
    private static final String BODY_TAG = "sparkdlc.lone_dancer_body";
    // Voice chat also reads this map. / 语音线程也会查询此表。
    private static final Map<UUID, Feign> VICTIMS = new ConcurrentHashMap<>();
    private static final Set<UUID> EXECUTING = new HashSet<>();
    private static boolean registered;

    private record Feign(UUID dancer, UUID victim, ServerWorld world, UUID body, Vec3d anchor,
                         float yaw, float pitch, GameMode previousMode, Identifier reason) {}

    private DancerFeignService() {}

    static void register() {
        if (registered) return;
        registered = true;
        InteractionLockGuards.register(SparkDLC.id("lone_dancer_feign"), DancerFeignService::isFeigned,
                InteractionLockGuards.BareHandBlockUse.REFUSED);
        ServerTickEvents.END_WORLD_TICK.register(DancerFeignService::tick);
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (!isExecuting(victim)) {
                restoreVictimsOf(victim);
                release(victim, false);
            }
        });
        ResetPlayer.EVENT.register(player -> {
            release(player, false);
            restoreVictimsOf(player);
        });
        ServerDisconnectCleanup.register((player, server) -> {
            release(player, true);
            restoreVictimsOf(player);
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) clearWorld(serverWorld);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerWorld world : server.getWorlds()) clearWorld(world);
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (isFakeBody(entity) && entity instanceof PlayerBodyEntity body) {
                Feign feign = body.getPlayerUuid() == null ? null : VICTIMS.get(body.getPlayerUuid());
                if (feign == null || !feign.body().equals(body.getUuid())) {
                    // An unloaded prop may outlive its round. / 卸载区块内的假尸可能在对局结束后才重新出现。
                    world.getServer().send(new ServerTask(world.getServer().getTicks(), body::discard));
                }
            }
        });
    }

    public static boolean isFeigned(@Nullable PlayerEntity player) {
        return player instanceof ServerPlayerEntity && isFeigned(player.getUuid());
    }

    public static boolean isFeigned(@Nullable UUID id) {
        return id != null && VICTIMS.containsKey(id);
    }

    /**
     * Wathe's per-task sanity drain constant for {@code player}: zero while a Dancer's feign holds them, untouched
     * otherwise (owner 2026-12-16 "因独舞者陷入假死的玩家假死期间不会再掉san"). Only this service's own victims; the feigns
     * of Hiro, the Fiend, Charon and the Jester are other mechanics and keep their drain. Both sides: the server asks
     * the feign table, a client the bit {@link DualFacedRound} syncs about its own player, so the victim's drain
     * prediction agrees. Tasks are still dealt during the feign, and every direct {@code setMood} source is untouched.
     * 玩家的 Wathe 单任务理智消耗常量：被独舞者假死期间为零，否则不变（所有者 2026-12-16
     * “因独舞者陷入假死的玩家假死期间不会再掉san”）。只针对本服务自己的受害者；希罗、魔人、卡戎与小丑的假死是别的机制，照常消耗。
     * 双端：服务端查假死表，客户端查 {@link DualFacedRound} 同步的本人标记，使受害者的消耗预测一致。假死期间仍会发放任务，
     * 其他直接调用 {@code setMood} 的来源均不受影响。
     */
    public static float moodDrain(PlayerEntity player, float drain) {
        World world = player.getWorld();
        boolean feigned = world.isClient ? DualFacedRound.KEY.get(world).clientDancerFeigned(player)
                : isFeigned(player.getUuid());
        return feigned ? 0.0F : drain;
    }

    public static boolean isExecuting(@Nullable ServerPlayerEntity player) {
        return player != null && EXECUTING.contains(player.getUuid());
    }

    public static boolean isFakeBody(@Nullable Entity entity) {
        return entity != null && !entity.getWorld().isClient() && entity.getCommandTags().contains(BODY_TAG);
    }

    public static boolean vetoesCamera(ServerPlayerEntity victim, @Nullable Entity camera) {
        Feign feign = VICTIMS.get(victim.getUuid());
        return feign != null && camera != null && camera != victim && !feign.body().equals(camera.getUuid());
    }

    static boolean heldBy(UUID victim, UUID dancer) {
        Feign feign = VICTIMS.get(victim);
        return feign != null && dancer.equals(feign.dancer());
    }

    /** Called only at the Wathe death commit, after the attack has passed all shields.
     * 只在攻击穿过护盾且即将提交真死时调用。 */
    public static boolean tryFeign(ServerPlayerEntity dancer, ServerPlayerEntity victim, @Nullable Identifier reason) {
        ServerWorld world = dancer.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (victim == dancer || world != victim.getWorld() || game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !DualFacedRoles.is(game.getRole(dancer), DualFacedRoles.DANCER)
                || !GameFunctions.isPlayerPlayingAndAlive(dancer) || !GameFunctions.isPlayerPlayingAndAlive(victim)
                || isFeigned(dancer) || isFeigned(victim) || isExecuting(victim) || victim.isSpectator()) {
            return false;
        }
        Identifier cause = reason == null ? GameConstants.DeathReasons.GENERIC : reason;
        PlayerBodyEntity body = spawnBody(victim, cause);
        if (body == null) return false;
        body.addCommandTag(BODY_TAG);
        Vec3d anchor = GroundAnchor.of(world, victim, 3.0);
        Feign feign = new Feign(dancer.getUuid(), victim.getUuid(), world, body.getUuid(), anchor,
                victim.getYaw(), victim.getPitch(), victim.interactionManager.getGameMode(), cause);
        VICTIMS.put(victim.getUuid(), feign);
        DualFacedRound.KEY.sync(world);
        victim.stopRiding();
        if (victim.isSleeping()) victim.wakeUp();
        victim.clearActiveItem();
        // A later execution uses Wathe's own death drops. / 终幕处决时另走 Wathe 的真死掉落规则。
        if (FactionIds.CIVILIAN.equals(SparkFactionApi.resolveEffectiveFaction(victim, game))) {
            dropGuns(victim);
        }
        victim.closeHandledScreen();
        victim.changeGameMode(GameMode.SPECTATOR);
        victim.setCameraEntity(body);
        victim.setVelocity(Vec3d.ZERO);
        // Only the Dancer blade's attack reaches here with the knife as its weapon (DualFacedWeapons.dancerAttack), so a
        // feign it caused reloads one spent Dancer gun; the gun's own shot at a valid target already reloads it. Judged
        // by the death cause's weapon, so the bleed-out of a blade wound (DancerDeathCommitMixin) reloads too.
        // 只有独舞之刃的攻击会以小刀为武器到达这里（DualFacedWeapons.dancerAttack），因此由它造成的假死会为一把已打空的独舞手枪
        // 补弹；手枪自身对有效目标开枪时已经补弹。按死因的武器判定，因此刀伤的流血致死（DancerDeathCommitMixin）同样补弹。
        if (GameConstants.DeathReasons.KNIFE.equals(DeathCause.of(victim, cause).weapon())) {
            DualFacedWeapons.reloadDancerGun(dancer);
        }
        DualFacedDancer.tryFinish(dancer);
        return true;
    }

    private static @Nullable PlayerBodyEntity spawnBody(ServerPlayerEntity victim, Identifier reason) {
        ServerWorld world = victim.getServerWorld();
        PlayerBodyEntity body = WatheEntities.PLAYER_BODY.create(world);
        if (body == null) return null;
        body.setPlayerUuid(victim.getUuid());
        body.setDeathReason(reason);
        body.setDeathGameTime(world.getTime());
        Vec3d pos = victim.getPos().add(victim.getRotationVector().normalize());
        body.refreshPositionAndAngles(pos.x, victim.getY(), pos.z, victim.getHeadYaw(), 0.0F);
        body.setHeadYaw(victim.getHeadYaw());
        if (!world.spawnEntity(body)) return null;
        Role role = GameWorldComponent.KEY.get(world).getRole(victim);
        if (role != null) CoronerService.recordBodyRole(body, role.identifier());
        return body;
    }

    private static void dropGuns(ServerPlayerEntity victim) {
        var inventory = victim.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.getStack(i).isIn(WatheItemTags.GUNS)) {
                victim.dropItem(inventory.removeStack(i), true, false);
            }
        }
        ItemStack cursor = victim.currentScreenHandler.getCursorStack();
        if (cursor.isIn(WatheItemTags.GUNS)) {
            victim.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            victim.dropItem(cursor, true, false);
        }
        inventory.markDirty();
        victim.currentScreenHandler.sendContentUpdates();
    }

    private static void tick(ServerWorld world) {
        if (VICTIMS.isEmpty()) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        for (Feign feign : List.copyOf(VICTIMS.values())) {
            if (feign.world() != world) continue;
            ServerPlayerEntity victim = world.getServer().getPlayerManager().getPlayer(feign.victim());
            ServerPlayerEntity dancer = world.getServer().getPlayerManager().getPlayer(feign.dancer());
            if (victim == null) {
                forget(feign);
            } else if (dancer == null || dancer.getWorld() != world || game.isPlayerDead(feign.dancer())
                    || !DualFacedRoles.is(game.getRole(dancer), DualFacedRoles.DANCER)
                    || game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || game.isPlayerDead(feign.victim())) {
                release(victim, !game.isPlayerDead(feign.victim()));
            } else {
                Entity body = world.getEntity(feign.body());
                if (!victim.isSpectator()) victim.changeGameMode(GameMode.SPECTATOR);
                Entity camera = body != null && body.isAlive() && body.squaredDistanceTo(feign.anchor()) <= 16
                        ? body : victim;
                if (victim.getCameraEntity() != camera) victim.setCameraEntity(camera);
                if (camera == victim && (victim.getWorld() != world || victim.squaredDistanceTo(feign.anchor()) > 0.0025)) {
                    teleport(victim, feign);
                }
                victim.setVelocity(Vec3d.ZERO);
            }
        }
    }

    private static void restoreVictimsOf(ServerPlayerEntity dancer) {
        for (Feign feign : List.copyOf(VICTIMS.values())) {
            if (!feign.dancer().equals(dancer.getUuid())) continue;
            restore(feign);
        }
    }

    private static void clearWorld(ServerWorld world) {
        for (Feign feign : List.copyOf(VICTIMS.values())) {
            if (feign.world() == world) restore(feign);
        }
    }

    private static void restore(Feign feign) {
        ServerPlayerEntity victim = feign.world().getServer().getPlayerManager().getPlayer(feign.victim());
        if (victim == null) forget(feign);
        else release(victim, !GameWorldComponent.KEY.get(feign.world()).isPlayerDead(feign.victim()));
    }

    private static void forget(Feign feign) {
        VICTIMS.remove(feign.victim());
        DualFacedRound.KEY.sync(feign.world());
        Entity body = feign.world().getEntity(feign.body());
        if (body != null) body.discard();
    }

    private static void release(ServerPlayerEntity victim, boolean restore) {
        Feign feign = VICTIMS.get(victim.getUuid());
        if (feign == null) return;
        forget(feign);
        victim.setCameraEntity(victim);
        if (restore) {
            victim.changeGameMode(feign.previousMode());
            teleport(victim, feign);
        }
    }

    private static void teleport(ServerPlayerEntity victim, Feign feign) {
        Vec3d at = feign.anchor();
        victim.teleport(feign.world(), at.x, at.y, at.z, Set.of(), feign.yaw(), feign.pitch());
        victim.setVelocity(Vec3d.ZERO);
        victim.velocityModified = true;
        victim.fallDistance = 0.0F;
    }

    static void executeVictims(ServerPlayerEntity dancer) {
        for (Feign feign : List.copyOf(VICTIMS.values())) {
            if (!feign.dancer().equals(dancer.getUuid())) continue;
            ServerPlayerEntity victim = feign.world().getServer().getPlayerManager().getPlayer(feign.victim());
            if (victim != null) {
                release(victim, true);
                execute(victim, dancer, feign.reason());
            } else {
                forget(feign);
            }
        }
    }

    static void execute(ServerPlayerEntity victim, ServerPlayerEntity dancer, Identifier reason) {
        if (GameWorldComponent.KEY.get(victim.getWorld()).isPlayerDead(victim.getUuid())) return;
        EXECUTING.add(victim.getUuid());
        try {
            forceDeath(victim, dancer, reason);
        } finally {
            EXECUTING.remove(victim.getUuid());
        }
    }

    /** A death the role's rules make certain: the dancer's final execution, the shadow oath's linked death and the
     * spent anger. A forced Wathe kill first; if a protection still vetoes it (a HEAD guard that ignores force, or
     * one gained during a feign), the death is committed directly so no survivor is left in a half-ended state and
     * the settlement rows see the victim dead.
     * 本职业规则下必然发生的死亡：独舞者的终幕处决、影誓同归与愤怒平息。先走 Wathe 强制击杀；若仍被保护否决（无视
     * force 的 HEAD 守卫，或假死期间获得的保护），则直接提交死亡，不留下半途而废的幸存者，结算行也会看到受害者已死。 */
    static void forceDeath(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (game.isPlayerDead(victim.getUuid())) return;
        GameFunctions.killPlayer(victim, true, killer, reason, true);
        if (!game.isPlayerDead(victim.getUuid()) && game.hasAnyRole(victim.getUuid())) {
            victim.changeGameMode(GameMode.SPECTATOR);
            game.markPlayerDead(victim.getUuid());
            spawnBody(victim, reason);
            TrainVoicePlugin.addPlayer(victim.getUuid());
            GameRecordManager.recordDeath(victim, killer, reason);
            KillPlayer.AFTER.invoker().afterKillPlayer(victim, killer, reason);
        }
    }
}
