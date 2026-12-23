package dev.caecorthus.sparkdlc.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.item.gun.PistolShotTarget;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.item.SerialPistolItem;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.Scheduler;
import dev.doctor4t.wathe.util.ShootMuzzleS2CPayload;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.Nullable;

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
 * <p>A shot at a player is one attack in both modes (2026-12-03): with health mode on (owner 2026-11-30) a player the
 * body-health pool covers takes one hit of {@link SerialKillerConstants#PISTOL_SHOT_DAMAGE} instead of the kill, which
 * runs only if the hit leaves the pool lethal, and the custom punishment then follows only a real death. Everywhere
 * else the shot is what it was.</p>
 * <p>射向玩家的一枪在两种模式下都是一次攻击（2026-12-03）：血量模式开启时（所有者 2026-11-30），部位血量池覆盖的玩家承受
 * {@link SerialKillerConstants#PISTOL_SHOT_DAMAGE} 的一击而非直接击杀，击杀只在这一击使血量池致死时执行，自定义惩罚随之只跟随
 * 真正的死亡。其他情况下这一枪保持原样。</p>
 */
public final class SerialPistolShotService {
    /**
     * Server-side slack over the 30-block client ray: positions here are feet-to-feet and one tick behind.
     * 服务端射程余量：此处按实体坐标测距且比客户端晚一刻。
     */
    public static final double SERVER_RANGE_SLACK_BLOCKS = PistolShotTarget.SERVER_RANGE_SLACK_BLOCKS;
    /** Delay Wathe uses before running a ShouldPunishGunShooter custom punishment. / Wathe 执行自定义惩罚前的延迟。 */
    public static final int CUSTOM_PUNISHMENT_DELAY_TICKS = 4;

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
        // A registered weapon-action block (the Decree Mage's 禁止使用枪械 / 禁止使用物品) refuses the shot before any
        // side effect; the rule tells the shooter. / 已登记的武器动作封锁（律令法师的“禁止使用枪械 / 物品”）在任何副作用之前拒绝
        // 这一枪；由规则提示射手。
        if (SparkTraitsApi.refusesWeaponActionByRule(shooter, stack)) {
            return;
        }
        PistolShotTarget claim = new PistolShotTarget(shooter, targetId, SerialKillerConstants.PISTOL_RANGE_BLOCKS);
        // The faction core drops a revolver shot at a protected player outright: no sound, record or cooldown.
        // 阵营核心对受保护玩家的左轮射击整包丢弃：无声音、无记录、无冷却。
        if (claim.refusedByFaction()) {
            return;
        }
        ServerWorld world = shooter.getServerWorld();
        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), WatheSounds.ITEM_REVOLVER_CLICK,
                SoundCategory.PLAYERS, 0.5F, 1.0F + shooter.getRandom().nextFloat() * 0.1F - 0.05F);

        ServerPlayerEntity target = claim.resolve(world, stack);
        GameRecordManager.recordItemUse(shooter, Registries.ITEM.getId(stack.getItem()), target, null);
        if (target != null) {
            // Same hook Wathe's revolver fires, so other mods' custom gun punishments still apply. The revolver-only
            // innocent punishment (gun drop / backfire) never applies here, exactly as for any non-revolver gun.
            // 与 Wathe 左轮相同的钩子，其他模组的自定义惩罚照常生效；仅限左轮的误杀惩罚（掉枪/走火）与其他非左轮枪一样不适用。
            ShouldPunishGunShooter.PunishResult punishResult =
                    ShouldPunishGunShooter.EVENT.invoker().shouldPunish(shooter, target);
            // One attack in both modes (2026-12-03, mode parity), landed by the one entry point: on the body-health
            // pool (owner 2026-11-30) one hit of PISTOL_SHOT_DAMAGE on the part the shooter's look strikes, through the
            // armour over it, from the shooter's eyes, whose kill below runs only if it leaves the pool lethal;
            // elsewhere (and for a Saint's shot, as for every gun with Wathe's gun reason) that kill. killPlayer fires
            // KillPlayer.BEFORE/AFTER, psycho armour and the attribution every gun kill gets. The custom punishment is
            // the attack's: classic pays it with the shot, the pool only if the target really died of it, a later
            // bleed-out included (owner 2026-11-30 and 2026-12-02).
            // 两种模式下都是一次攻击（2026-12-03，模式互通），由唯一的入口让它落下：在部位血量池上（所有者 2026-11-30）是对射手
            // 视线击中的部位造成 PISTOL_SHOT_DAMAGE 的一击，经过该部位的护甲，来自射手的眼睛，下方的击杀只在血量池因此致死时执行；
            // 其他情况（以及圣徒的一枪，与所有使用 Wathe 枪击死因的枪相同）就是该击杀。killPlayer 会触发 KillPlayer.BEFORE/AFTER、
            // 疯魔护甲判定以及所有枪杀共用的击杀归属。自定义惩罚属于这次攻击：原模式随这一枪支付，血量池只在目标确实因它而死时
            // 支付，包括之后的流血致死（所有者 2026-11-30 与 2026-12-02）。
            BodyHit.Builder shot = GunBodyShot.onLook(shooter, target, GameConstants.DeathReasons.GUN,
                    SerialKillerConstants.PISTOL_SHOT_DAMAGE, true);
            if (punishResult != null && punishResult.hasCustomPunishment()) {
                shot.punishment(() -> Scheduler.schedule(punishResult::executeCustomPunishment,
                        CUSTOM_PUNISHMENT_DELAY_TICKS));
            }
            Attacks.strike(shot.build(),
                    () -> GameFunctions.killPlayer(target, true, shooter, GameConstants.DeathReasons.GUN));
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

    /** See {@link PistolShotTarget#hasLineOfSight}. / 见 {@link PistolShotTarget#hasLineOfSight}。 */
    public static boolean hasLineOfSight(ServerPlayerEntity shooter, ServerPlayerEntity target) {
        return PistolShotTarget.hasLineOfSight(shooter, target);
    }
}
