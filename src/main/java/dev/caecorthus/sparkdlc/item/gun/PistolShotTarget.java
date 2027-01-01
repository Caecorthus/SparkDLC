package dev.caecorthus.sparkdlc.item.gun;

import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.item.SerialPistolItem;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponHits;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * One serial pistol or Bandit revolver claim. Keep the player checked before the click, but look up world targets
 * only after the gun has accepted the shot. / 连环手枪或改装左轮的一次目标声明。保留咔哒声前检查的玩家，但只在枪械接受
 * 射击后查找世界目标。
 */
public final class PistolShotTarget {
    /** Server positions are feet-to-feet and one tick behind. / 服务端按实体坐标测距且比客户端晚一刻。 */
    public static final double SERVER_RANGE_SLACK_BLOCKS = 2.0D;
    private static final double LINE_OF_SIGHT_INSET = 0.05D;

    private static final Set<Identifier> NPC_ROLES = new HashSet<>();

    /** Register at startup. Only independent NPCs, never an action proxy sharing a player's UUID.
     *  启动时登记。只允许独立 NPC，不允许借用玩家 UUID 的操作代理。 */
    public static void registerNpcRole(Identifier roleId) {
        NPC_ROLES.add(roleId);
    }

    private static boolean allowsTarget(ServerPlayerEntity target) {
        if (!(target instanceof FakePlayer)) {
            return true;
        }
        ServerWorld world = target.getServerWorld();
        Role role = GameWorldComponent.KEY.get(world).getRole(target);
        return role != null && NPC_ROLES.contains(role.identifier()) && world.getPlayerByUuid(target.getUuid()) == target;
    }

    private final ServerPlayerEntity shooter;
    private final int targetId;
    private final double baseRange;
    private final double serverRange;
    private final @Nullable ServerPlayerEntity candidate;

    public PistolShotTarget(ServerPlayerEntity shooter, int targetId, double baseRange) {
        this.shooter = shooter;
        this.targetId = targetId;
        this.baseRange = baseRange;
        this.serverRange = baseRange + SERVER_RANGE_SLACK_BLOCKS;
        this.candidate = claimedTarget(shooter, targetId, serverRange);
    }

    /** Only a protected player cancels the shot; a miss still spends it. / 只有受保护的玩家会取消射击，空枪照常消耗。 */
    public boolean refusedByFaction() {
        return candidate != null && !SparkFactionApi.canAffectPlayer(shooter, candidate, GameConstants.DeathReasons.GUN);
    }

    /**
     * After the click and any ammo spend, before the record. Null is a recorded miss, even for a world hit.
     * 咔哒声和扣弹之后、记录之前调用。null 按空枪记录，击中世界目标也一样。
     */
    public @Nullable ServerPlayerEntity resolve(ServerWorld world, ItemStack gun) {
        // A placed reality anchor on the shot's line breaks (owner 2026-11-27): only for an accepted shot, within the
        // pistol's own range, and only in front of the first block and of the claimed target. Nothing below changes.
        // 弹道上已放置的现实稳定锚会被打掉（所有者 2026-11-27）：仅限已接受的射击，在手枪自身射程内，且必须位于第一个方块与
        // 所声明目标之前。下方流程不变。
        RealityAnchorHits.gunShot(shooter, entityIn(world), baseRange);
        if (candidate != null) {
            return isHittable(shooter, candidate) ? candidate : null;
        }
        // Wathe's revolver is hooked at this point (before the record): a non-player id naming a Magician
        // puppet or Seeker device ends or breaks it, and the shot below stays a recorded miss (D3: sound, muzzle,
        // cooldown; no punishment, no mood loss), exactly as for the revolver.
        // Wathe 左轮在此处（记录之前）被挂接：非玩家 id 指向魔术师皮套或搜寻者设备时将其结束或打坏，下方这一枪
        // 仍按未命中记录（D3：声音、枪口火光、冷却；无惩罚、不扣理智），与左轮完全一致。
        boolean serialPistol = SerialPistolItem.isSerialPistol(gun);
        Entity entity = hitWorldTarget(serialPistol ? shooter.getServerWorld() : world, gun);
        // The revolver shares one lookup; the serial pistol re-reads the id after the world hit can remove an entity.
        // 左轮共用一次查找；世界命中可能移除实体，连环手枪在此之后按 id 重新查找。
        // A claimed Partygoer dies like a shot player (wathe:gun); the shot below stays a recorded miss.
        // 声明的派对客与中枪玩家一样死亡（wathe:gun）；下方这一枪仍按未命中记录。
        PartygoerWeaponHits.onSerialPistolShot(shooter, serialPistol ? entityIn(world) : entity, serverRange);
        return null;
    }

    /**
     * Wathe re-raycasts nothing server-side; this re-checks that no collider block stands between the shooter's eye
     * and the target (eye, centre, upper and lower body), with the same COLLIDER/no-fluid rules as the client ray.
     * With health mode on the client picks on the body-part boxes, so the centre of each part counts too: a target
     * seen only by an arm past a corner or by a lying body is in sight.
     * Wathe 服务端不重做射线；这里复查射手眼睛到目标（眼睛、中心、上身、下身）之间没有碰撞方块，规则与客户端射线一致。
     * 健康模式开启时客户端按身体部位箱体选靶，因此每个部位的中心也算数：只露出拐角外一条手臂或躺倒身体的目标也在视线内。
     */
    public static boolean hasLineOfSight(ServerPlayerEntity shooter, ServerPlayerEntity target) {
        Vec3d eye = shooter.getEyePos();
        for (Vec3d point : sightPoints(target)) {
            HitResult hit = shooter.getWorld().raycast(new RaycastContext(eye, point,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, shooter));
            if (hit.getType() == HitResult.Type.MISS) {
                return true;
            }
        }
        return false;
    }

    /**
     * The claimed entity when it is no player (a Magician puppet or Seeker device), handed to
     * {@code SparkRoleApi.hitGunWorldTarget} with the pistol's server range.
     * 声明的实体不是玩家时（魔术师皮套或搜寻者设备）连同手枪的服务端射程交给 {@code SparkRoleApi.hitGunWorldTarget}。
     */
    private @Nullable Entity hitWorldTarget(ServerWorld world, ItemStack gun) {
        Entity entity = entityIn(world);
        if (entity != null && !(entity instanceof PlayerEntity)) {
            SparkRoleApi.hitGunWorldTarget(shooter, entity, gun, serverRange);
        }
        return entity;
    }

    private @Nullable Entity entityIn(ServerWorld world) {
        return targetId < 0 ? null : world.getEntityById(targetId);
    }

    /**
     * The client-claimed player, with the same gates the faction core's revolver guard applies before its faction
     * check (a non-spectator player in range); null means a miss. Only registered NPCs have lives of their own;
     * the Magician's replay proxy shares its owner's UUID and must never reach killPlayer.
     * 客户端声明的目标玩家，门槛与阵营核心左轮防护在阵营检查前所用的一致（非旁观且在射程内）；null 表示空枪。
     * 假玩家中只有登记过的 NPC 有独立生命；魔术师回放代理与主人共用 UUID，不能进入 killPlayer。
     */
    private static @Nullable ServerPlayerEntity claimedTarget(ServerPlayerEntity shooter, int targetId, double range) {
        if (targetId < 0) {
            return null;
        }
        Entity entity = shooter.getServerWorld().getEntityById(targetId);
        if (!(entity instanceof ServerPlayerEntity target)
                || !allowsTarget(target)
                || target == shooter
                || target.isSpectator()
                || target.distanceTo(shooter) > range) {
            return null;
        }
        return target;
    }

    /**
     * What Wathe trusts the client for: a living, playing survival target in clear line of sight. The shooter's own
     * bound Vendetta counts as playing though Wathe counts it as dead, because Wathe's revolver hands it to
     * killPlayer, where the Vendetta feature resolves its terminal death (other Wraiths never reach here: the faction
     * core and the Vendetta packet guard drop those shots first).
     * Wathe 信任客户端的部分：目标存活、在局、生存模式且视线无遮挡。射手自己绑定的仇杀客虽被 Wathe 视为已死亡，
     * 仍算在局，因为 Wathe 左轮会把它交给 killPlayer，由仇杀客功能结算其终局死亡（其他冤魂到不了这里：阵营核心与
     * 仇杀客数据包防护会先丢弃这些射击）。
     */
    private static boolean isHittable(ServerPlayerEntity shooter, ServerPlayerEntity target) {
        return GameFunctions.isPlayerAliveAndSurvival(target)
                && (GameFunctions.isPlayerPlayingAndAlive(target)
                || SparkRoleApi.isBoundKillerTargetingVendetta(shooter, target))
                && hasLineOfSight(shooter, target);
    }

    private static List<Vec3d> sightPoints(ServerPlayerEntity target) {
        Box box = target.getBoundingBox();
        Vec3d centre = box.getCenter();
        double inset = Math.min(LINE_OF_SIGHT_INSET, box.getLengthY() / 4.0D);
        List<Vec3d> points = List.of(
                target.getEyePos(),
                centre,
                new Vec3d(centre.x, box.maxY - inset, centre.z),
                new Vec3d(centre.x, box.minY + inset, centre.z));
        if (!PlayerHitVolumes.usesBodyParts(target.getWorld())) {
            return points;
        }
        List<Vec3d> withParts = new ArrayList<>(points);
        for (Box part : PlayerHitVolumes.current(target)) {
            withParts.add(part.getCenter());
        }
        return withParts;
    }
}
