package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastService;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.entity.PartygoerEntity;
import dev.caecorthus.sparkdlc.item.ninja.NinjaKnifeItem;
import dev.caecorthus.sparkdlc.role.NonPlayerTargetWeapons;
import dev.caecorthus.sparkdlc.role.killer.bomber.TimedBombService;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneHitGeometry;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneWeaponHits;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneWeaponRules;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenRules;
import dev.caecorthus.sparkdlc.role.killer.silencer.SilencerQuietService;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRuntimeComponent;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionShellType;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastCover;
import dev.caecorthus.sparkdlc.role.neutral.vulture.revolver.StandardRevolverItem;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.bomber.BomberPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One entry per LETHAL weapon path that must also kill a Partygoer in one hit (owner rule 2026-10-21: anything that can
 * kill a player kills it; fists, tasers, shriek guns, the Wathe knife's left click, potions... never do). The lethal-only
 * twin of {@link DroneWeaponHits}: every accepted hit ends in {@link PartygoerService#killByWeapon} with the weapon's own
 * death reason. Rays are nearest-wins against the player target AND Bomber drones (whose own hooks run unchanged when no
 * Partygoer is strictly nearer); client-picked hits are re-validated on the server (weapon, distance, aim, sight).
 * 每条致命武器路径一个入口，这些路径也必须一击打死派对客（主人规则 2026-10-21：任何能杀死玩家的东西都能打死它；拳头、电击枪、
 * 啸音铳、Wathe 刀左键、药水……永远不能）。是 {@link DroneWeaponHits} 的“仅致命”孪生类：所有被接受的命中都以武器自身的死因汇入
 * {@link PartygoerService#killByWeapon}。射线对玩家目标与炸弹客无人机都遵循“最近者命中”（没有严格更近的派对客时，无人机自身钩子
 * 原样执行）；由客户端选定的命中会在服务端重新校验（武器、距离、瞄准、视线）。
 *
 * <p>Entry points (callers): Wathe bat (left-click callback, {@link DroneWeaponHits#PHASE}), Wathe revolver/derringer,
 * knife stab, NoellesRoles Demon Hunter pistol and throwing axe, the shuriken (the drone mixins), Wathe grenade /
 * M67 / bomb drone blasts, Serial Killer pistols, Undercover tomahawk, the kunai ({@code DroneWeaponHits}),
 * NoellesRoles timed bomb, poison needle and poison gas (own mixins), the hit-hub seams (called by
 * {@code SeekerDeviceHits} and {@code MagicianPuppetHits} at the head of their entries).
 * 入口（调用方）：Wathe 球棒（左键回调，PHASE 阶段）、Wathe 左轮/德林加、刀刺、NoellesRoles 猎魔枪与飞斧、手里剑
 * （无人机 mixin）、Wathe 手雷 / M67 / 炸弹无人机爆炸、连环杀手手枪、卧底战术斧、苦无（DroneWeaponHits）、
 * NoellesRoles 定时炸弹、毒针与毒气（各自的 mixin）、命中枢纽接缝（由 {@code SeekerDeviceHits} 与
 * {@code MagicianPuppetHits} 在其入口开头调用）。</p>
 */
public final class PartygoerWeaponHits {
    /**
     * Thrown weapons with their own player-only (lethal) hit logic that also kill a Partygoer on contact; optional
     * entries, e.g. the shuriken. Lethal only: unlike the drone tag, nothing non-lethal may join it.
     * 自带只认玩家（致命）命中逻辑、接触派对客时也应将其击杀的投掷武器；条目可选，如手里剑。仅限致命武器：与无人机标签不同，
     * 不致命的东西不得加入。
     */
    public static final TagKey<EntityType<?>> PARTYGOER_KILLING_PROJECTILES =
            TagKey.of(RegistryKeys.ENTITY_TYPE, SparkDLC.id("partygoer_killing_projectiles"));
    private static boolean registered;

    private PartygoerWeaponHits() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Same phase as the drone's left-click hook (ordered by DroneWeaponHits after the lock phases, before default):
        // only the Wathe bat answers here; every other item PASSes to its own handler (tomahawk, ceremonial sword...).
        // 与无人机左键钩子同一阶段（由 DroneWeaponHits 排在锁定阶段之后、默认阶段之前）：这里只处理 Wathe 球棒；
        // 其余物品一律 PASS，交给各自的处理器（战术斧、仪礼剑……）。
        AttackEntityCallback.EVENT.register(DroneWeaponHits.PHASE, PartygoerWeaponHits::onAttack);
    }

    // ---- Wathe bat (left click, both sides) / Wathe 球棒（左键，两端） ----

    /**
     * Wathe kills a player with a fully charged bat inside its player-only {@code PlayerEntity#attack} wrapper, which
     * drops any other target, so the bat is handled here. Client: SUCCESS makes Fabric send the attack packet and resets
     * the local charge exactly when the server will. Server: a full charge kills ({@code wathe:bat}), with Wathe's hit
     * sound unless the Silencer's quiet bat is swinging.
     * Wathe 在只认玩家的 PlayerEntity#attack 包装中用蓄满的球棒击杀玩家，会丢弃其他目标，因此球棒在此处理。客户端：SUCCESS 让 Fabric
     * 发送攻击包，并在服务端会重置时同步重置本地蓄力。服务端：蓄满即击杀（wathe:bat），静语者的静音球棒之外播放 Wathe 命中声。
     */
    static ActionResult onAttack(PlayerEntity player, World world, Hand hand, Entity entity,
                                 @Nullable EntityHitResult hitResult) {
        if (!(entity instanceof PartygoerEntity partygoer) || player == null || player.isSpectator()
                || hand != Hand.MAIN_HAND || !player.getMainHandStack().isOf(WatheItems.BAT)
                || !PartygoerHitGeometry.isTargetable(partygoer)) {
            return ActionResult.PASS;
        }
        if (world.isClient()) {
            if (PartygoerWeaponRules.fullyCharged(player.getAttackCooldownProgress(0.5F))) {
                player.resetLastAttackedTicks();
            }
            return ActionResult.SUCCESS;
        }
        return player instanceof ServerPlayerEntity attacker && onBat(attacker, partygoer, player.getMainHandStack())
                ? ActionResult.SUCCESS : ActionResult.FAIL;
    }

    private static boolean onBat(ServerPlayerEntity attacker, PartygoerEntity partygoer, ItemStack bat) {
        if (!mayKill(attacker) || partygoer.getWorld() != attacker.getWorld()
                || SparkTraitsApi.blocksWeaponAction(attacker, bat)
                || !PartygoerWeaponRules.fullyCharged(attacker.getAttackCooldownProgress(0.5F))
                // Vanilla checks reach only; re-check it and line of sight. / 原版只查距离，补查距离与视线。
                || !PartygoerHitGeometry.inMeleeReach(attacker, partygoer, PartygoerWeaponRules.MELEE_REACH)) {
            return false;
        }
        attacker.resetLastAttackedTicks();
        double x = partygoer.getX();
        double y = partygoer.getEyeY();
        double z = partygoer.getZ();
        if (!PartygoerService.killByWeapon(attacker, partygoer, GameConstants.DeathReasons.BAT)) {
            return false;
        }
        if (!SilencerQuietService.shouldSilenceWatheBat(attacker)) {
            attacker.getServerWorld().playSound(null, x, y, z, WatheSounds.ITEM_BAT_HIT, SoundCategory.PLAYERS,
                    3.0F, 1.0F);
        }
        return true;
    }

    // ---- Undercover tomahawk (called by UndercoverTomahawkService) / 卧底战术斧 ----

    /**
     * The tomahawk's holder (a living holder; an Undercover only in stage 2), charge and cooldown gates were applied by {@code UndercoverTomahawkService}; this adds the
     * shared attacker gate, the trait weapon gate and reach + sight. No 小脑: a Partygoer is never an innocent.
     * 战术斧的持有者（存活的持有者；卧底须在第二阶段）、蓄力与冷却门槛已由 UndercoverTomahawkService 检查；这里补上通用攻击者门槛、词条武器门槛与距离和视线。
     * 不会小脑：派对客永远不是好人。
     */
    public static boolean onTomahawk(ServerPlayerEntity attacker, PartygoerEntity partygoer, ItemStack tomahawk,
                                     Identifier deathReason) {
        return mayKill(attacker) && partygoer.getWorld() == attacker.getWorld()
                && PartygoerHitGeometry.isTargetable(partygoer)
                && !SparkTraitsApi.blocksWeaponAction(attacker, tomahawk)
                && PartygoerHitGeometry.inMeleeReach(attacker, partygoer, PartygoerWeaponRules.TOMAHAWK_REACH)
                && PartygoerService.killByWeapon(attacker, partygoer, deathReason);
    }

    // ---- Wathe knife right-click stab / Wathe 刀右键刺击 ----

    /**
     * Server stab receiver for a Partygoer id (every knife path sends Wathe's stab payload: the charged release, the
     * Veteran / Coroner instant stabs, the Silencer's quiet knife). Same checks as a drone stab, then the knife cooldown
     * a real stab costs (none for the Veteran / instant-knife Coroner disguise); no Veteran stab use is consumed.
     * 派对客 id 的服务端刀刺接收（所有刀路径都发送 Wathe 刀刺包：蓄力释放、老兵 / 验尸官瞬刺、静语者静音刀）。校验与刺无人机相同，
     * 之后按真实刺杀付出刀冷却（老兵 / 验尸官瞬刀伪装没有冷却）；不消耗老兵刺杀次数。
     */
    public static void onKnifeStab(ServerPlayerEntity attacker, PartygoerEntity partygoer) {
        if (attacker == null || attacker.isSpectator() || partygoer.getWorld() != attacker.getWorld()
                || !mayKill(attacker) || NonPlayerTargetWeapons.noellesRolesBlocksStab(attacker)
                || !PartygoerHitGeometry.isTargetable(partygoer)) {
            return;
        }
        Hand hand = NonPlayerTargetWeapons.knifeHand(attacker);
        if (hand == null) {
            return;
        }
        ItemStack knife = attacker.getStackInHand(hand);
        if (attacker.getItemCooldownManager().isCoolingDown(knife.getItem())
                || SparkTraitsApi.blocksWeaponAction(attacker, knife)
                || !PartygoerHitGeometry.inMeleeReach(attacker, partygoer,
                PartygoerWeaponRules.KNIFE_RANGE + PartygoerWeaponRules.KNIFE_REACH_TOLERANCE)) {
            return;
        }
        if (PartygoerService.killByWeapon(attacker, partygoer, GameConstants.DeathReasons.KNIFE)) {
            attacker.swingHand(hand, true);
            NonPlayerTargetWeapons.applyKnifeStabCooldown(attacker, knife);
        }
    }

    // ---- Client-picked guns / 客户端选目标的枪械 ----

    /**
     * Wathe revolver/derringer receiver at its {@code recordItemUse} anchor (after Wathe's own gates). A Partygoer id
     * never resolves to Wathe's player target, so Wathe then finishes the shot as a miss (sounds, derringer spent,
     * cooldown, no innocent penalty).
     * Wathe 左轮/德林加接收器的 recordItemUse 锚点（位于 Wathe 自身门槛之后）。派对客 id 永远不会被 Wathe 解析为玩家目标，
     * 因此 Wathe 随后按未命中完成这一枪（音效、德林加用尽、冷却、无误伤惩罚）。
     */
    public static void onGunShot(ServerPlayerEntity shooter, @Nullable Entity target) {
        if (shooter == null || !(target instanceof PartygoerEntity partygoer)) {
            return;
        }
        ItemStack gun = shooter.getMainHandStack();
        if (gun.isOf(WatheItems.REVOLVER) || gun.isOf(WatheItems.DERRINGER)
                || StandardRevolverItem.isStandardRevolver(gun)) {
            killTargeted(shooter, partygoer, GameConstants.DeathReasons.GUN, PartygoerWeaponRules.GUN_MAX_DISTANCE);
        }
    }

    /**
     * NoellesRoles Demon Hunter pistol (after its pistol, cooldown and bullet checks). A Partygoer is a monster: no
     * Jester / frenzy rule. True = killed; the caller then resolves the target to null so NoellesRoles runs its miss path.
     * NoellesRoles 猎魔枪（位于其手持、冷却与子弹检查之后）。派对客是怪物：不适用小丑 / 疯魔规则。返回 true 表示已击杀，调用方随后把
     * 目标解析为 null，让 NoellesRoles 走未命中流程。
     */
    public static boolean onDemonHunterShot(ServerPlayerEntity shooter, @Nullable Entity target) {
        return shooter != null && target instanceof PartygoerEntity partygoer
                && killTargeted(shooter, partygoer, Noellesroles.DEATH_REASON_DEMON_HUNTER,
                PartygoerWeaponRules.GUN_MAX_DISTANCE);
    }

    /**
     * Serial Killer pistol (its service already checked the shooter, pistol, cooldown and Last Escape): a claimed
     * Partygoer id dies ({@code wathe:gun}); the shot is then finished as a recorded miss.
     * 连环杀手手枪（其服务已检查射手、手枪、冷却与脱险）：声明的派对客 id 被击杀（wathe:gun）；这一枪随后按空枪记录。
     */
    public static boolean onSerialPistolShot(ServerPlayerEntity shooter, @Nullable Entity target, double maxDistance) {
        return shooter != null && target instanceof PartygoerEntity partygoer
                && killTargeted(shooter, partygoer, GameConstants.DeathReasons.GUN, maxDistance);
    }

    private static boolean killTargeted(ServerPlayerEntity shooter, PartygoerEntity partygoer, Identifier deathReason,
                                        double maxDistance) {
        if (!mayKill(shooter) || partygoer.getWorld() != shooter.getWorld()
                || !PartygoerHitGeometry.isTargetable(partygoer)
                || shooter.distanceTo(partygoer) >= maxDistance
                || !PartygoerHitGeometry.gunAimedAndVisible(shooter.getWorld(), shooter.getEyePos(),
                shooter.getRotationVec(1.0F), maxDistance, partygoer, shooter)) {
            return false;
        }
        return PartygoerService.killByWeapon(shooter, partygoer, deathReason);
    }

    // ---- Use item: kunai (called first by DroneWeaponHits) / 使用物品：苦无 ----

    /**
     * Kunai: its own use is a server raycast that only sees players, so a Partygoer strictly nearer than the player it
     * would hit (and than any drone on the ray) dies here; the kunai's use never runs, its kill cooldown applies.
     * False leaves the drone check and the kunai untouched.
     * 苦无：其使用是只看玩家的服务端射线，因此严格比其将命中的玩家（以及射线上任何无人机）更近的派对客在此被击杀；苦无本身不再执行，
     * 并计入其击杀冷却。返回 false 时无人机检查与苦无原样执行。
     */
    public static boolean onKunai(ServerPlayerEntity user, Hand hand, ItemStack kunai) {
        if (!mayKill(user) || user.getItemCooldownManager().isCoolingDown(kunai.getItem())
                || SparkTraitsApi.blocksWeaponAction(user, kunai)) {
            return false;
        }
        double range = NinjaKnifeItem.MAX_RANGE;
        HitResult aimed = ProjectileUtil.getCollision(user, entity -> entity instanceof ServerPlayerEntity victim
                && victim != user && GameFunctions.isPlayerAliveAndSurvival(victim), range);
        if (!killNearestOnLook(user, range, aimed instanceof EntityHitResult hit ? hit.getEntity() : null,
                SparkDlcDeathReasons.NINJA_KNIFE_KILL, true)) {
            return false;
        }
        user.swingHand(hand, true);
        user.getItemCooldownManager().set(kunai.getItem(), NinjaKnifeItem.KNIFE_COOLDOWN_TICKS);
        return true;
    }

    // ---- Projectiles / 投射物 ----

    /**
     * Tagged thrown weapon (the shuriken, whose own hit logic only kills players) met a Partygoer (server): kill
     * it and stop the projectile. True = handled.
     * 带标签的投掷武器（手里剑，其命中逻辑只杀玩家）命中派对客（服务端）：将其击杀并让投射物停下。返回 true 表示已处理。
     */
    public static boolean onTaggedProjectileHit(ProjectileEntity projectile, PartygoerEntity partygoer) {
        Entity owner = projectile.getOwner();
        if (projectile.getWorld().isClient() || !projectile.getType().isIn(PARTYGOER_KILLING_PROJECTILES)
                || !PartygoerHitGeometry.targetableBy(owner, partygoer)) {
            return false;
        }
        Identifier reason = projectile.getType() == SparkDlcEntities.ninjaShuriken()
                ? SparkDlcDeathReasons.NINJA_SHURIKEN_KILL
                : projectile.getType() == SparkDlcEntities.throwingKnife()
                ? SparkDlcDeathReasons.THROWING_KNIFE
                : GameConstants.DeathReasons.GENERIC;
        if (!PartygoerService.killByWeapon(owner instanceof ServerPlayerEntity player ? player : null, partygoer,
                reason)) {
            return false;
        }
        projectile.discard();
        return true;
    }

    /**
     * NoellesRoles throwing axe segment for this tick: it pierces, so every Partygoer it enters before the first block
     * (and before the drone that stops it, {@code cutSquared}) dies and the axe keeps flying.
     * NoellesRoles 飞斧本刻路径：飞斧会贯穿，因此它在第一个方块之前（以及挡住它的无人机 cutSquared 之前）进入的每只派对客都被击杀，
     * 飞斧继续飞行。
     */
    public static void onThrowingAxeSweep(Entity axe, @Nullable Entity thrower, Vec3d from, Vec3d to,
                                          double cutSquared) {
        if (axe == null || from == null || to == null || axe.getWorld().isClient()) {
            return;
        }
        Vec3d end = DroneHitGeometry.clipToBlocks(axe.getWorld(), from, to, axe);
        ServerPlayerEntity attacker = thrower instanceof ServerPlayerEntity player ? player : null;
        for (PartygoerHitGeometry.PartygoerHit hit : PartygoerHitGeometry.allBefore(axe.getWorld(), from, end,
                cutSquared, thrower)) {
            PartygoerService.killByWeapon(attacker, hit.partygoer(), Noellesroles.DEATH_REASON_THROWING_AXE);
        }
    }

    // ---- Blasts / 爆炸 ----

    /** Wathe grenade or M67 blast centred on the grenade (after its own kills). / Wathe 手雷或 M67 爆炸（在其自身击杀之后）。 */
    public static void onGrenadeBlast(ServerWorld world, Entity grenade, double radius,
                                      @Nullable ServerPlayerEntity thrower) {
        if (world != null && grenade != null) {
            onBlast(world, grenade.getBoundingBox().getCenter(), radius, grenade, thrower,
                    GameConstants.DeathReasons.GRENADE);
        }
    }

    /**
     * Every Partygoer caught in a blast dies with {@code deathReason} (feet or centre inside the sphere, and the shared
     * blast cover lets the blast reach it). Collected first so one kill never changes the set seen by the rest.
     * 爆炸范围内的每只派对客都以 deathReason 死亡（脚下或中心位于球内，且共用爆炸遮挡判定能波及）。先收集，避免一次击杀影响其余判定。
     */
    public static void onBlast(ServerWorld world, Vec3d center, double radius, @Nullable Entity context,
                               @Nullable ServerPlayerEntity cause, Identifier deathReason) {
        if (world == null || center == null || !(radius > 0.0) || !Double.isFinite(radius)) {
            return;
        }
        Box search = new Box(center, center).expand(radius + 2.0);
        GrenadeBlastService.TargetCover cover = GrenadeBlastService.targetCover(world, center, radius, context);
        List<PartygoerEntity> caught = world.getEntitiesByClass(PartygoerEntity.class, search,
                partygoer -> PartygoerHitGeometry.isTargetable(partygoer)
                        && PartygoerHitGeometry.caughtInBlast(cover, center, radius, partygoer));
        for (PartygoerEntity partygoer : caught) {
            PartygoerService.killByWeapon(cause, partygoer, deathReason);
        }
    }

    // ---- NoellesRoles timed bomb, poison needle, poison gas / NoellesRoles 定时炸弹、毒针、毒气 ----

    /**
     * Timed bomb right-clicked on a Partygoer (server; the HEAD of {@code TimedBombItem#useOnEntity}, before its
     * players-only filter). The bomb would kill whoever carries it, so it goes off at once: a Bomber (or the Coroner's
     * Bomber disguise) spends the bomb; a carrier with a beeping bomb is rid of it. Null = leave NoellesRoles alone.
     * 对派对客右键使用定时炸弹（服务端；TimedBombItem#useOnEntity 的 HEAD，早于其只认玩家的过滤）。炸弹会炸死携带者，因此立即爆炸：
     * 炸弹客（或验尸官的炸弹客伪装）消耗这颗炸弹；携带滴答炸弹的人则就此脱手。返回 null 表示不干预 NoellesRoles。
     */
    public static @Nullable ActionResult onTimedBomb(PlayerEntity user, ItemStack stack, PartygoerEntity partygoer) {
        if (!(user instanceof ServerPlayerEntity bomber) || !mayKill(bomber)
                || bomber.getItemCooldownManager().isCoolingDown(stack.getItem())
                || !PartygoerHitGeometry.targetableBy(bomber, partygoer)) {
            return null;
        }
        BomberPlayerComponent carried = BomberPlayerComponent.KEY.get(bomber);
        if (carried.isBeeping()) {
            if (!carried.hasBomb() || !PartygoerService.killByWeapon(bomber, partygoer,
                    Noellesroles.DEATH_REASON_BOMB)) {
                return null;
            }
            // Handed on to a Partygoer: clear the carrier's bomb state and item. / 交给派对客：清除携带者的炸弹状态与物品。
            carried.reset();
            // reset() cleared the item's cooldown: show the rest of the plant deadline again.
            // reset() 清除了物品冷却：重新显示剩余的放置截止时间。
            TimedBombService.restorePlantCooldown(bomber);
            return ActionResult.CONSUME;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(bomber.getWorld());
        if (!game.isRole(bomber, Noellesroles.BOMBER) && !CoronerService.hasBomberDisguise(bomber)) {
            return null;
        }
        if (TimedBombService.plantCoolingDown(bomber)) {
            // Still inside the 20 s plant deadline. / 仍在 20 秒放置截止时间内。
            return null;
        }
        if (!PartygoerService.killByWeapon(bomber, partygoer, Noellesroles.DEATH_REASON_BOMB)) {
            return null;
        }
        stack.decrementUnlessCreative(1, bomber);
        // Planting on a Partygoer is a use like planting on a player: 20 s item cooldown (owner 2026-12-14). No player
        // is attached, so nothing is paid for it.
        // 放到派对客身上与放到玩家身上一样是一次使用：物品冷却 20 秒（所有者 2026-12-14）。没有玩家被装上炸弹，因此不付钱。
        TimedBombService.afterUse(bomber);
        return ActionResult.CONSUME;
    }

    /**
     * Poison needle right-clicked on a Partygoer (HEAD of {@code PoisonNeedleItem#useOnEntity}). Client: swing like a
     * stab on a player. Server: a Poisoner (or the Coroner's Poisoner disguise) kills it at once ({@code wathe:poison})
     * and the needle cools down 45 s. Null = leave NoellesRoles alone.
     * 对派对客右键使用毒针（PoisonNeedleItem#useOnEntity 的 HEAD）。客户端：与刺玩家一样挥手。服务端：毒师（或验尸官的毒师伪装）立即
     * 将其毒死（wathe:poison），毒针冷却 45 秒。返回 null 表示不干预 NoellesRoles。
     */
    public static @Nullable ActionResult onPoisonNeedle(PlayerEntity user, Item needle, PartygoerEntity partygoer) {
        if (user == null || user.getItemCooldownManager().isCoolingDown(needle)
                || !PartygoerHitGeometry.targetableBy(user, partygoer)) {
            return null;
        }
        if (user.getWorld().isClient()) {
            return ActionResult.SUCCESS;
        }
        if (!(user instanceof ServerPlayerEntity poisoner) || !mayKill(poisoner)) {
            return null;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(poisoner.getWorld());
        if (!game.isRole(poisoner, Noellesroles.POISONER) && !CoronerService.hasPoisonerDisguise(poisoner)) {
            return null;
        }
        if (!PartygoerService.killByWeapon(poisoner, partygoer, GameConstants.DeathReasons.POISON)) {
            return null;
        }
        poisoner.getItemCooldownManager().set(needle, PartygoerWeaponRules.POISON_NEEDLE_COOLDOWN_TICKS);
        return ActionResult.SUCCESS;
    }

    /**
     * NoellesRoles poison gas cloud tick (server, cloud alive): a Partygoer whose box touches a gas block dies at once
     * ({@code wathe:poison}), credited to the cloud's owner when online. Same block test as the cloud's player check.
     * NoellesRoles 毒气云每刻（服务端，云仍存在）：碰撞箱接触毒气方块的派对客立即死亡（wathe:poison），主人在线时记在主人头上。
     * 方块判定与毒气云对玩家的判定相同。
     */
    public static void onPoisonGasTick(ServerWorld world, @Nullable Set<BlockPos> gasBlocks, @Nullable UUID ownerUuid) {
        if (world == null || gasBlocks == null || gasBlocks.isEmpty()) {
            return;
        }
        ServerPlayerEntity owner = null;
        boolean ownerResolved = false;
        for (PartygoerEntity partygoer : PartygoerService.live(world)) {
            if (!PartygoerHitGeometry.isTargetable(partygoer) || !inGas(partygoer.getBoundingBox(), gasBlocks)) {
                continue;
            }
            if (!ownerResolved) {
                ownerResolved = true;
                owner = ownerUuid == null ? null : world.getServer().getPlayerManager().getPlayer(ownerUuid);
            }
            PartygoerService.killByWeapon(owner, partygoer, GameConstants.DeathReasons.POISON);
        }
    }

    private static boolean inGas(Box box, Set<BlockPos> gasBlocks) {
        for (int x = MathHelper.floor(box.minX); x <= MathHelper.floor(box.maxX); x++) {
            for (int y = MathHelper.floor(box.minY); y <= MathHelper.floor(box.maxY); y++) {
                for (int z = MathHelper.floor(box.minZ); z <= MathHelper.floor(box.maxZ); z++) {
                    if (gasBlocks.contains(new BlockPos(x, y, z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ---- Hit-hub seams (called by the hit hubs) / 命中枢纽接缝（由命中枢纽调用） ----

    /**
     * Hunter shotgun ({@code SeekerDeviceHits.onShotgunFired}): a Partygoer strictly nearer than the target and any drone
     * dies ({@code wathe:gun}); true = absorbed, the caller hits nobody.
     * 猎人猎枪：严格近于目标与任何无人机的派对客死亡（wathe:gun）；返回 true 表示已吸收，调用方不再命中任何人。
     */
    public static boolean onShotgun(@Nullable PlayerEntity shooter, @Nullable PlayerEntity target,
                                              double range) {
        return shooter instanceof ServerPlayerEntity user && !PartygoerCarry.isCarried(user)
                && killNearestOnLook(user, range, target, GameConstants.DeathReasons.GUN, true);
    }

    /**
     * Black Raven feather blade ({@code onFeatherBladeFired}, called before the Black Raven check): the
     * blade's mark kills after 20 s, so a nearer Partygoer dies at once ({@code wathe:knife}) and the blade cools down as
     * after a mark. True = absorbed (the caller then marks nobody and sets no cooldown itself).
     * 黑鸦羽刃（onFeatherBladeFired 在黑羽鸦身份检查之前调用）：羽刃的标记 20 秒后致死，因此更近的派对客立即死亡
     * （wathe:knife），羽刃与标记后一样进入冷却。返回 true 表示已吸收（调用方随后不标记任何人，也不自行设冷却）。
     */
    public static boolean onFeatherBlade(@Nullable ServerPlayerEntity user, @Nullable PlayerEntity target,
                                                   double range) {
        if (user == null || !mayKill(user) || !hasRole(user, BlackRavenRules.ROLE_ID)) {
            return false;
        }
        Item blade = heldItem(user, SparkDlcItems.featherBlade());
        if (blade == null || !killNearestOnLook(user, range, target, GameConstants.DeathReasons.KNIFE, true)) {
            return false;
        }
        user.getItemCooldownManager().set(blade, BlackRavenRules.FEATHER_COOLDOWN_TICKS);
        return true;
    }

    /**
     * 狮身豪 (Sphinx Hao) hand-gun fist ({@code SeekerDeviceHits.onSphinxHaoFistFired}, called by the fist shot
     * after it picked its rewound target): a lethal straight hitscan, so a Partygoer strictly nearer than the target and
     * any drone dies with the fist's own reason ({@code sparkdlc:sphinx_hao_fist}). True = absorbed, the caller hits
     * nobody (the caller then settles the shot as "not a kill").
     * 狮身豪“手”枪铁拳（铁拳射击在选出回溯目标后调用 onSphinxHaoFistFired）：致命的直线即时射线，因此严格近于目标
     * 与任何无人机的派对客以铁拳自身死因（sparkdlc:sphinx_hao_fist）死亡。返回 true 表示已吸收，调用方不再命中任何人
     * （调用方随后按“未击杀”结算这一枪）。
     */
    public static boolean onSphinxHaoFist(@Nullable ServerPlayerEntity shooter, @Nullable PlayerEntity target,
                                                    double range) {
        return shooter != null && mayKill(shooter) && killNearestOnLook(shooter, range, target,
                SparkDlcDeathReasons.SPHINX_HAO_FIST, true);
    }

    /**
     * Sniper M1903A4 ({@code SeekerDeviceHits.onM1903A4Fired}, called once per shot with the full 50-block range): a
     * lethal straight hitscan like a revolver shot, so a Partygoer strictly nearer than the target and any drone dies
     * with Wathe's gunshot reason ({@code wathe:gun_shot}, the rifle's own reason). True = absorbed, the caller hits
     * nobody.
     * 狙击手 M1903A4（每发调用一次 onM1903A4Fired，传入完整 50 格射程）：与左轮相同的致命直线即时射线，因此严格近于
     * 目标与任何无人机的派对客以 Wathe 枪击死因（wathe:gun_shot，即该步枪自身死因）死亡。返回 true 表示已吸收，调用方不再命中任何人。
     */
    public static boolean onM1903A4(@Nullable ServerPlayerEntity shooter, @Nullable PlayerEntity target,
                                              double range) {
        return shooter != null && mayKill(shooter)
                && killNearestOnLook(shooter, range, target, GameConstants.DeathReasons.GUN, true);
    }

    /**
     * Time Stealer clock ({@code onClockFired}, reached only when a player was aimed): a nearer Partygoer takes the
     * curse, which kills, so it dies now ({@code sparkdlc:time_stolen}); true = absorbed, and the caller then starts
     * the clock's cooldown itself. Drones never stop the clock, so they are not measured.
     * 窃时者时钟（onClockFired，仅在瞄准到玩家时才会调用）：更近的派对客承受会致死的诅咒，因此立即死亡（sparkdlc:time_stolen）；
     * 返回 true 表示已吸收，调用方随后自行开始时钟冷却。无人机从不挡下时钟，因此不参与测量。
     */
    public static boolean onClock(@Nullable ServerPlayerEntity user, @Nullable PlayerEntity target,
                                            double range) {
        return user != null && !PartygoerCarry.isCarried(user)
                && killNearestOnLook(user, range, target, SparkDlcDeathReasons.TIME_STOLEN, false);
    }

    /**
     * Murderous Witch death ray (piercing): every Partygoer before {@code cutDistance} (the ray already cut at the
     * nearest drone) dies; the ray goes on. / 杀意魔女死光（穿透）：cutDistance（已在最近的无人机处截断）之前的每只派对客都死亡；
     * 射线继续前进。
     */
    public static void onDeathRay(@Nullable ServerPlayerEntity user, @Nullable Vec3d start,
                                            @Nullable Vec3d direction, double cutDistance) {
        if (user == null || start == null || direction == null || !(cutDistance > 0.0)
                || !Double.isFinite(cutDistance) || direction.lengthSquared() == 0.0
                || PartygoerCarry.isCarried(user)) {
            return;
        }
        Vec3d end = start.add(direction.normalize().multiply(cutDistance));
        Identifier reason = SparkDlcDeathReasons.PIERCED_BY_RAY;
        for (PartygoerHitGeometry.PartygoerHit hit : PartygoerHitGeometry.allBefore(user.getWorld(), start, end,
                Double.POSITIVE_INFINITY, user)) {
            PartygoerService.killByWeapon(user, hit.partygoer(), reason);
        }
    }

    /**
     * Potion launcher backblast lane: a Partygoer strictly nearer than {@code reach} (the victim's distance, or the lane
     * length) and than any drone takes it ({@code sparkdlc:potion_backblast}). True = absorbed.
     * 炮筒尾焰通道：严格近于 reach（受害者距离或通道长度）且近于任何无人机的派对客承受尾焰（sparkdlc:potion_backblast）。
     */
    public static boolean onBackblast(@Nullable ServerPlayerEntity gunner, @Nullable Vec3d start,
                                                @Nullable Vec3d direction, double reach) {
        if (gunner == null || start == null || direction == null || !(reach > 0.0) || !Double.isFinite(reach)
                || direction.lengthSquared() == 0.0 || PartygoerCarry.isCarried(gunner)) {
            return false;
        }
        Vec3d end = DroneHitGeometry.clipToBlocks(gunner.getWorld(), start,
                start.add(direction.normalize().multiply(reach)), gunner);
        return killNearestOnSegment(gunner, start, end, reach * reach,
                SparkDlcDeathReasons.POTION_BACKBLAST, true);
    }

    /**
     * USEC sniper rifle match shot ({@code onUsecRifleFired}): walks the bullet's polyline (already bent and cut by the
     * rifle) and lets the first Partygoer OR drone it enters strictly before {@code reach} win. Only a Partygoer win
     * acts here (it dies, {@code wathe:gun}, and its path distance is returned); a drone win returns {@code reach}
     * unchanged so the drone hook breaks it exactly as before.
     * USEC 狙击步枪对局射击：沿子弹折线（已由步枪处理下坠与截断）遍历，让其在 reach 之前严格先进入的第一只派对客或第一架无人机
     * 获胜。只有派对客获胜时在此处理（其死亡，wathe:gun，并返回其路径距离）；无人机获胜时原样返回 reach，由无人机钩子照旧击毁。
     */
    public static double onUsecRifle(@Nullable ServerPlayerEntity shooter, @Nullable List<Vec3d> path,
                                               double reach) {
        if (shooter == null || path == null || path.size() < 2 || !(reach > 0.0) || !Double.isFinite(reach)
                || shooter.getWorld().isClient() || !GameWorldComponent.KEY.get(shooter.getWorld()).isRunning()
                || PartygoerCarry.isCarried(shooter)) {
            return reach;
        }
        World world = shooter.getWorld();
        double[] lengths = new double[path.size() - 1];
        for (int index = 0; index < lengths.length; index++) {
            Vec3d from = path.get(index);
            Vec3d to = path.get(index + 1);
            lengths[index] = from == null || to == null ? Double.NaN : from.distanceTo(to);
        }
        PartygoerHitGeometry.PartygoerHit[] winner = new PartygoerHitGeometry.PartygoerHit[1];
        double distance = DroneWeaponRules.firstPathEntry(lengths, reach, (index, cut) -> {
            Vec3d from = path.get(index);
            Vec3d to = path.get(index + 1);
            Vec3d end = cut < lengths[index] ? from.add(to.subtract(from).multiply(cut / lengths[index])) : to;
            PartygoerHitGeometry.PartygoerHit hit = PartygoerHitGeometry.nearest(world, from, end, cut * cut, shooter);
            double partygoer = hit == null ? -1.0 : hit.distanceSquared();
            double drone = PartygoerHitGeometry.droneDistanceSquared(world, from, end, cut * cut);
            winner[0] = PartygoerWeaponRules.partygoerWins(partygoer, cut * cut, drone) ? hit : null;
            return PartygoerWeaponRules.firstEntryDistance(partygoer, drone);
        });
        // The walk stops at the accepted probe, so winner[0] is that segment's Partygoer (null when a drone won).
        // 遍历止于被接受的探测，winner[0] 即该段的派对客（无人机获胜时为 null）。
        if (!(distance >= 0.0) || winner[0] == null
                || !PartygoerService.killByWeapon(shooter, winner[0].partygoer(), GameConstants.DeathReasons.GUN)) {
            return reach;
        }
        return distance;
    }

    /**
     * Witch Maiden crimson wither skull ({@code MagicianPuppetHits.onCrimsonSkullHit}, reached for a non-player entity
     * hit): a Partygoer dies ({@code sparkdlc:crimson_wither_skull}); true = the skull is spent there.
     * 魔女少女的猩红凋零头颅（对非玩家实体命中时调用）：派对客死亡（sparkdlc:crimson_wither_skull）；返回 true 表示头颅就此消耗。
     */
    public static boolean onCrimsonSkullHit(@Nullable Entity skull, @Nullable Entity owner,
                                            @Nullable EntityHitResult hit) {
        if (skull == null || hit == null || skull.getWorld().isClient()
                || !(hit.getEntity() instanceof PartygoerEntity partygoer)
                || !PartygoerHitGeometry.targetableBy(owner, partygoer)) {
            return false;
        }
        return PartygoerService.killByWeapon(owner instanceof ServerPlayerEntity player ? player : null, partygoer,
                SparkDlcDeathReasons.CRIMSON_WITHER_SKULL);
    }

    /**
     * Grand Witch ceremonial sword, fully charged left click ({@code MagicianPuppetHits.onCeremonialSwordStrike}, which
     * is reached for any non-player target): a Partygoer in reach dies as a sword kill.
     * 大魔女仪礼剑蓄满左键（任何非玩家目标都会调用该接缝）：距离内的派对客按一次剑杀死亡。
     */
    public static boolean onCeremonialSwordStrike(@Nullable ServerPlayerEntity attacker, @Nullable Entity target) {
        if (attacker == null || attacker.getWorld().isClient() || !(target instanceof PartygoerEntity partygoer)
                || !attacker.getMainHandStack().isOf(SparkDlcItems.ceremonialSword())
                || !mayKill(attacker) || partygoer.getWorld() != attacker.getWorld()
                || !PartygoerHitGeometry.isTargetable(partygoer)
                || !PartygoerHitGeometry.inMeleeReach(attacker, partygoer, PartygoerWeaponRules.MELEE_REACH)) {
            return false;
        }
        return ceremonialSwordKill(attacker, partygoer);
    }

    /**
     * Ceremonial sword dash step ({@code MagicianPuppetHits.onCeremonialSwordDash}, after the step's player contact
     * check): the nearest Partygoer the step's swept box meets is a dash contact like a player, so the dash stops there
     * (true) and it dies as a sword kill when one may be attempted now.
     * 仪礼剑冲刺的每一步（在该步的玩家接触检查之后）：该步扫掠箱碰到的最近派对客与玩家一样构成冲刺接触，冲刺就此停下（返回 true），
     * 此刻可尝试剑杀时它按一次剑杀死亡。
     */
    public static boolean onCeremonialSwordDash(@Nullable ServerPlayerEntity attacker, @Nullable Box sweptBox) {
        if (attacker == null || sweptBox == null || !(attacker.getWorld() instanceof ServerWorld world)
                || PartygoerCarry.isCarried(attacker)) {
            return false;
        }
        PartygoerEntity contact = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (PartygoerEntity partygoer : world.getEntitiesByClass(PartygoerEntity.class, sweptBox.expand(1.0),
                PartygoerHitGeometry::isTargetable)) {
            double distance = partygoer.squaredDistanceTo(attacker);
            if (distance < nearest && partygoer.getBoundingBox().intersects(sweptBox)) {
                contact = partygoer;
                nearest = distance;
            }
        }
        if (contact == null) {
            return false;
        }
        if (mayKill(attacker)) {
            ceremonialSwordKill(attacker, contact);
        }
        return true;
    }

    /**
     * A sword kill on a Partygoer, gated and paid like the sword's own (no sword kill cooldown, no strike in progress,
     * the trait weapon gate; then the 30 s sword kill cooldown and the trident hit sound). The Grand Witch runtime
     * is read through its own CCA key.
     * 对派对客的一次剑杀，门槛与代价同仪礼剑自身（无剑杀冷却、无进行中的攻击、词条武器门槛；之后 30 秒剑杀冷却与三叉戟
     * 命中声）。大魔女运行时经其自身的 CCA key 读取。
     */
    private static boolean ceremonialSwordKill(ServerPlayerEntity attacker, PartygoerEntity partygoer) {
        Item sword = heldItem(attacker, SparkDlcItems.ceremonialSword());
        if (!GrandWitchSword.mayStrike(attacker)
                || sword != null && SparkTraitsApi.blocksWeaponAction(attacker, new ItemStack(sword))) {
            return false;
        }
        Vec3d at = partygoer.getPos();
        if (!PartygoerService.killByWeapon(attacker, partygoer,
                SparkDlcDeathReasons.CEREMONIAL_BLADE)) {
            return false;
        }
        GrandWitchSword.startKillCooldown(attacker);
        attacker.getServerWorld().playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_TRIDENT_HIT,
                SoundCategory.PLAYERS, 1.0F, 0.8F);
        return true;
    }

    /**
     * Potion Gunner shell blast ({@code MagicianPuppetHits.onPotionShellBlast}, after the Seeker blast and before the
     * shell's own targets). Only the TR shell kills (its item names the type): every Partygoer the player rule would
     * catch dies — feet in the shell's cube (10×10×10), and the blast reaching its feet, body centre or eyes along the
     * grenades' hardness rays ({@code PotionBlastCover}; {@code sparkdlc:potion_shell}). In flight the shell already
     * stops at a Partygoer (any non-player living entity stops it), so a direct hit bursts on it.
     * 药炮手炮弹爆炸（在搜寻者爆炸之后、炮弹自身目标之前）。只有 TR 炮弹致死（由其物品判断类型）：玩家规则会波及的每只派对客都死亡——
     * 脚下位于炮弹的立方体（10×10×10）内，且爆炸沿手雷的硬度射线能到达其脚部、身体中心或眼睛（{@code PotionBlastCover}；
     * sparkdlc:potion_shell）。飞行中的炮弹本就会停在
     * 派对客身上（任何非玩家生物都会挡下它），因此直接命中时在其身上爆炸。
     */
    public static void onPotionShellBlast(@Nullable ServerWorld world, @Nullable Vec3d center,
                                          @Nullable ServerPlayerEntity gunner, @Nullable ItemStack shell) {
        if (world == null || center == null || shell == null || shell.isEmpty()
                || !shell.isOf(SparkDlcItems.potionShell(PotionShellType.TR))
                || !GameWorldComponent.KEY.get(world).isRunning()) {
            return;
        }
        Identifier reason = SparkDlcDeathReasons.POTION_SHELL;
        // The shell's own cover, with the Partygoer's measure of the cube and its three points.
        // 炮弹自身的遮挡判定，沿用派对客对立方体的量法与它的三个采样点。
        PotionBlastCover cover = PotionBlastCover.of(world, center, PotionShellType.TR);
        for (PartygoerEntity partygoer : PartygoerService.live(world)) {
            Box box = partygoer.getBoundingBox();
            double dx = partygoer.getX() - center.x;
            double dz = partygoer.getZ() - center.z;
            double dyMin = box.minY - center.y;
            double dyMax = box.maxY - center.y;
            if (!PartygoerHitGeometry.isTargetable(partygoer)
                    || !PartygoerWeaponRules.inShellCube(PotionShellType.TR.size(), dx, dz, dyMin, dyMax)) {
                continue;
            }
            if (cover.reaches(PartygoerWeaponRules.shellCubeDistance(dx, dz, dyMin, dyMax),
                    List.of(partygoer.getPos(), box.getCenter(), partygoer.getEyePos()))) {
                PartygoerService.killByWeapon(gunner, partygoer, reason);
            }
        }
    }

    // ---- Shared / 公共 ----

    /**
     * Attackers we are the authority for must be live round participants in survival, not Last-Escape blocked, not
     * inside a pending Last Stand (our callback phase runs before the default phase where the trait
     * enforces that lock) and not carried by a Partygoer (a carried player can't hit one).
     * 由我们裁定的攻击者必须是存活、生存模式的对局参与者，未被最后逃脱阻止，不处于背水一战待决中（我们的回调阶段早于
     * 该词条执行该锁的默认阶段），且没有被派对客扛着（被扛着的人不能打派对客）。
     */
    public static boolean mayKill(@Nullable ServerPlayerEntity player) {
        return player != null && !player.isRemoved() && player.isAlive()
                && GameFunctions.isPlayerAliveAndSurvival(player)
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !SparkTraitsApi.isKillerInteractionBlocked(player)
                && !SparkTraitsApi.isLastStandPending(player)
                && !PartygoerCarry.isCarried(player);
    }

    /**
     * Ray along the user's look ({@code range}, cut at the first block): the nearest Partygoer strictly nearer than the
     * target (and, when {@code dronesBlock}, than any drone) dies. / 沿视线的射线（range，止于第一个方块）：严格近于目标
     * （dronesBlock 时还须近于任何无人机）的最近派对客死亡。
     */
    private static boolean killNearestOnLook(ServerPlayerEntity user, double range, @Nullable Entity target,
                                             Identifier deathReason, boolean dronesBlock) {
        if (!(range > 0.0) || !Double.isFinite(range)) {
            return false;
        }
        Vec3d start = user.getEyePos();
        Vec3d end = DroneHitGeometry.clipToBlocks(user.getWorld(), start,
                start.add(user.getRotationVec(1.0F).multiply(range)), user);
        double beat = target == null ? Double.POSITIVE_INFINITY
                : DroneHitGeometry.targetDistanceSquared(start, end, target);
        return killNearestOnSegment(user, start, end, beat, deathReason, dronesBlock);
    }

    private static boolean killNearestOnSegment(ServerPlayerEntity user, Vec3d start, Vec3d end, double beat,
                                                Identifier deathReason, boolean dronesBlock) {
        PartygoerHitGeometry.PartygoerHit hit = PartygoerHitGeometry.nearest(user.getWorld(), start, end, beat, user);
        if (hit == null) {
            return false;
        }
        double drone = dronesBlock ? PartygoerHitGeometry.droneDistanceSquared(user.getWorld(), start, end, beat)
                : Double.POSITIVE_INFINITY;
        return PartygoerWeaponRules.partygoerWins(hit.distanceSquared(), beat, drone)
                && PartygoerService.killByWeapon(user, hit.partygoer(), deathReason);
    }

    private static boolean hasRole(ServerPlayerEntity player, Identifier roleId) {
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        return role != null && roleId.equals(role.identifier());
    }

    /** The item when either hand (main hand first) holds it, or null. / 任一手（先主手）持有该物品时返回它，否则为 null。 */
    private static @Nullable Item heldItem(PlayerEntity player, Item item) {
        for (Hand hand : Hand.values()) {
            if (player.getStackInHand(hand).isOf(item)) {
                return item;
            }
        }
        return null;
    }

    /**
     * The Grand Witch runtime component ({@code getSwordKillCooldownTicks}, {@code isSwordStrikeInProgress},
     * {@code setSwordKillCooldownTicks}), read through its own CCA key, which is registered for every player.
     * 大魔女运行时组件，经其自身的 CCA key 读取；该组件为每名玩家注册。
     */
    private static final class GrandWitchSword {
        private GrandWitchSword() {
        }

        static boolean mayStrike(ServerPlayerEntity player) {
            GrandWitchRuntimeComponent runtime = GrandWitchRuntimeComponent.KEY.get(player);
            return runtime.getSwordKillCooldownTicks() <= 0 && !runtime.isSwordStrikeInProgress();
        }

        static void startKillCooldown(ServerPlayerEntity player) {
            GrandWitchRuntimeComponent runtime = GrandWitchRuntimeComponent.KEY.get(player);
            runtime.setSwordKillCooldownTicks(PartygoerWeaponRules.CEREMONIAL_SWORD_KILL_COOLDOWN_TICKS);
        }
    }
}
