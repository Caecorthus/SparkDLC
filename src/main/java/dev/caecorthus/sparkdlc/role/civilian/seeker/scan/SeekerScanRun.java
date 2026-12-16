package dev.caecorthus.sparkdlc.role.civilian.seeker.scan;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDamageRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One working scanner, server only: its age, who set it and what it finds. Whoever carries it ticks it with the point
 * it scans from: the placed gadget ({@link SeekerScannerEntity}) or the Search Car it is mounted on. Whoever it finds
 * is outlined for the player who set it and for nobody else ({@code SeekerStatusComponent}, owner-only sync).
 * 一个正在工作的探测道具，仅服务端：已工作时长、放置者与探测结果。由承载者带着探测原点驱动：放置的道具
 * （{@link SeekerScannerEntity}）或它所安装的搜寻小车。被探测到的人只对放置者描边，其他人都看不到
 * （{@code SeekerStatusComponent}，仅同步给拥有者）。
 */
public final class SeekerScanRun {
    /**
     * Ticks between two looks within a scan; shorter than {@code SeekerRules.SCAN_REVEAL_TICKS}, so an outline never
     * blinks in between. / 一次探测中两次查看的间隔；短于 {@code SeekerRules.SCAN_REVEAL_TICKS}，因此描边不会在中间闪烁。
     */
    private static final int SWEEP_INTERVAL_TICKS = 4;
    private static final float PING_VOLUME = 0.6F;

    private final SeekerScanner scanner;
    private final UUID ownerUuid;
    private int age;

    public SeekerScanRun(SeekerScanner scanner, UUID ownerUuid) {
        this.scanner = scanner;
        this.ownerUuid = ownerUuid;
    }

    public UUID ownerUuid() {
        return ownerUuid;
    }

    /** Whether a scan is going on right now. / 此刻是否正在探测。 */
    public boolean isScanning() {
        return scanner.isScanning(age);
    }

    /**
     * One server tick.
     * 一个服务端刻。
     *
     * @return false once its time is up or the player who set it is out of the round. / 时间到或放置者已离开对局时为 false。
     */
    public boolean tick(ServerWorld world, Vec3d origin) {
        ServerPlayerEntity owner = workingOwner(world, ownerUuid);
        if (scanner.isOver(age) || owner == null) {
            return false;
        }
        if (scanner.startsScan(age)) {
            world.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BLOCK_NOTE_BLOCK_BIT.value(),
                    SoundCategory.NEUTRAL, PING_VOLUME, 1.8F);
        }
        if (isScanning() && age % SWEEP_INTERVAL_TICKS == 0) {
            SeekerStatusComponent status = SeekerStatusComponent.KEY.get(owner);
            status.apply(status.state().reveal(find(world, origin, owner)));
        }
        age++;
        return true;
    }

    /**
     * The player a scanner works for: in the round and not finally dead, as for the car and the cameras (a Last Stand
     * is no final death); null otherwise.
     * 探测道具为其工作的玩家：在对局中且未最终死亡，与小车和摄像头相同（背水一战不算最终死亡）；否则为 null。
     */
    static @Nullable ServerPlayerEntity workingOwner(ServerWorld world, @Nullable UUID ownerUuid) {
        ServerPlayerEntity owner = ownerUuid == null ? null
                : world.getServer().getPlayerManager().getPlayer(ownerUuid);
        if (!SeekerTargeting.isOwnerOfRecord(owner)) {
            return null;
        }
        boolean dead = GameWorldComponent.KEY.get(owner.getWorld()).isPlayerDead(ownerUuid)
                && !SparkTraitsApi.isLastStandPending(owner);
        return dead ? null : owner;
    }

    private List<UUID> find(ServerWorld world, Vec3d origin, ServerPlayerEntity owner) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        List<UUID> found = new ArrayList<>();
        for (ServerPlayerEntity target : world.getPlayers()) {
            if (target != owner && reaches(world, origin, target) && SeekerTargeting.isRoundParticipant(target)
                    && !NoellesTaotieSeekerBridge.isSwallowed(target)
                    && SparkFactionApi.canAffectPlayer(owner, target, SeekerRules.SCAN_ACTION_ID, game)) {
                found.add(target.getUuid());
            }
        }
        return found;
    }

    /**
     * Any part of the body inside the sphere; when blocks stop the scan, that same part must also be in sight.
     * 身体任一部分在球内；会被方块阻挡时，该部分自身还须可见。
     */
    private boolean reaches(ServerWorld world, Vec3d origin, ServerPlayerEntity target) {
        Box box = target.getBoundingBox();
        Vec3d nearest = new Vec3d(MathHelper.clamp(origin.x, box.minX, box.maxX),
                MathHelper.clamp(origin.y, box.minY, box.maxY), MathHelper.clamp(origin.z, box.minZ, box.maxZ));
        if (!inRange(origin, nearest)) {
            return false;
        }
        return !scanner.needsSight() || SeekerDamageRules.segmentClear(world, origin, nearest, null)
                || SeekerDamageRules.samplePoints(box).stream().anyMatch(point -> inRange(origin, point)
                && SeekerDamageRules.segmentClear(world, origin, point, null));
    }

    private boolean inRange(Vec3d origin, Vec3d point) {
        return point.squaredDistanceTo(origin) <= scanner.radius() * scanner.radius();
    }
}
