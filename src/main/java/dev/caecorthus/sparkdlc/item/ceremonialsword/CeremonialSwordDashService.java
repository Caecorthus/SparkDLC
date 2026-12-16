package dev.caecorthus.sparkdlc.item.ceremonialsword;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import net.minecraft.item.ItemStack;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class CeremonialSwordDashService {
    public static final double DASH_DISTANCE_BLOCKS = 6.0;
    public static final double DASH_BLOCKS_PER_TICK = 1.5;
    public static final double DASH_STEP_BLOCKS = 0.25;
    private static final double CONTACT_MARGIN = 0.15;

    private static final Map<UUID, DashState> DASHES = new HashMap<>();
    private static boolean registered;

    private CeremonialSwordDashService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(CeremonialSwordDashService::tickServer);
        // A dash never outlives its server (an integrated server reopened in the same JVM starts clean).
        // 冲刺不会延续到服务端之外（同一 JVM 中重新打开的内置服务端从干净状态开始）。
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> DASHES.clear());
    }

    public static void start(ServerPlayerEntity player) {
        if (SparkTraitsApi.blocksWeaponAction(player, new ItemStack(SparkDlcItems.ceremonialSword()))) {
            return;
        }
        Vec3d direction = horizontalDirection(player);
        if (direction.lengthSquared() < 1.0E-6) {
            return;
        }
        DASHES.put(player.getUuid(), new DashState(direction, DASH_DISTANCE_BLOCKS));
        player.getWorld().playSound(
                null,
                player.getX(),
                player.getY(),
                player.getZ(),
                SoundEvents.ITEM_TRIDENT_RIPTIDE_1,
                SoundCategory.PLAYERS,
                0.8f,
                0.9f
        );
    }

    /**
     * Server only: drops a dash in progress, e.g. when Witches' Sabbath teleports the dasher, so the dash never
     * continues from the landing spot (R1 review F-7).
     * 仅服务端：取消进行中的冲刺，例如魔女集会传送了冲刺者时，冲刺不会从落点继续（R1 审查 F-7）。
     */
    public static void cancel(ServerPlayerEntity player) {
        DASHES.remove(player.getUuid());
    }

    static Vec3d horizontalDirection(Entity entity) {
        Vec3d look = entity.getRotationVec(1.0f);
        Vec3d horizontal = new Vec3d(look.x, 0.0, look.z);
        if (horizontal.lengthSquared() < 1.0E-6) {
            return Vec3d.ZERO;
        }
        return horizontal.normalize();
    }

    public static boolean shouldKeepDashActive(boolean playerPresent, boolean alive, boolean spectator) {
        return playerPresent
                && alive
                && !spectator;
    }

    private static void tickServer(MinecraftServer server) {
        if (DASHES.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, DashState>> iterator = DASHES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, DashState> entry = iterator.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null || !shouldKeepDashActive(true, player.isAlive(), player.isSpectator())
                    || SparkTraitsApi.blocksWeaponAction(player, new ItemStack(SparkDlcItems.ceremonialSword()))) {
                iterator.remove();
                continue;
            }
            if (advance(player, entry.getValue())) {
                iterator.remove();
            }
        }
    }

    private static boolean advance(ServerPlayerEntity player, DashState state) {
        double budget = Math.min(DASH_BLOCKS_PER_TICK, state.remainingDistance());
        while (budget > 0.0) {
            double step = Math.min(Math.min(DASH_STEP_BLOCKS, budget), state.remainingDistance());
            Vec3d delta = state.direction().multiply(step);
            Box currentBox = player.getBoundingBox();
            Box nextBox = currentBox.offset(delta);

            Box sweptBox = currentBox.stretch(delta).expand(CONTACT_MARGIN);
            ServerPlayerEntity target = findDashTarget(player, sweptBox);
            if (target != null) {
                CeremonialSwordCombatService.killWithCeremonialSword(player, target,
                        CeremonialSwordCombatService.Blow.DASH);
                return true;
            }
            // Magician seam: a puppet in this step is a dash contact like a player (sword kill, the dash stops).
            // 魔术师接缝：该步中的皮套与玩家一样构成冲刺接触（剑杀，冲刺停止）。
            if (MagicianPuppetHits.onCeremonialSwordDash(player, sweptBox)) {
                return true;
            }
            // Raven Form seam: a crow in this step is a dash contact like a player (sword kill on its owner, stop).
            // 化鸦接缝：该步中的乌鸦与玩家一样构成冲刺接触（对其主人剑杀，冲刺停止）。
            ServerPlayerEntity crowOwner = BlackRavenCrowHits.onDashContact(player, sweptBox);
            if (crowOwner != null) {
                CeremonialSwordCombatService.killWithCeremonialSword(player, crowOwner,
                        CeremonialSwordCombatService.Blow.STAND_IN);
                return true;
            }

            // So is a Seeker device: it breaks and the dash stops. / 搜寻者设备亦然：被打坏，冲刺停止。
            Vec3d centre = currentBox.getCenter();
            if (SeekerDeviceHits.breakOnDash(player, centre, centre.add(delta),
                    currentBox.getLengthX() / 2.0 + CONTACT_MARGIN, currentBox.getLengthY() / 2.0 + CONTACT_MARGIN,
                    null)) {
                return true;
            }

            // Server-authoritative movement stops before solid collision.
            // 服务端权威位移在实体碰撞盒碰到实体方块前停止。
            if (!player.getServerWorld().isSpaceEmpty(player, nextBox)) {
                return true;
            }

            player.requestTeleport(player.getX() + delta.x, player.getY() + delta.y, player.getZ() + delta.z);
            state.consume(step);
            budget -= step;
            if (state.remainingDistance() <= 0.0) {
                return true;
            }
        }
        return state.remainingDistance() <= 0.0;
    }

    private static ServerPlayerEntity findDashTarget(ServerPlayerEntity player, Box sweptBox) {
        for (Entity entity : player.getServerWorld().getOtherEntities(player, sweptBox, entity -> entity instanceof ServerPlayerEntity)) {
            if (CeremonialSwordCombatService.canStrike(player, entity)) {
                return (ServerPlayerEntity) entity;
            }
        }
        return null;
    }

    private static final class DashState {
        private final Vec3d direction;
        private double remainingDistance;

        private DashState(Vec3d direction, double remainingDistance) {
            this.direction = direction.normalize();
            this.remainingDistance = remainingDistance;
        }

        private Vec3d direction() {
            return direction;
        }

        private double remainingDistance() {
            return remainingDistance;
        }

        private void consume(double distance) {
            remainingDistance = Math.max(0.0, remainingDistance - distance);
        }
    }
}
