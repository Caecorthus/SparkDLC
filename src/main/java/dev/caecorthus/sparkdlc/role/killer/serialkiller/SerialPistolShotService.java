package dev.caecorthus.sparkdlc.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyHitOutcome;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.item.SerialPistolItem;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponHits;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.Scheduler;
import dev.doctor4t.wathe.util.ShootMuzzleS2CPayload;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Server authority for {@code sparkdlc:serial_pistol_shoot}. Mirrors Wathe's {@code GunShootPayload.Receiver}
 * (click, record, ShouldPunishGunShooter custom punishment, killPlayer with DeathReasons.GUN, shoot sound, muzzle,
 * cooldown) and adds what that receiver trusts the client for: the shooter must be alive in the round and hold a
 * serial pistol in the claimed hand (whatever their role; owner 2026-11-30: use never reads the role, only the
 * Serial Killer is also held to psycho mode, its own lifecycle), and the target must be alive, in survival, in range,
 * in clear line of sight and affectable under the faction core. A shot refused by a shooter gate, the Last Escape
 * trait or the faction core leaves no trace (no sound, record or cooldown), like the revolver; a target that fails the
 * liveness or sight check turns the shot into a recorded miss, as Wathe does for a missing target.
 * 连环手枪开火包的服务端权威处理。复刻 Wathe 左轮接收器（咔哒声、回放记录、ShouldPunishGunShooter 自定义惩罚、
 * 以 GUN 死因击杀、枪声、枪口火光、冷却），并补上原接收器信任客户端的部分：射手须在对局中存活且所声明的手持有连环手枪
 * （不看身份；负责人 2026-11-30：使用从不读取身份，只有连环杀手还须处于疯魔，那是它自己的生命周期）；
 * 目标须存活、生存模式、在射程内、视线无遮挡且阵营核心允许影响。被射手门槛、脱险词条或
 * 阵营核心拒绝的射击与左轮一样不留痕迹（无声音、记录、冷却）；目标未通过存活或视线检查时按空枪记录，与 Wathe 对无目标的处理一致。
 *
 * <p>Health mode (owner 2026-11-30): a player the body-health pool covers takes one hit of
 * {@link SerialKillerConstants#PISTOL_SHOT_DAMAGE} instead of the kill, which runs only if the hit leaves the pool
 * lethal; the custom punishment then follows only a real death. Everywhere else the shot is what it was.</p>
 * <p>血量模式（所有者 2026-11-30）：部位血量池覆盖的玩家承受 {@link SerialKillerConstants#PISTOL_SHOT_DAMAGE} 的一击而非
 * 直接击杀，击杀只在这一击使血量池致死时执行；自定义惩罚随之只跟随真正的死亡。其他情况下这一枪保持原样。</p>
 */
public final class SerialPistolShotService {
    /**
     * Server-side slack over the 30-block client ray: positions here are feet-to-feet and one tick behind.
     * 服务端射程余量：此处按实体坐标测距且比客户端晚一刻。
     */
    public static final double SERVER_RANGE_SLACK_BLOCKS = 2.0D;
    /** Delay Wathe uses before running a ShouldPunishGunShooter custom punishment. / Wathe 执行自定义惩罚前的延迟。 */
    public static final int CUSTOM_PUNISHMENT_DELAY_TICKS = 4;
    private static final double LINE_OF_SIGHT_INSET = 0.05D;

    private SerialPistolShotService() {
    }

    public static void handle(ServerPlayerEntity shooter, int targetId, Hand hand) {
        MinecraftServer server = shooter.getServer();
        if (server == null) {
            return;
        }
        // Fabric already runs play payload handlers on the server thread; re-queue defensively if that ever changes.
        // Fabric 已在服务端主线程执行该处理器；若将来改变，这里仍会转回主线程，绝不在网络线程改动状态。
        if (!server.isOnThread()) {
            server.execute(() -> handle(shooter, targetId, hand));
            return;
        }
        // Last Escape trait: the revolver's receiver is cancelled at HEAD, before any side effect.
        // 脱险词条：左轮接收器在 HEAD 即被取消，先于任何副作用。
        if (SparkTraitsApi.isKillerInteractionBlocked(shooter)) {
            return;
        }
        ItemStack stack = authorizedPistol(shooter, hand);
        if (stack == null) {
            return;
        }
        ServerPlayerEntity candidate = claimedTarget(shooter, targetId);
        // The faction core drops a revolver shot at a protected player outright: no sound, record or cooldown.
        // 阵营核心对受保护玩家的左轮射击整包丢弃：无声音、无记录、无冷却。
        if (candidate != null && !SparkFactionApi.canAffectPlayer(shooter, candidate, GameConstants.DeathReasons.GUN)) {
            return;
        }
        ServerWorld world = shooter.getServerWorld();
        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), WatheSounds.ITEM_REVOLVER_CLICK,
                SoundCategory.PLAYERS, 0.5F, 1.0F + shooter.getRandom().nextFloat() * 0.1F - 0.05F);

        // A placed reality anchor on the shot's line breaks (owner 2026-11-27): only for an accepted shot, within the
        // pistol's own range, and only in front of the first block and of the claimed target. Nothing below changes.
        // 弹道上已放置的现实稳定锚会被打掉（所有者 2026-11-27）：仅限已接受的射击，在手枪自身射程内，且必须位于第一个方块与
        // 所声明目标之前。下方流程不变。
        RealityAnchorHits.gunShot(shooter, targetId < 0 ? null : world.getEntityById(targetId),
                SerialKillerConstants.PISTOL_RANGE_BLOCKS);
        if (candidate == null) {
            // Wathe's revolver is hooked at this point (before the record): a non-player id naming a Magician
            // puppet or Seeker device ends or breaks it, and the shot below stays a recorded miss (D3: sound, muzzle,
            // cooldown; no punishment, no mood loss), exactly as for the revolver.
            // Wathe 左轮在此处（记录之前）被挂接：非玩家 id 指向魔术师皮套或搜寻者设备时将其结束或打坏，下方这一枪
            // 仍按未命中记录（D3：声音、枪口火光、冷却；无惩罚、不扣理智），与左轮完全一致。
            hitWorldTarget(shooter, targetId, stack);
            // A claimed Partygoer dies like a shot player (wathe:gun); the shot below stays a recorded miss.
            // 声明的派对客与中枪玩家一样死亡（wathe:gun）；下方这一枪仍按未命中记录。
            PartygoerWeaponHits.onSerialPistolShot(shooter, targetId < 0 ? null : world.getEntityById(targetId),
                    SerialKillerConstants.PISTOL_RANGE_BLOCKS + SERVER_RANGE_SLACK_BLOCKS);
        }

        ServerPlayerEntity target = candidate != null && isHittable(shooter, candidate) ? candidate : null;
        GameRecordManager.recordItemUse(shooter, Registries.ITEM.getId(stack.getItem()), target, null);
        if (target != null) {
            // Same hook Wathe's revolver fires, so other mods' custom gun punishments still apply. The revolver-only
            // innocent punishment (gun drop / backfire) never applies here, exactly as for any non-revolver gun.
            // 与 Wathe 左轮相同的钩子，其他模组的自定义惩罚照常生效；仅限左轮的误杀惩罚（掉枪/走火）与其他非左轮枪一样不适用。
            ShouldPunishGunShooter.PunishResult punishResult =
                    ShouldPunishGunShooter.EVENT.invoker().shouldPunish(shooter, target);
            if (GunBodyShot.poolApplies(target, shooter, GameConstants.DeathReasons.GUN, false)) {
                // Health mode (owner 2026-11-30), a player the body-health pool covers (and no Saint's shot, as for
                // every gun with Wathe's gun reason; GunBodyShot.poolApplies): one hit of
                // PISTOL_SHOT_DAMAGE on the part the shooter's look strikes, through the armour over it, from the
                // shooter's eyes; the kill below runs only if it leaves the pool lethal, and the custom punishment
                // only if the target really died (a wound, a voided or an absorbed hit punishes nobody).
                // 血量模式（所有者 2026-11-30），部位血量池覆盖的玩家（且不是圣徒的一枪，与所有使用 Wathe 枪击死因的枪相同；
                // GunBodyShot.poolApplies）：对射手视线击中的部位造成 PISTOL_SHOT_DAMAGE 的一击，
                // 经过该部位的护甲，来自射手的眼睛；下方的击杀只在血量池因此致死时执行，自定义惩罚只在目标确实死亡时执行
                // （造成伤势、被判无效或被吸收的一击不惩罚任何人）。
                BodyHitOutcome outcome = BodyDamageService.land(BodyHit
                        .of(target, world.getDamageSources().playerAttack(shooter), shooter,
                                GameConstants.DeathReasons.GUN)
                        .onLook(shooter, SerialKillerConstants.PISTOL_SHOT_DAMAGE)
                        .onLanding(() -> world.sendEntityDamage(target, world.getDamageSources().generic()))
                        .build(), () -> GameFunctions.killPlayer(target, true, shooter, GameConstants.DeathReasons.GUN));
                if (punishResult != null && punishResult.hasCustomPunishment()) {
                    // Also for a target who bleeds out of this shot later (owner 2026-12-02). / 之后因这一枪流血而死的目标
                    // 同样适用（所有者 2026-12-02）。
                    BodyConditions.whenVictimDies(outcome, shooter, target,
                            () -> Scheduler.schedule(punishResult::executeCustomPunishment,
                                    CUSTOM_PUNISHMENT_DELAY_TICKS));
                }
            } else {
                if (punishResult != null && punishResult.hasCustomPunishment()) {
                    Scheduler.schedule(punishResult::executeCustomPunishment, CUSTOM_PUNISHMENT_DELAY_TICKS);
                }
                // killPlayer fires KillPlayer.BEFORE/AFTER, psycho armour and the attribution every gun kill gets.
                // killPlayer 会触发 KillPlayer.BEFORE/AFTER、疯魔护甲判定以及所有枪杀共用的击杀归属。
                GameFunctions.killPlayer(target, true, shooter, GameConstants.DeathReasons.GUN);
            }
        }

        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), WatheSounds.ITEM_REVOLVER_SHOOT,
                SoundCategory.PLAYERS, 5.0F, 1.0F + shooter.getRandom().nextFloat() * 0.1F - 0.05F);
        for (ServerPlayerEntity tracking : PlayerLookup.tracking(shooter)) {
            ServerPlayNetworking.send(tracking, new ShootMuzzleS2CPayload(shooter.getUuidAsString()));
        }
        ServerPlayNetworking.send(shooter, new ShootMuzzleS2CPayload(shooter.getUuidAsString()));
        if (!shooter.isCreative()) {
            shooter.getItemCooldownManager().set(stack.getItem(), SerialKillerConstants.PISTOL_COOLDOWN_TICKS);
        }
    }

    /** The claimed hand's pistol when the shooter may fire it now, else null. / 射手此刻可开火时返回所声明手上的手枪，否则 null。 */
    private static @Nullable ItemStack authorizedPistol(ServerPlayerEntity shooter, Hand hand) {
        if (hand == null || shooter.isSpectator()
                || !GameFunctions.isPlayerPlayingAndAlive(shooter)
                || !GameFunctions.isPlayerAliveAndSurvival(shooter)) {
            return null;
        }
        // The same rule that lets a holder keep the pistol: neither a role nor psycho is required (owner 2026-12-02:
        // the Serial Killer outside psycho fires a pistol it holds like everyone else), so the shot and the sweep
        // never disagree.
        // 与允许持有者保留手枪的规则相同：不要求身份，也不要求疯魔（负责人 2026-12-02：不在疯魔中的连环杀手与其他人一样能用手里的
        // 手枪开火），开火与清扫因此永不矛盾。
        if (!SerialPistolGuardService.mayHold(shooter)) {
            return null;
        }
        // Either pistol fires from the hand that holds it (SerialPistolItem#isSerialPistol): the client names the hand
        // its use ran for, and each pistol keeps its own cooldown.
        // 任一把手枪都从持有它的那只手开火（SerialPistolItem#isSerialPistol）：客户端上报其使用所在的手，两把手枪各有各的冷却。
        ItemStack stack = shooter.getStackInHand(hand);
        if (!SerialPistolItem.isSerialPistol(stack)
                || shooter.getItemCooldownManager().isCoolingDown(stack.getItem())) {
            return null;
        }
        return stack;
    }

    /**
     * The claimed entity when it is no player (a Magician puppet or Seeker device), handed to
     * {@code SparkRoleApi.hitGunWorldTarget} with the pistol's server range.
     * 声明的实体不是玩家时（魔术师皮套或搜寻者设备）连同手枪的服务端射程交给 {@code SparkRoleApi.hitGunWorldTarget}。
     */
    private static void hitWorldTarget(ServerPlayerEntity shooter, int targetId, ItemStack stack) {
        Entity entity = targetId < 0 ? null : shooter.getServerWorld().getEntityById(targetId);
        if (entity != null && !(entity instanceof PlayerEntity)) {
            SparkRoleApi.hitGunWorldTarget(shooter, entity, stack,
                    SerialKillerConstants.PISTOL_RANGE_BLOCKS + SERVER_RANGE_SLACK_BLOCKS);
        }
    }

    /**
     * The client-claimed player, with the same gates the faction core's revolver guard applies before its faction
     * check (a non-spectator player in range); null means the shot is a miss. A Fabric fake player (such as the
     * server-only Magician replay proxy, which carries its owner's UUID) is never a target, so a pistol can never send
     * one through killPlayer.
     * 客户端声明的目标玩家，门槛与阵营核心左轮防护在阵营检查前所用的一致（非旁观且在射程内）；null 表示空枪。
     * Fabric 假玩家（例如仅存在于服务端、携带主人 UUID 的魔术师回放代理）永远不是目标，手枪绝不会让其进入 killPlayer。
     */
    private static @Nullable ServerPlayerEntity claimedTarget(ServerPlayerEntity shooter, int targetId) {
        if (targetId < 0) {
            return null;
        }
        Entity entity = shooter.getServerWorld().getEntityById(targetId);
        if (!(entity instanceof ServerPlayerEntity target)
                || target instanceof FakePlayer
                || target == shooter
                || target.isSpectator()
                || target.distanceTo(shooter) > SerialKillerConstants.PISTOL_RANGE_BLOCKS + SERVER_RANGE_SLACK_BLOCKS) {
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
