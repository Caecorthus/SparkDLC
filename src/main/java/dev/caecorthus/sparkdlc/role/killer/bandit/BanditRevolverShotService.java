package dev.caecorthus.sparkdlc.role.killer.bandit;

import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.item.BanditRevolverItem;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponHits;
import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialPistolShotService;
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
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import org.jetbrains.annotations.Nullable;

/**
 * Server authority for {@code sparkdlc:bandit_revolver_shoot}. Same flow as the Serial Killer pistols
 * ({@link SerialPistolShotService}, itself a mirror of Wathe's {@code GunShootPayload.Receiver}): click, record,
 * ShouldPunishGunShooter custom punishment, killPlayer with DeathReasons.GUN, shot sound, muzzle flash, cooldown. On
 * top of it: the shooter must be alive in the round and hold the revolver in the main hand with a chambered round
 * (whatever their role; owner 2026-11-30: use never reads the role), the reach and cooldown follow the fitted parts,
 * the shot spends the first chambered round, and the long barrel and a PS12B round each let the shot break through one
 * more shield layer (2026-12-03, mode parity: one attack with that pierce in both modes, no longer one kill attempt
 * per extra hit).
 * 强盗改装左轮开火包的服务端权威处理。流程与连环杀手手枪相同（其本身复刻 Wathe 左轮接收器）：咔哒声、回放记录、
 * ShouldPunishGunShooter 自定义惩罚、以 GUN 死因击杀、枪声、枪口火光、冷却。在此之上：射手须在对局中存活、主手持改装左轮且
 * 已有上膛子弹（不看身份；负责人 2026-11-30：使用从不读取身份）；射程与冷却取决于所装配件；每枪消耗第一发上膛子弹；
 * 长枪管与 PS12B 各自让这一枪多击穿一层护盾（2026-12-03，模式互通：两种模式下都是带此穿透的一次攻击，不再是每次额外攻击一次击杀判定）。
 *
 * <p>A shot at a player is one attack ({@link #shootAt}), which the one entry point lands: on the body-health pool
 * (owner 2026-11-30) a body hit, elsewhere (health mode off, a bound Vendetta outside the round's living players) the
 * kill.</p>
 * <p>射向玩家的一枪是一次攻击（{@link #shootAt}），由唯一的入口让它落下：在部位血量池上（所有者 2026-11-30）是一次部位受击，
 * 其他情况（血量模式关闭、不在对局存活玩家之列的被绑定复仇者）是击杀。</p>
 * <p>A shot refused by a shooter gate, the Last Escape trait or the faction core leaves no trace and keeps its round;
 * a target that fails the liveness or sight check turns the shot into a recorded miss that still spends the round.</p>
 * <p>被射手门槛、脱险词条或阵营核心拒绝的射击不留痕迹，也不消耗子弹；目标未通过存活或视线检查时按空枪
 * 记录，子弹照常消耗。</p>
 */
public final class BanditRevolverShotService {
    private BanditRevolverShotService() {
    }

    public static void handle(ServerPlayerEntity shooter, int targetId) {
        MinecraftServer server = shooter.getServer();
        if (server == null) {
            return;
        }
        if (!server.isOnThread()) {
            server.execute(() -> handle(shooter, targetId));
            return;
        }
        if (SparkTraitsApi.isKillerInteractionBlocked(shooter)) {
            return;
        }
        ItemStack gun = authorizedRevolver(shooter);
        if (gun == null) {
            return;
        }
        // A registered weapon-action block (the Decree Mage's 禁止使用枪械 / 禁止使用物品) refuses the shot before any
        // side effect; the rule tells the shooter. / 已登记的武器动作封锁（律令法师的“禁止使用枪械 / 物品”）在任何副作用之前拒绝
        // 这一枪；由规则提示射手。
        if (SparkTraitsApi.refusesWeaponActionByRule(shooter, gun)) {
            return;
        }
        BanditRevolverState state = BanditRevolverItem.state(gun);
        BanditAmmo ammo = state.nextRound();
        if (state.rounds().isEmpty()) {
            return;
        }
        double range = BanditRevolverRules.rangeBlocks(state.barrelPart())
                + SerialPistolShotService.SERVER_RANGE_SLACK_BLOCKS;
        ServerPlayerEntity candidate = claimedTarget(shooter, targetId, range);
        // The faction core drops a revolver shot at a protected player outright: no sound, record, cooldown or round.
        // 阵营核心对受保护玩家的左轮射击整包丢弃：无声音、无记录、无冷却，也不消耗子弹。
        if (candidate != null && !SparkFactionApi.canAffectPlayer(shooter, candidate, GameConstants.DeathReasons.GUN)) {
            return;
        }
        ServerWorld world = shooter.getServerWorld();
        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), WatheSounds.ITEM_REVOLVER_CLICK,
                SoundCategory.PLAYERS, 0.5F, 1.0F + shooter.getRandom().nextFloat() * 0.1F - 0.05F);
        BanditRevolverItem.write(gun, state.withRoundFired());

        // A placed reality anchor on the shot's line breaks (owner 2026-11-27): only for an accepted shot, within the
        // barrel's own range, and only in front of the first block and of the claimed target. Nothing below changes.
        // 弹道上已放置的现实稳定锚会被打掉（所有者 2026-11-27）：仅限已接受的射击，在枪管自身射程内，且必须位于第一个方块与
        // 所声明目标之前。下方流程不变。
        RealityAnchorHits.gunShot(shooter, targetId < 0 ? null : world.getEntityById(targetId),
                BanditRevolverRules.rangeBlocks(state.barrelPart()));
        if (candidate == null) {
            // Non-player ids: a Magician puppet / Seeker device first, then a Partygoer; the shot stays a miss.
            // 非玩家 id：先交给魔术师皮套/搜寻者设备，再看派对客；这一枪仍按未命中记录。
            Entity entity = targetId < 0 ? null : world.getEntityById(targetId);
            if (entity != null && !(entity instanceof PlayerEntity)) {
                SparkRoleApi.hitGunWorldTarget(shooter, entity, gun, range);
            }
            PartygoerWeaponHits.onSerialPistolShot(shooter, entity, range);
        }

        ServerPlayerEntity target = candidate != null && isHittable(shooter, candidate) ? candidate : null;
        int hits = BanditRevolverRules.hits(state.barrelPart(), ammo);
        NbtCompound extra = new NbtCompound();
        extra.putString("ammo", ammo == null ? "" : ammo.key());
        extra.putInt("hits", hits);
        GameRecordManager.recordItemUse(shooter, BanditRevolverService.itemId(), target, extra);
        if (target != null) {
            shootAt(shooter, target, state.barrelPart(), ammo);
        }

        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), WatheSounds.ITEM_REVOLVER_SHOOT,
                SoundCategory.PLAYERS, 5.0F, 1.0F + shooter.getRandom().nextFloat() * 0.1F - 0.05F);
        for (ServerPlayerEntity tracking : PlayerLookup.tracking(shooter)) {
            ServerPlayNetworking.send(tracking, new ShootMuzzleS2CPayload(shooter.getUuidAsString()));
        }
        ServerPlayNetworking.send(shooter, new ShootMuzzleS2CPayload(shooter.getUuidAsString()));
        if (!shooter.isCreative()) {
            shooter.getItemCooldownManager().set(gun.getItem(),
                    BanditRevolverRules.cooldownTicks(state.barrelPart(), state.gripPart()));
        }
    }

    /**
     * The shot at {@code target}, one attack in both modes (2026-12-03, mode parity): a hit of
     * {@link BanditRevolverRules#shotDamage} on the part the shooter's look strikes, through the armour over it, from
     * the shooter's eyes, breaking through one shield layer per extra attack of the shot
     * ({@link BanditRevolverRules#shieldLayersPierced}: the long barrel and a PS12B round, {@link BanditRevolverRules#hits}
     * less the first) instead of a second or third kill call, struck through {@code Attacks.strike} with the one kill
     * call of the gun (a Saint's shot, which a creative holder may fire, stays off the pool there, as for every gun with
     * Wathe's gun reason). The custom gun punishment is asked at the same point as before and declared as the attack's
     * punishment: classic pays it with the shot, the pool only when the target really died of it, a later bleed-out
     * included (owner 2026-11-30 and 2026-12-02).
     * 射向 {@code target} 的一枪，两种模式下都是一次攻击（2026-12-03，模式互通）：对射手视线击中的部位造成
     * {@link BanditRevolverRules#shotDamage} 的一击，经过该部位的护甲，来自射手的眼睛；这一枪的每次额外攻击不再是第二、第三次
     * 击杀调用，而是让这一击多击穿一层护盾（{@link BanditRevolverRules#shieldLayersPierced}：长枪管与 PS12B 子弹，即
     * {@link BanditRevolverRules#hits} 减去第一次），经 {@code Attacks.strike} 以枪唯一的击杀调用出手（创造模式持有者也能开出的
     * 圣徒一枪在那里不进入血量池，与所有使用 Wathe 枪击死因的枪相同）。自定义枪击惩罚仍在原处询问，并声明为这次攻击的惩罚：
     * 原模式随这一枪支付，血量池只在目标确实死于这一枪时支付，包括之后的流血致死（所有者 2026-11-30 与 2026-12-02）。
     */
    private static void shootAt(ServerPlayerEntity shooter, ServerPlayerEntity target,
                                @Nullable BanditAttachment barrel, @Nullable BanditAmmo ammo) {
        ShouldPunishGunShooter.PunishResult punishResult =
                ShouldPunishGunShooter.EVENT.invoker().shouldPunish(shooter, target);
        BodyHit.Builder shot = GunBodyShot.onLook(shooter, target, GameConstants.DeathReasons.GUN,
                        BanditRevolverRules.shotDamage(ammo), true)
                .piercing(BanditRevolverRules.shieldLayersPierced(barrel, ammo));
        if (punishResult != null && punishResult.hasCustomPunishment()) {
            shot.punishment(() -> Scheduler.schedule(punishResult::executeCustomPunishment,
                    SerialPistolShotService.CUSTOM_PUNISHMENT_DELAY_TICKS));
        }
        Attacks.strike(shot.build(),
                () -> GameFunctions.killPlayer(target, true, shooter, GameConstants.DeathReasons.GUN));
    }

    /** The main-hand revolver when the shooter may fire it now, else null. / 射手此刻可开火时返回主手的改装左轮，否则 null。 */
    private static @Nullable ItemStack authorizedRevolver(ServerPlayerEntity shooter) {
        if (shooter.isSpectator()) {
            return null;
        }
        // No role test: whoever holds the revolver fires it (owner 2026-11-30). / 不判断身份：谁持有谁能开火（负责人 2026-11-30）。
        if (!shooter.isCreative() && !GameFunctions.isPlayerPlayingAndAlive(shooter)) {
            return null;
        }
        ItemStack stack = shooter.getMainHandStack();
        if (!BanditRevolverItem.isRevolver(stack)
                || shooter.getItemCooldownManager().isCoolingDown(stack.getItem())) {
            return null;
        }
        return stack;
    }

    /** Same gates as the Serial Killer pistols, with this gun's reach. / 与连环杀手手枪相同的门槛，射程取本枪的射程。 */
    private static @Nullable ServerPlayerEntity claimedTarget(ServerPlayerEntity shooter, int targetId, double range) {
        if (targetId < 0) {
            return null;
        }
        Entity entity = shooter.getServerWorld().getEntityById(targetId);
        if (!(entity instanceof ServerPlayerEntity target)
                || target instanceof FakePlayer
                || target == shooter
                || target.isSpectator()
                || target.distanceTo(shooter) > range) {
            return null;
        }
        return target;
    }

    private static boolean isHittable(ServerPlayerEntity shooter, ServerPlayerEntity target) {
        return GameFunctions.isPlayerAliveAndSurvival(target)
                && (GameFunctions.isPlayerPlayingAndAlive(target)
                || SparkRoleApi.isBoundKillerTargetingVendetta(shooter, target))
                && SerialPistolShotService.hasLineOfSight(shooter, target);
    }
}
