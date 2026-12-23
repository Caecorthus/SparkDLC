package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.record.DeathSnapshot;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaDeathCauseService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.BiFunction;

/**
 * Server-side corpse checks at menu open and confirmation. The Detective compares only the killer; the Xia Ke
 * compares the whole snapshot, including the cause the body shows and the killer's role at death.
 * 服务端在开菜单与确认时核验尸体。侦探只比对凶手；侠客比对完整快照，包括尸体显示的死因和死亡时的凶手职业。
 */
public record BodyEvidence(Identifier cause, UUID killer, Identifier role) {
    public static final double REACH_BLOCKS = 4.5D;

    public static boolean inReach(ServerPlayerEntity player, PlayerBodyEntity body) {
        return player.getWorld() == body.getWorld() && body.isAlive()
                && player.getEyePos().squaredDistanceTo(body.getBoundingBox().getCenter()) <= REACH_BLOCKS * REACH_BLOCKS
                && player.canSee(body);
    }

    /** Recheck the session's body, not the player's new aim. / 复核会话绑定的尸体，不按玩家当前视线重新选取。 */
    public static @Nullable PlayerBodyEntity resolve(ServerPlayerEntity player, UUID bodyId) {
        return player.getServerWorld().getEntity(bodyId) instanceof PlayerBodyEntity body && inReach(player, body)
                ? body : null;
    }

    public static @Nullable UUID killerOf(PlayerBodyEntity body) {
        return read(body, (killer, data) -> killer);
    }

    public static @Nullable BodyEvidence snapshot(PlayerBodyEntity body) {
        return read(body, (killer, data) -> {
            Identifier role = Identifier.tryParse(data.getString(DeathSnapshot.KEY_KILLER_ROLE));
            return role != null && WatheRoles.getRole(role) != null
                    ? new BodyEvidence(body.getDeathReason(), killer, role) : null;
        });
    }

    private static <T> @Nullable T read(PlayerBodyEntity body, BiFunction<UUID, NbtCompound, @Nullable T> extract) {
        UUID victim = body.getPlayerUuid();
        if (!GameWorldComponent.KEY.get(body.getWorld()).isPlayerDead(victim)
                || FeigningVictims.isFakeBody(body) || SparkTraitsApi.isFakeDeathBody(body)
                || !GameRecordManager.hasActiveMatch()) {
            return null;
        }
        var match = GameRecordManager.getCurrentMatch();
        if (match == null || !match.getDimensionId().equals(body.getWorld().getRegistryKey().getValue())) {
            return null;
        }
        // Remilia can change the shown cause, not the one recorded at death.
        // 蕾米莉亚可以改变尸体显示的死因，但不会改变死亡记录中的死因。
        String reason = RemiliaDeathCauseService.recordedReason(body).toString();
        long tick = body.getDeathGameTime();
        var events = match.getEvents();
        for (int i = events.size() - 1; i >= 0; i--) {
            var event = events.get(i);
            if (event.worldTick() < tick) {
                break;
            }
            if (event.worldTick() != tick || !GameRecordTypes.DEATH.equals(event.type())) {
                continue;
            }
            NbtCompound data = event.data();
            if (!data.containsUuid("target") || !victim.equals(data.getUuid("target"))
                    || !reason.equals(data.getString("death_reason")) || !data.containsUuid("actor")) {
                continue;
            }
            // A missing killer role disqualifies only this entry for the inquest, not the entire tick.
            // 缺少凶手职业时，侠客只跳过这条记录，继续查找同一刻的其他记录。
            T evidence = extract.apply(data.getUuid("actor"), data);
            if (evidence != null) {
                return evidence;
            }
        }
        return null;
    }
}
