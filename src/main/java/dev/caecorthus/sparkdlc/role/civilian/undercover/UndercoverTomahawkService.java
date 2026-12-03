package dev.caecorthus.sparkdlc.role.civilian.undercover;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverPlayerComponent;
import dev.caecorthus.sparkdlc.entity.PartygoerEntity;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyHitOutcome;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponHits;
import dev.caecorthus.sparkdlc.role.civilian.veteran.InnocentKnifeKillRules;
import dev.caecorthus.sparkdlc.sabotage.SabotageActionLocks;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The tactical tomahawk's left-click kill (owner 2026-10-19): attack speed 1, a fully charged swing at a living player
 * kills them with {@code sparkdlc:tomahawk}, then the tomahawk cools down 20 s, or 3 s in a blackout (also when a
 * vest or shield stopped the kill). Killing an effective innocent costs the Undercover its life ("小脑",
 * {@code wathe:shot_innocent}), with the Veteran knife's rule. Any other tomahawk swing does nothing at all, so it never
 * falls back to a vanilla punch.
 * 战术斧的左键击杀（负责人 2026-10-19）：攻速 1，蓄满后挥向存活玩家即以 sparkdlc:tomahawk 击杀，随后冷却 20 秒，
 * 熄灯时 3 秒（被背心或盾挡下也一样）。杀死有效好人时卧底自己「小脑」（wathe:shot_innocent），规则同老兵匕首。
 * 其余任何挥砍都不会生效，绝不会退回到原版拳击。
 *
 * <p>Whoever holds the tomahawk swings it (owner 2026-11-30: use never reads the role): the holder gate is
 * {@link UndercoverRoles#mayUseGear}, alive in a running round, and since 2026-12-02 that is all for an Undercover in
 * stage 1 too. Every other gate and the 小脑 rule apply to any holder alike.
 * 谁持有战术斧谁就能挥砍（负责人 2026-11-30：使用从不读取身份）：持有者门槛为 {@link UndercoverRoles#mayUseGear}，
 * 即在进行中的对局里存活；2026-12-02 起对一阶段卧底也只有这一条。其余门槛与小脑规则对任何持有者一视同仁。</p>
 *
 * <p>{@link AttackEntityCallback} runs at the head of the attack on both sides: the client returns SUCCESS to send the
 * attack packet, the server re-checks everything. Both reset the swing charge themselves, because a non-PASS result
 * skips vanilla's reset at the end of the attack.
 * AttackEntityCallback 在双端攻击开头执行：客户端返回 SUCCESS 以发送攻击包，服务端重新检查一切。
 * 双端都自行重置蓄力，因为非 PASS 结果会跳过原版在攻击末尾的重置。</p>
 *
 * <p>A Partygoer is killed by the same swing (owner rule 2026-10-21: anything that kills a player kills it): the same
 * charge, holder and cooldown gates, the same kill cooldown afterwards, but never 小脑 (it is no innocent).
 * 派对客会被同样的挥砍击杀（主人规则 2026-10-21：能杀死玩家的东西都能杀死它）：蓄力、持有者与冷却门槛相同，之后的击杀冷却也相同，
 * 但永远不会小脑（它不是好人）。</p>
 *
 * <p>On the body-health pool (health mode on, a victim in the round; owner 2026-11-30) the swing at a player is one
 * hit of the tomahawk's attack damage ({@link UndercoverRules#TOMAHAWK_HIT_DAMAGE}, read from the swung stack,
 * {@code health.MeleeAttackDamage}) on the part the attacker's look strikes, through its armour, with
 * the same kill call for a lethal pool. The kill cooldown follows a swing that costs what a kill costs (lethal, or
 * absorbed whole by a shield), not a wound, and 小脑 only a real death. A Raven Form crow still kills its owner
 * outright, a Partygoer is still killed by one swing.
 * 部位血量池上（血量模式开启、受害者在对局中；所有者 2026-11-30），挥向玩家的一击是一次战术斧攻击伤害
 * （{@link UndercoverRules#TOMAHAWK_HIT_DAMAGE}，从挥出的物品堆读取，{@code health.MeleeAttackDamage}）
 * 的受击，落在攻击者视线击中的部位并经过其护甲，血量池致死时以同一个击杀调用击杀。击杀冷却跟随付出击杀代价的一次挥砍（致死，或被
 * 护盾整个吸收），伤势不进冷却；小脑只跟随真正的死亡。化鸦乌鸦仍让其主人被直接击杀，派对客仍被一挥击杀。</p>
 */
public final class UndercoverTomahawkService {
    /** Pass this constant to killPlayer; other code compares death reasons by reference. / 传给 killPlayer 的常量；其他代码按引用比较死因。 */
    public static final Identifier DEATH_REASON = SparkDLC.id("tomahawk");
    private static final float FULL_CHARGE_BASE = 0.5F;
    /** Lag allowance on top of the 3-block reach. / 3 格射程之外的延迟容差。 */
    private static final double REACH_TOLERANCE = 0.5;
    private static boolean registered;

    private UndercoverTomahawkService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        AttackEntityCallback.EVENT.register(UndercoverTomahawkService::onAttack);
    }

    private static ActionResult onAttack(PlayerEntity player, World world, Hand hand, Entity entity,
                                         @Nullable EntityHitResult hitResult) {
        Item tomahawk = SparkDlcItems.tacticalTomahawk();
        ItemStack held = player.getStackInHand(hand);
        if (!held.isOf(tomahawk)) {
            return ActionResult.PASS;
        }
        // Read the charge first, then every swing spends it, hit or not (a click spam never keeps a charge).
        // 先读蓄力，然后每次挥砍都会消耗，无论是否命中（连点不会保留蓄力）。
        boolean charged = player.getAttackCooldownProgress(FULL_CHARGE_BASE) >= 1.0F;
        player.resetLastAttackedTicks();
        if (entity instanceof PartygoerEntity partygoer) {
            if (!UndercoverRoles.mayUseGear(player) || !charged
                    || player.getItemCooldownManager().isCoolingDown(tomahawk)) {
                return ActionResult.FAIL;
            }
            if (!world.isClient && player instanceof ServerPlayerEntity attacker) {
                strikePartygoer(attacker, partygoer, held, tomahawk);
            }
            return ActionResult.SUCCESS;
        }
        // A Raven Form crow is a target too (owner 2026-10-21): the client sends the swing, the server
        // resolves it to the Black Raven. / 化鸦乌鸦同样是目标（所有者 2026-10-21）：客户端发送挥砍，服务端将其
        // 解析为黑羽鸦。
        boolean crow = !(entity instanceof PlayerEntity) && SparkRoleApi.isBlackRavenCrow(entity);
        if (!(entity instanceof PlayerEntity) && !crow || !UndercoverRoles.mayUseGear(player) || !charged
                || player.getItemCooldownManager().isCoolingDown(tomahawk)) {
            return ActionResult.FAIL;
        }
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        if (player instanceof ServerPlayerEntity attacker) {
            if (entity instanceof ServerPlayerEntity victim) {
                strike(attacker, victim, held, tomahawk, null);
            } else if (crow) {
                // crowMeleeStandIn measures the reach and line on the crow and arms its owner substitution, so the
                // strike below (gates, kill, cooldown, 小脑) runs on the Black Raven exactly as on a direct hit.
                // crowMeleeStandIn 在乌鸦上量取距离与视线并装好主人替身，因此下方的劈砍（门槛、击杀、冷却、小脑）与直接命中黑羽鸦完全一致。
                ServerPlayerEntity owner = SparkRoleApi.crowMeleeStandIn(attacker, entity,
                        UndercoverRules.TOMAHAWK_RANGE);
                if (owner != null) {
                    strike(attacker, owner, held, tomahawk, entity.getPos());
                }
            }
        }
        return ActionResult.SUCCESS;
    }

    /**
     * @param crowPos where the Raven Form crow standing in for {@code victim} was hit (its reach was measured there and
     *                the hit sound plays there), or null for a direct hit / 代替 {@code victim} 被命中的化鸦乌鸦位置（距离已在该处
     *                量取，命中声也在该处播放）；直接命中时为 null
     */
    private static void strike(ServerPlayerEntity attacker, ServerPlayerEntity victim, ItemStack held, Item tomahawk,
                               @Nullable Vec3d crowPos) {
        if (!GameFunctions.isPlayerPlayingAndAlive(victim) || crowPos == null && !inReach(attacker, victim)
                || SabotageActionLocks.isLocked(attacker)
                || SparkTraitsApi.blocksWeaponAction(attacker, held)
                || !SparkFactionApi.canAffectPlayer(attacker, victim, DEATH_REASON)
                || SparkTraitsApi.blocksOrCancelsMeleeAttack(attacker, victim, held)) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getServerWorld());
        // Read before killPlayer: the trait feature clears the victim's traits in its KillPlayer.AFTER listener.
        // 必须在 killPlayer 之前读取：词条功能会在 KillPlayer.AFTER 中清空死者天赋。
        InnocentKnifeKillRules.PreKill preKill = InnocentKnifeKillRules.beforeKill(
                game.isInnocent(victim),
                SparkTraitsApi.hasActiveTrait(victim, TraitIds.IMPOSTOR),
                SparkTraitsApi.hasActiveTrait(victim, TraitIds.CONSCIENCE),
                SparkTraitsApi.hasActiveTrait(attacker, TraitIds.IMPOSTOR));
        GameRecordManager.recordItemUse(attacker, SparkDlcItems.TACTICAL_TOMAHAWK_ID, victim, null);
        Vec3d hitAt = crowPos != null ? crowPos : victim.getPos();
        attacker.getWorld().playSound(null, hitAt.x, hitAt.y, hitAt.z,
                SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 1.0F, 0.8F);
        ServerWorld world = attacker.getServerWorld();
        Runnable kill = () -> GameFunctions.killPlayer(victim, true, attacker, DEATH_REASON);
        // On the body-health pool (owner 2026-11-30) a direct hit is a body hit on the part the look strikes, this
        // kill for a lethal pool; a Raven Form crow's owner is still killed outright, as by the knife.
        // 部位血量池上（所有者 2026-11-30）直接命中是落在视线所击部位的部位受击，血量池致死时以此击杀；化鸦乌鸦的主人仍被
        // 直接击杀，与小刀一致。
        BodyHitOutcome outcome = null;
        if (crowPos == null && BodyDamageService.applies(victim)) {
            outcome = BodyDamageService.land(BodyHit
                    .of(victim, world.getDamageSources().playerAttack(attacker), attacker, DEATH_REASON)
                    .onLook(attacker, MeleeAttackDamage.of(held))
                    .onLanding(() -> world.sendEntityDamage(victim, world.getDamageSources().generic()))
                    .build(), kill);
        } else {
            kill.run();
        }
        // The kill cooldown follows every swing that reached the kill, also one a vest or shield stopped; on the pool
        // one that cost what a kill costs (lethal, or a shield took it whole: "被挡也进冷却"), never a wound or a hit
        // an immunity voided (the knife's rule).
        // 击杀冷却跟随每一次到达击杀的挥砍，被背心或盾挡下也一样；血量池上则是付出击杀代价的一次（致死，或被护盾整个接下：
        // 「被挡也进冷却」），未致死的伤势与被免疫判为无效的受击不进冷却（小刀的规则）。
        Runnable killCooldown = () -> {
            int cooldown = UndercoverRules.killCooldownTicks(WorldBlackoutComponent.KEY.get(world).isBlackoutActive());
            attacker.getItemCooldownManager().set(tomahawk, cooldown);
            // Recorded so a blackout can cut it later; UndercoverService owns it from here.
            // 记录下来以便之后熄灯时缩短；之后由 UndercoverService 管理。
            UndercoverPlayerComponent.KEY.get(attacker).setKillCooldownEndTick(world.getTime() + cooldown);
        };
        // 小脑 only after a death that really happened, and never twice; on the pool never for a wound or a hit a
        // shield took (owner 2026-11-30). / 只有确实死亡才小脑，且不会重复处死；血量池上伤势或被护盾接下的受击绝不小脑
        // （所有者 2026-11-30）。
        Runnable innocentKill = () -> {
            if (InnocentKnifeKillRules.shouldPunish(preKill, game.isPlayerDead(victim.getUuid()),
                    GameFunctions.isPlayerPlayingAndAlive(attacker))) {
                GameFunctions.killPlayer(attacker, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
            }
        };
        if (outcome == null) {
            killCooldown.run();
            innocentKill.run();
            return;
        }
        // On the pool a swing the victim survived owes both for the day the victim dies of the bleeding it caused
        // (owner 2026-12-02): the kill cooldown from that moment, on the tomahawk wherever it is, then the 小脑 rule
        // with what was read before the swing.
        // 血量池上，受害者承受住的一次挥砍把两者都欠到受害者因它引发的出血而死的那一天（所有者 2026-12-02）：击杀冷却从那一刻
        // 起算，记在战术斧上（无论它在哪里），然后是使用挥砍之前读取的事实的小脑规则。
        BodyConditions.whenKillIsPaid(outcome, attacker, victim, killCooldown);
        BodyConditions.whenVictimDies(outcome, attacker, victim, innocentKill);
    }

    /**
     * Tomahawk on a Partygoer (server): sabotage lock, then {@link PartygoerWeaponHits#onTomahawk} (attacker gate, weapon
     * gate, reach and sight); a kill costs the ordinary kill cooldown, recorded for blackout cuts. No 小脑.
     * 战术斧打派对客（服务端）：破坏锁，然后 PartygoerWeaponHits#onTomahawk（攻击者门槛、武器门槛、距离与视线）；击杀付出普通击杀冷却，
     * 并记录以便熄灯时缩短。不会小脑。
     */
    private static void strikePartygoer(ServerPlayerEntity attacker, PartygoerEntity partygoer, ItemStack held,
                                        Item tomahawk) {
        double x = partygoer.getX();
        double y = partygoer.getY();
        double z = partygoer.getZ();
        if (SabotageActionLocks.isLocked(attacker)
                || !PartygoerWeaponHits.onTomahawk(attacker, partygoer, held, DEATH_REASON)) {
            return;
        }
        attacker.getWorld().playSound(null, x, y, z, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS,
                1.0F, 0.8F);
        ServerWorld world = attacker.getServerWorld();
        int cooldown = UndercoverRules.killCooldownTicks(WorldBlackoutComponent.KEY.get(world).isBlackoutActive());
        attacker.getItemCooldownManager().set(tomahawk, cooldown);
        UndercoverPlayerComponent.KEY.get(attacker).setKillCooldownEndTick(world.getTime() + cooldown);
    }

    /**
     * Server truth for a forged or laggy attack packet: the victim's box is within the knife's 3 blocks of the eyes and
     * nothing solid stands between (eyes to the victim's eyes or body centre). The box is the one the swing was aimed
     * at: the vanilla box, or with health mode on the box around the whole drawn body
     * ({@link PlayerHitVolumes#envelope}, owner 2026-12-03), as the server's own attack reach check measures it, so a
     * swing at an arm or a lying body the crosshair found is not refused; the sight line still ends at the vanilla
     * box's centre.
     * 对伪造或延迟的攻击包以服务端为准：目标碰撞箱距眼睛不超过刀的 3 格，且之间没有实心方块（眼睛到目标眼睛或身体中心）。
     * 碰撞箱即挥砍所瞄准的箱体：原版碰撞箱；健康模式开启时为包住整个绘制身体的箱体（{@link PlayerHitVolumes#envelope}，所有者
     * 2026-12-03），与服务端自身的攻击距离检查量法一致，因此准星找到的手臂或躺倒身体上的挥砍不会被拒绝；视线仍终止于原版碰撞箱
     * 的中心。
     */
    private static boolean inReach(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        Vec3d eye = attacker.getEyePos();
        Box box = PlayerHitVolumes.envelope(victim);
        Vec3d closest = new Vec3d(MathHelper.clamp(eye.x, box.minX, box.maxX),
                MathHelper.clamp(eye.y, box.minY, box.maxY), MathHelper.clamp(eye.z, box.minZ, box.maxZ));
        double reach = UndercoverRules.TOMAHAWK_RANGE + REACH_TOLERANCE;
        if (eye.squaredDistanceTo(closest) > reach * reach) {
            return false;
        }
        return clearLine(attacker, eye, victim.getEyePos())
                || clearLine(attacker, eye, victim.getBoundingBox().getCenter());
    }

    private static boolean clearLine(ServerPlayerEntity attacker, Vec3d from, Vec3d to) {
        return attacker.getWorld().raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, attacker)).getType() == HitResult.Type.MISS;
    }
}
