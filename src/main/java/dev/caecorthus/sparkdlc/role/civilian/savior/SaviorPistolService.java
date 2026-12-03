package dev.caecorthus.sparkdlc.role.civilian.savior;

import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponTarget;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.net.SaviorGunDropS2CPayload;
import dev.caecorthus.sparkdlc.net.SaviorMuzzleS2CPayload;
import dev.caecorthus.sparkdlc.net.SaviorPistolShootC2SPayload;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.RangedSmokeCarve;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDamageRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotGuns;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperControlComponent;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent.ShootInnocentPunishment;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.Scheduler;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

/**
 * Server half of the Savior's pistol, copied from Wathe's {@code GunShootPayload.Receiver}. It keeps the revolver's
 * click/shoot sounds, 4° recoil feedback, muzzle packet, 65-block target tolerance, innocent-shooting punishment and
 * backfire, but drops the two civilian-pistol modifiers the owner excluded: the innocent gun cooldown override and the
 * -0.35 mood cost of a kill (the Savior is police). The 10 s cooldown is always written, hit or miss, except in
 * creative mode. While a game runs any living holder may fire ({@link SaviorRules#mayUseWeapons}). Traits may widen
 * the player-target tolerance through {@code SparkTraitsApi.getServerGunTargetRange} (a sneaking Niko holder: 300
 * blocks) and rewrite the cooldown through the vanilla write (Niko 60 s, Fast Reload, Fast Hands), as they do for the
 * revolver.
 * 救世主手枪的服务端部分，复制自 Wathe 的 {@code GunShootPayload.Receiver}。保留左轮的点击/开枪音效、4° 后坐反馈、
 * 枪口数据包、65 格目标容差、误杀惩罚与后坐反噬，但去掉所有者排除的两项平民手枪修正：误杀冷却覆盖与击杀的 -0.35 理智
 * 损失（救世主属于警类）。无论命中与否都写入 10 秒冷却，创造模式除外。对局进行中任何存活的持有者都能开枪
 * （{@link SaviorRules#mayUseWeapons}）。词条可通过 {@code SparkTraitsApi.getServerGunTargetRange} 放宽玩家目标容差（潜行的
 * Niko 持有者为 300 格），并经原版冷却写入改写冷却（Niko 60 秒、快速装填、快手），与左轮相同。
 *
 * <p>Health mode (owner 2026-11-30): a player the body-health pool covers, not reached through a Raven Form crow, takes
 * one piercing body hit instead of the ten settlements, and every friendly-fire consequence follows only the target's
 * real death ({@code shootOnThePool}). Everywhere else the shot is what it was.</p>
 * <p>血量模式（所有者 2026-11-30）：部位血量池覆盖、且并非经由化鸦乌鸦命中的玩家承受一次带穿透的部位受击，而非十次结算；
 * 所有误伤后果只跟随目标真正的死亡（{@code shootOnThePool}）。其他情况下这一枪保持原样。</p>
 */
public final class SaviorPistolService {
    private static boolean registered;

    private SaviorPistolService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(SaviorPistolShootC2SPayload.ID, SaviorPistolShootC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SaviorMuzzleS2CPayload.ID, SaviorMuzzleS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SaviorGunDropS2CPayload.ID, SaviorGunDropS2CPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SaviorPistolShootC2SPayload.ID,
                (payload, context) -> shoot(context.player(), payload.targetEntityId()));
    }

    private static void shoot(ServerPlayerEntity shooter, int targetEntityId) {
        if (shooter == null || shooter.isSpectator()) {
            return;
        }
        ItemStack pistol = shooter.getMainHandStack();
        // Creative mode may fire even if an old cooldown is still ticking. / 创造模式即使旧冷却仍在也能开枪。
        boolean creative = shooter.isCreative();
        if (!pistol.isOf(SparkDlcItems.saviorPistol())
                || (!creative && shooter.getItemCooldownManager().isCoolingDown(pistol.getItem()))
                || !SaviorRules.mayUseWeapons(shooter)
                || refusesShooter(shooter, pistol)) {
            return;
        }
        ServerWorld world = shooter.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);

        // The client sends whatever RevolverItem.getGunTarget picked. Raven Form seam, as in Wathe's revolver lookup: a
        // crow on the shooter's look ray resolves to its owner, so the whole player path below runs on the Black Raven.
        // 客户端发送 RevolverItem.getGunTarget 选中的任意实体。化鸦接缝，与 Wathe 左轮查找一致：射手视线上的乌鸦解析为其
        // 主人，下方整条玩家路径都作用于黑羽鸦。
        Entity claimed = world.getEntityById(targetEntityId);
        Entity resolved = BlackRavenCrowHits.onGunTargetLookup(shooter, claimed);
        // The server only accepts a real player within the revolver's lag tolerance; the aim itself is the client's. A
        // substituted owner was already measured on its crow. / 服务端只接受真实玩家且在左轮的延迟容差内；瞄准本身由客户端
        // 决定。被替身的主人已按乌鸦量过距离。
        // Traits may widen that tolerance for this shooter and gun (a sneaking Niko holder: 300 blocks, matching
        // the client pick they already widened); crows, puppets, devices and Partygoers keep the 65-block cap.
        // 词条可为该射手与该枪放宽此容差（潜行的 Niko 持有者为 300 格，与其已放宽的客户端选靶一致）；乌鸦、皮套、
        // 设备与派对客仍按 65 格上限。
        double tolerance = SparkTraitsApi.getServerGunTargetRange(shooter, pistol.getItem(),
                SaviorRules.PISTOL_SERVER_TOLERANCE);
        ServerPlayerEntity target = null;
        if (resolved instanceof ServerPlayerEntity candidate
                && !candidate.isSpectator()
                && BlackRavenCrowHits.receiverDistance(candidate, shooter.distanceTo(candidate)) < tolerance) {
            target = candidate;
        }
        // The faction core's gun guard (GunShootPayloadReceiverMixin) drops a protected wathe:gunshoot at HEAD (no
        // click, no cooldown); the pistol does the same.
        // 阵营核心的枪击守卫（GunShootPayloadReceiverMixin）在 HEAD 丢弃受保护的 wathe:gunshoot（无点击声、无冷却）；
        // 手枪同样处理。
        if (target != null && !SaviorRules.mayAffect(shooter, target, GameConstants.DeathReasons.GUN,
                SaviorRules.PISTOL_DEATH_REASON, game)) {
            BlackRavenCrowTargets.forget(target);
            return;
        }

        // Wathe's click plays before the shot, even when nothing is hit. / Wathe 的点击声先于枪声，未命中也播放。
        world.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(),
                SparkDlcSounds.SAVIOR_PISTOL_CLICK, SoundCategory.PLAYERS, 0.5F, pitchVariation(shooter));
        if (target == null) {
            // Revolver parity for non-player ids: a puppet, a Seeker device or a Partygoer takes the hit, and the shot
            // still finishes as a recorded miss (sounds, muzzle, cooldown; no punishment, no mood).
            // 非玩家 id 与左轮一致：皮套、搜寻者设备或派对客承受命中，这一枪仍按记录的未命中收尾（音效、枪口、冷却；无惩罚、
            // 不扣理智）。
            hitWorldTarget(shooter, resolved, pistol);
        }
        // BEAR bullet tunnel, at the revolver's own anchor (an accepted shot, right before the record): eye to the
        // entry on the raw target, or the look ray on a miss, with this shot's own target tolerance. Visual only.
        // BEAR 弹道通道，位于与左轮相同的锚点（已接受的射击，紧接记录之前）：从眼睛到原始目标的进入点，未命中时沿视线，
        // 使用这一枪自身的目标容差。纯视觉。
        RangedSmokeCarve.gunShot(shooter, world.getEntityById(targetEntityId), SaviorRules.PISTOL_CLIENT_RANGE,
                tolerance);
        // A placed reality anchor on that same line breaks (owner 2026-11-27): only for an accepted shot, and only in
        // front of the first block and of the raw target. Nothing below changes.
        // 同一条弹道上已放置的现实稳定锚会被打掉（所有者 2026-11-27）：仅限已接受的射击，且必须位于第一个方块与原始目标之前。
        // 下方流程不变。
        RealityAnchorHits.gunShot(shooter, world.getEntityById(targetEntityId), SaviorRules.PISTOL_CLIENT_RANGE,
                tolerance);
        // Record the shot exactly like Wathe's revolver instead of the custom pistol id. / 按 Wathe 左轮的身份记录，不用自定义手枪 id。
        GameRecordManager.recordItemUse(shooter, Registries.ITEM.getId(WatheItems.REVOLVER), target, null);

        boolean backfired = false;
        // A crow resolved to its owner is a stand-in: its owner is killed outright, as by the knife.
        // 解析为主人的乌鸦是替身：其主人被直接击杀，与小刀一致。
        if (target != null && resolved == claimed && BodyDamageService.applies(target)) {
            shootOnThePool(shooter, target, world, game);
            BlackRavenCrowTargets.forget(target);
        } else if (target != null) {
            ShouldPunishGunShooter.PunishResult punishment =
                    ShouldPunishGunShooter.EVENT.invoker().shouldPunish(shooter, target);
            if (punishment != null && punishment.hasCustomPunishment()) {
                Scheduler.schedule(punishment::executeCustomPunishment, SaviorRules.PUNISH_DELAY_TICKS);
            } else if (SaviorRules.isGoodPlayer(target, game) && !shooter.isCreative()
                    && (punishment == null || punishment.shouldPunish())) {
                ShootInnocentPunishment policy = game.getShootInnocentPunishment();
                if (SaviorRules.isGoodPlayer(shooter, game)
                        && shooter.getRandom().nextFloat() <= game.getBackfireChance()) {
                    // The gun backfires before the bullet leaves: the target survives. / 炸膛先于子弹离膛：目标存活。
                    backfired = true;
                    GameFunctions.killPlayer(shooter, true, shooter, GameConstants.DeathReasons.GUN_BACKFIRE);
                } else {
                    Scheduler.schedule(() -> punish(shooter, game, policy), SaviorRules.PUNISH_DELAY_TICKS);
                }
            }
            if (!backfired) {
                SaviorRules.settleKill(target, shooter, SaviorRules.PISTOL_DEATH_REASON);
            }
            // A backfire leaves a crow stand-in armed; disarm it. / 炸膛会留下已装好的乌鸦替身，这里解除。
            BlackRavenCrowTargets.forget(target);
        }

        // Copied volume 5.0: the revolver shot carries far. / 复制自左轮的 5.0 音量：枪声传得很远。
        world.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(),
                SparkDlcSounds.SAVIOR_PISTOL_SHOOT, SoundCategory.PLAYERS, 5.0F, pitchVariation(shooter));
        SaviorMuzzleS2CPayload muzzle = new SaviorMuzzleS2CPayload(shooter.getUuidAsString());
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(shooter)) {
            ServerPlayNetworking.send(viewer, muzzle);
        }
        ServerPlayNetworking.send(shooter, muzzle);
        if (!shooter.isSpectator() && !creative) {
            // 10 s after every shot; a kill grants no extra cooldown. Creative mode never enters cooldown.
            // 每次射击固定 10 秒；击杀不额外增加冷却。创造模式不进入冷却。
            SaviorCooldowns.writeCooldown(shooter, pistol.getItem(), SaviorRules.PISTOL_COOLDOWN_TICKS);
        }
    }

    /**
     * The shot at a player the body-health pool covers (health mode, owner 2026-11-30): one hit of
     * {@link SaviorRules#PISTOL_SHOT_DAMAGE} on the part the shooter's look strikes, through the armour over it, from
     * the shooter's eyes, breaking through {@link SaviorRules#PISTOL_SHIELD_LAYERS_PIERCED} shield layers (the ten
     * settlements); the protections tell this weapon apart themselves by its death reason. The kill is
     * {@link SaviorRules#settleKill} itself, so a death-saver that cancels the kill is tried again as before. Every
     * friendly-fire consequence is decided before the hit, while the target is still alive, exactly as the old path
     * decides it before {@code settleKill} (the punish event, whether the target is a good player, the punishment
     * policy, whether the shooter is a good player and the backfire roll), but is carried out only after a real death
     * of the target (owner rule): the custom punishment, the backfire (which then no longer spares the target: the
     * shot has landed; it is skipped if the target's kill already took the shooter) and the scheduled shot-innocent
     * punishment. A wound, a voided or an absorbed hit costs the shooter nothing.
     * 射向部位血量池所覆盖玩家的一枪（血量模式，所有者 2026-11-30）：对射手视线击中的部位造成
     * {@link SaviorRules#PISTOL_SHOT_DAMAGE} 的一击，经过该部位的护甲，来自射手的眼睛，可击穿
     * {@link SaviorRules#PISTOL_SHIELD_LAYERS_PIERCED} 层护盾（即十次结算）；各项保护按其死因自行识别这件武器。击杀就是
     * {@link SaviorRules#settleKill} 本身，因此取消击杀的免死机制仍像以往一样被再次尝试。所有误伤后果都在这一击之前、目标仍存活
     * 时判定，与旧路径在 {@code settleKill} 之前判定完全一致（惩罚事件、目标是否为好人、惩罚策略、射手是否为好人以及走火判定），
     * 但只在目标真正死亡之后才执行（所有者规则）：自定义惩罚、走火（此时不再让目标幸免：子弹已经落下；若目标的击杀已让射手死亡
     * 则跳过）以及延后执行的误杀惩罚。造成伤势、被判无效或被吸收的一击不让射手付出任何代价。
     */
    private static void shootOnThePool(ServerPlayerEntity shooter, ServerPlayerEntity target, ServerWorld world,
                                       GameWorldComponent game) {
        ShouldPunishGunShooter.PunishResult punishment =
                ShouldPunishGunShooter.EVENT.invoker().shouldPunish(shooter, target);
        boolean custom = punishment != null && punishment.hasCustomPunishment();
        // Everything is decided while the target is still alive, in the old path's order, so a kill hook of the
        // target's death cannot change it. / 一切都在目标仍存活时按旧路径的顺序判定，目标死亡时的击杀钩子无法改变它。
        boolean innocent = !custom && SaviorRules.isGoodPlayer(target, game) && !shooter.isCreative()
                && (punishment == null || punishment.shouldPunish());
        ShootInnocentPunishment policy = innocent ? game.getShootInnocentPunishment() : null;
        boolean backfire = innocent && SaviorRules.isGoodPlayer(shooter, game)
                && shooter.getRandom().nextFloat() <= game.getBackfireChance();
        AttackOutcome outcome = BodyDamageService.land(BodyHit
                .of(target, world.getDamageSources().playerAttack(shooter), shooter, SaviorRules.PISTOL_DEATH_REASON)
                .onLook(shooter, SaviorRules.PISTOL_SHOT_DAMAGE)
                .piercing(SaviorRules.PISTOL_SHIELD_LAYERS_PIERCED)
                .onLanding(() -> world.sendEntityDamage(target, world.getDamageSources().generic()))
                .build(), () -> SaviorRules.settleKill(target, shooter, SaviorRules.PISTOL_DEATH_REASON));
        if (!custom && !backfire && !innocent) {
            return;
        }
        // At once when the target died of the shot; for a shot the target survived, on the day the target dies of the
        // bleeding it caused (owner 2026-12-02), with everything decided above: the punishments still check, when
        // they run, that the shooter is alive and carries the pistol.
        // 目标因这一枪而死时立即执行；目标承受住这一枪时，在目标因它引发的出血而死的那一天执行（所有者 2026-12-02），使用上面
        // 判定的一切：各项惩罚在执行时仍会检查射手是否存活、是否带着手枪。
        BodyConditions.whenVictimDies(outcome, shooter, target, () -> {
            if (custom) {
                Scheduler.schedule(punishment::executeCustomPunishment, SaviorRules.PUNISH_DELAY_TICKS);
            } else if (backfire) {
                // A shooter the target's kill already took is not killed again (KillPlayer.BEFORE would still be asked).
                // 已被目标的击杀带走的射手不再被击杀一次（否则 KillPlayer.BEFORE 仍会被询问）。
                if (GameFunctions.isPlayerPlayingAndAlive(shooter)) {
                    GameFunctions.killPlayer(shooter, true, shooter, GameConstants.DeathReasons.GUN_BACKFIRE);
                }
            } else {
                Scheduler.schedule(() -> punish(shooter, game, policy), SaviorRules.PUNISH_DELAY_TICKS);
            }
        });
    }

    /**
     * Shooter gates of the mod's other fire services (USEC rifle, M32A1), checked before the click: the
     * trait weapon gate, the Control Expert stun, the Seeker remote lock, Kidnapper control, an active Wraith,
     * and the Dominator rule that refuses a hand shot during a forced-shot sequence.
     * 与本模组其他开火服务（USEC 步枪、M32A1）相同的射手门槛，在点击声之前检查：词条武器门槛、控场专家眩晕、
     * 搜寻者远程锁定、绑匪操控、激活的冤魂，以及支配者强制开枪序列中拒绝亲手开枪的规则。
     */
    private static boolean refusesShooter(ServerPlayerEntity shooter, ItemStack pistol) {
        return SparkTraitsApi.blocksWeaponAction(shooter, pistol)
                || ControlExpertStun.isStunned(shooter)
                // Owner 2026-11-20 ("都行", after "检查一下吧"): the Engineer capture stun (with the Jester Moment freeze,
                // which shares its component) and the Taotie head daze refuse the shot like the Control Expert stun.
                // 所有者 2026-11-20（「检查一下吧」之后的「都行」）：工程师捕捉定身（连同共用其组件的小丑时刻定身）与饕餮头颅
                // 眩晕与控场专家眩晕一样拒绝开枪。
                || EngineerStunnedPlayerComponent.KEY.get(shooter).isStunned()
                || TaotieHeadDaze.isDazed(shooter)
                || SeekerRemoteSessionService.isLocked(shooter)
                || isKidnapped(shooter)
                || WraithStateService.isActive(shooter)
                || DominatorForcedShotGuns.refusesHandShot(shooter);
    }

    private static boolean isKidnapped(ServerPlayerEntity player) {
        return KidnapperControlComponent.KEY.get(player).isControlled();
    }

    /**
     * Non-player target, after the click and before the record, through the add-on gun entries
     * ({@code SparkRoleApi.hitGunWorldTarget} refuses items outside {@code wathe:guns}, so they are called directly):
     * a Magician puppet ends (decoy, the Magician is paid), a Seeker device breaks, and a Partygoer dies
     * (owner rule 2026-10-21). Each re-checks aim and line of sight within the revolver's 65-block cap. A Bomber drone
     * has no add-on gun entry and stays a miss.
     * 非玩家目标，在点击声之后、记录之前，经附属枪械入口处理（{@code SparkRoleApi.hitGunWorldTarget} 拒绝
     * {@code wathe:guns} 以外的物品，因此直接调用）：魔术师皮套被结束（诱饵，魔术师获得报酬），搜寻者设备被打坏，
     * 派对客死亡（所有者规则 2026-10-21）。每项都在左轮 65 格上限内复查瞄准与视线。轰炸者无人机没有附属枪械入口，
     * 仍为未命中。
     */
    private static boolean hitWorldTarget(ServerPlayerEntity shooter, @Nullable Entity entity, ItemStack pistol) {
        if (entity == null || entity instanceof PlayerEntity) {
            return false;
        }
        double max = SaviorRules.PISTOL_SERVER_TOLERANCE;
        return MagicianPuppetHits.onAddonGunShot(shooter, entity, pistol, max)
                || SeekerDeviceHits.onAddonGunShot(shooter, entity, max)
                || killPartygoer(shooter, entity, max);
    }

    private static boolean killPartygoer(ServerPlayerEntity shooter, Entity entity, double max) {
        if (!PartygoerWeaponTarget.isKillable(entity) || entity.getWorld() != shooter.getWorld()
                || shooter.distanceTo(entity) >= max) {
            return false;
        }
        Box box = entity.getBoundingBox();
        if (!SeekerDamageRules.gunAimedAndVisible(shooter.getWorld(), shooter.getEyePos(),
                shooter.getRotationVec(1.0F), max, box, box.expand(entity.getTargetingMargin()), shooter)) {
            return false;
        }
        return PartygoerWeaponTarget.killByWeapon(shooter, entity, SaviorRules.PISTOL_DEATH_REASON);
    }

    /**
     * Wathe's innocent-shooting punishment, four ticks after the shot and only on a shooter still alive in the round
     * (any holder): take the pistol; when the shooter cannot use killer features, move the Savior's planted revolver
     * into the hand (owner 2026-11-16: no ground drop, {@link SaviorRules#swapInRevolver}), clear mood, block picking
     * guns back up, and under {@code KILL_SHOOTER} also kill the shooter.
     * Wathe 的误杀惩罚，在开枪四刻后执行，且只作用于仍在对局中存活的射手（任何持有者）：收走手枪；当射手不能使用杀手功能时
     * 把救世主的预置左轮换到手上（所有者 2026-11-16：不再掉到地上，见 {@link SaviorRules#swapInRevolver}）、清空理智、禁止再拾枪，
     * 并在 {@code KILL_SHOOTER} 策略下击杀射手。
     */
    private static void punish(ServerPlayerEntity shooter, GameWorldComponent game, ShootInnocentPunishment policy) {
        if (!SaviorRules.isPunishable(shooter)
                || !SaviorRules.takeOne(shooter.getInventory(), SparkDlcItems.saviorPistol())) {
            return;
        }
        if (game.canUseKillerFeatures(shooter)) {
            return;
        }
        SaviorRules.swapInRevolver(shooter, SparkDlcItems.saviorPistol());
        ServerPlayNetworking.send(shooter, new SaviorGunDropS2CPayload());
        PlayerMoodComponent.KEY.get(shooter).setMood(0.0F);
        game.addToPreventGunPickup(shooter);
        if (SaviorRules.isGoodPlayer(shooter, game) && policy == ShootInnocentPunishment.KILL_SHOOTER) {
            GameFunctions.killPlayer(shooter, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
        }
    }

    private static float pitchVariation(ServerPlayerEntity player) {
        return 1.0F + player.getRandom().nextFloat() * 0.1F - 0.05F;
    }
}
