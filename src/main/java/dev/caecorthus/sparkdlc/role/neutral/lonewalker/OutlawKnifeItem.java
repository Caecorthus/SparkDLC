package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.item.KnifeItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;

/**
 * The Outlaw Knife, ported from StarRailExpress's {@code DesperadoKnifeItem}: a Wathe knife that, held for
 * {@link LoneWalkerRules#KNIFE_CHARGE_TICKS} ticks, launches its wielder forward on release. Whoever holds it uses it
 * (items are never bound to a role): nothing here reads the holder's role.
 * <ul>
 *     <li>Its normal charge-stab is Wathe's ({@code KnifeStabPayload}); {@code WatheKnife.PROFILE} supplies the
 *     stance, three stabs and plain click. A kill costs {@link LoneWalkerRules#KNIFE_COOLDOWN_TICKS} ticks.</li>
 *     <li>The dash (owner's suggestion "冲刺加击杀判定"): on release after the charge, a horizontal impulse of
 *     {@link LoneWalkerRules#KNIFE_DASH_SPEED} (the velocity packet carries
 *     {@link LoneWalkerRules#KNIFE_DASH_PACKET_SCALE} of it, as upstream), and the first living player whose body the
 *     path ahead collides with (a wall cuts the sweep) is struck by the very attack of an ordinary knife stab (owner:
 *     "伤害与普通刀蓄力刺杀相同": {@code WatheKnife.stabFrom}, the stab damage on the part struck in health mode, the
 *     kill in classic mode, death reason {@code KNIFE}, the holder credited) through the attack core. Other dash hits
 *     cost {@link LoneWalkerRules#KNIFE_DASH_HIT_COOLDOWN_TICKS} ticks.</li>
 * </ul>
 * 亡命徒之刀，移植自 StarRailExpress 的 {@code DesperadoKnifeItem}：一把 Wathe 小刀，按住
 * {@link LoneWalkerRules#KNIFE_CHARGE_TICKS} 刻后松手会把持刀者向前弹出。谁持有谁就能使用（物品永不绑定身份）：这里不读取持有者
 * 的身份。
 * <ul>
 *     <li>普通蓄力刺击沿用 Wathe 的 {@code KnifeStabPayload}，架势、三刺与普通左键由 {@code WatheKnife.PROFILE} 提供。
 *     击杀冷却为 {@link LoneWalkerRules#KNIFE_COOLDOWN_TICKS} 刻。</li>
 *     <li>冲刺（所有者建议“冲刺加击杀判定”）：蓄力后松手，给予 {@link LoneWalkerRules#KNIFE_DASH_SPEED} 的水平冲量（速度包携带其
 *     {@link LoneWalkerRules#KNIFE_DASH_PACKET_SCALE}，与上游一致）；前方路径上身体被撞到的第一名存活玩家（墙体截断扫掠）受到与
 *     普通刀刺完全相同的攻击（所有者：“伤害与普通刀蓄力刺杀相同”：{@code WatheKnife.stabFrom}，血量模式下对被击中的部位造成刺击
 *     伤害，经典模式下击杀，死因 {@code KNIFE}，记在持刀者名下），经攻击核心出手。冲刺命中但不计击杀时，本刀进入
 *     {@link LoneWalkerRules#KNIFE_DASH_HIT_COOLDOWN_TICKS} 刻冷却。</li>
 * </ul>
 */
public class OutlawKnifeItem extends KnifeItem {

    /**
     * The knife carries the Wathe knife's plain-click damage, which the blade mechanic reads as its plain click
     * ({@code MeleeAttackDamage}); every blade must carry one.
     * 本刀带有 Wathe 小刀的普通左键伤害，刀刃机制把它读作普通左键（{@code MeleeAttackDamage}）；每把刀都必须带有。
     */
    public OutlawKnifeItem(Settings settings) {
        super(settings.attributeModifiers(MeleeAttackDamage.attackDamage(BladeRules.KNIFE_PLAIN_DAMAGE)));
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    /**
     * Wathe's release first, on both sides (its client stab after the windup, or the blade mechanic's silent release
     * in health mode, and every hook on {@code KnifeItem.onStoppedUsing}), then the dash on the server once the charge
     * is complete.
     * 先在两端执行 Wathe 的松手（前摇之后的客户端刺击，或血量模式下刀刃机制的静默松手，以及挂在
     * {@code KnifeItem.onStoppedUsing} 上的每个钩子），蓄力完成时再在服务端冲刺。
     */
    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        super.onStoppedUsing(stack, world, user, remainingUseTicks);
        if (world.isClient || !(user instanceof ServerPlayerEntity holder) || holder.isSpectator()) {
            return;
        }
        // A stab ends use too. Never dash for that release or through a cooldown that began during the charge.
        // 普通刺击也会结束使用，这次松手不能再冲刺。蓄力过程中开始的冷却也要生效。
        if (this.getMaxUseTime(stack, user) - remainingUseTicks < LoneWalkerRules.KNIFE_CHARGE_TICKS
                || BladeStance.struckThisTick(holder)
                || (!holder.isCreative() && holder.getItemCooldownManager().isCoolingDown(this))) {
            return;
        }
        dash(holder);
    }

    /**
     * The dash of {@code holder} with an Outlaw Knife: the impulse, then the hit along the path. Returns the player
     * struck, or null. / {@code holder} 持亡命徒之刀的冲刺：先冲量，再沿路径命中。返回被击中的玩家，没有时返回 null。
     */
    static @Nullable ServerPlayerEntity dash(ServerPlayerEntity holder) {
        Vec3d horizontal = horizontalLook(holder);
        if (horizontal == null) {
            return null;
        }
        // The sweep is taken from where the holder stands now, before the impulse moves him.
        // 扫掠从持刀者此刻所站的位置算起，在冲量移动他之前。
        ServerPlayerEntity victim = GameFunctions.isPlayerPlayingAndAlive(holder) ? firstBodyAhead(holder, horizontal) : null;
        // A Seeker device met first takes the dash's blow, at the same cooldown.
        // 先碰到的搜寻者设备挨下冲刺的这一击，冷却相同。
        if (SeekerDeviceHits.breakOnDash(holder, dashStart(holder), dashEnd(holder, horizontal),
                LoneWalkerRules.KNIFE_DASH_HIT_HALF_WIDTH, LoneWalkerRules.KNIFE_DASH_HIT_HALF_HEIGHT, victim)) {
            victim = null;
            coolDownDash(holder, LoneWalkerRules.KNIFE_DASH_HIT_COOLDOWN_TICKS);
        }
        Vec3d dash = horizontal.multiply(LoneWalkerRules.KNIFE_DASH_SPEED);
        holder.setVelocity(dash.x, holder.getVelocity().y, dash.z);
        holder.velocityModified = true;
        // The server does not always resend the velocity it set: send it, as upstream does.
        // 服务端不一定会重发它设置的速度：与上游一样显式发送。
        holder.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(holder.getId(),
                dash.multiply(LoneWalkerRules.KNIFE_DASH_PACKET_SCALE)));
        holder.fallDistance = 0.0F;
        World world = holder.getWorld();
        world.playSound(null, holder.getX(), holder.getY(), holder.getZ(),
                WatheSounds.ITEM_KNIFE_STAB, SoundCategory.PLAYERS, 0.7F, 1.15F);
        world.playSound(null, holder.getX(), holder.getY(), holder.getZ(),
                SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.9F, 1.05F);
        holder.swingHand(Hand.MAIN_HAND, true);
        if (victim != null) {
            strike(holder, victim);
        }
        return victim;
    }

    /**
     * The dash's blow: an ordinary Wathe knife stab of {@code holder} at {@code victim}, along the line from the
     * holder's eyes to the victim (aimed by the server, so nobody's latency is rewound), struck through the attack
     * core with Wathe's own kill call as its classic landing. A shield also pays the kill price.
     * 冲刺的这一击：{@code holder} 对 {@code victim} 的一次普通 Wathe 刀刺，沿持刀者眼睛到受害者的连线（由服务端瞄准，因此不回溯
     * 任何人的延迟），经攻击核心出手，以 Wathe 自己的击杀调用作为其经典模式落点。被护盾吸收也按击杀计算冷却。
     */
    private static void strike(ServerPlayerEntity holder, ServerPlayerEntity victim) {
        Vec3d start = holder.getEyePos();
        Vec3d toVictim = victim.getBoundingBox().getCenter().subtract(start);
        Vec3d direction = toVictim.lengthSquared() > 1.0E-6D ? toVictim.normalize() : holder.getRotationVec(1.0F);
        AttackOutcome outcome = WatheKnife.stabFrom(holder, victim, start, direction)
                .strike(() -> GameFunctions.killPlayer(victim, true, holder, GameConstants.DeathReasons.KNIFE));
        coolDownDash(holder, outcome.costsAKill() ? LoneWalkerRules.KNIFE_COOLDOWN_TICKS
                : LoneWalkerRules.KNIFE_DASH_HIT_COOLDOWN_TICKS);
    }

    private static void coolDownDash(ServerPlayerEntity holder, int ticks) {
        ItemStack knife = holder.getStackInHand(Hand.MAIN_HAND).getItem() instanceof OutlawKnifeItem
                ? holder.getStackInHand(Hand.MAIN_HAND) : holder.getStackInHand(Hand.OFF_HAND);
        if (knife.getItem() instanceof OutlawKnifeItem outlaw) {
            outlaw.coolDownAfterHit(holder, ticks);
        }
    }

    /** A delayed kill must not replace a forced cooldown. / 延迟结算的击杀不能覆盖强制冷却。 */
    public void coolDownAfterHit(ServerPlayerEntity holder) {
        coolDownAfterHit(holder, LoneWalkerRules.KNIFE_COOLDOWN_TICKS);
    }

    private void coolDownAfterHit(ServerPlayerEntity holder, int ticks) {
        if (holder.isCreative()) {
            return;
        }
        if (holder.getItemCooldownManager().isCoolingDown(this)) {
            ExactItemCooldowns.raiseInPlace(holder, this, ticks);
        } else {
            holder.getItemCooldownManager().set(this, ticks);
        }
    }

    private static @Nullable Vec3d horizontalLook(ServerPlayerEntity holder) {
        Vec3d forward = holder.getRotationVector();
        Vec3d horizontal = new Vec3d(forward.x, 0.0D, forward.z);
        return horizontal.lengthSquared() > 1.0E-4D ? horizontal.normalize() : null;
    }

    private static Vec3d dashStart(ServerPlayerEntity holder) {
        return holder.getPos().add(0.0D, holder.getHeight() * 0.5D, 0.0D);
    }

    private static Vec3d dashEnd(ServerPlayerEntity holder, Vec3d horizontal) {
        Vec3d start = dashStart(holder);
        Vec3d end = start.add(horizontal.multiply(LoneWalkerRules.KNIFE_DASH_REACH));
        BlockHitResult wall = holder.getWorld().raycast(new RaycastContext(start, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, holder));
        return wall.getType() == HitResult.Type.MISS ? end : wall.getPos();
    }

    /**
     * The first living player whose body the dash path collides with: the path runs
     * {@link LoneWalkerRules#KNIFE_DASH_REACH} blocks ahead from the holder's middle, the first wall cuts it, and each
     * of {@link LoneWalkerRules#KNIFE_DASH_SAMPLES} points along it looks for a body around it; the nearest body to
     * the holder at the first point that finds any is struck. A body collision, not a cone in front of the camera.
     * 冲刺路径撞到的第一名存活玩家：路径自持刀者身体中部向前 {@link LoneWalkerRules#KNIFE_DASH_REACH} 格，第一面墙截断它，沿途
     * {@link LoneWalkerRules#KNIFE_DASH_SAMPLES} 个采样点各自查找周围的身体；在第一个找到身体的采样点，击中离持刀者最近的那一个。
     * 判定的是身体碰撞，而不是镜头前方的扇形。
     */
    static @Nullable ServerPlayerEntity firstBodyAhead(ServerPlayerEntity holder, Vec3d horizontal) {
        World world = holder.getWorld();
        Vec3d start = dashStart(holder);
        Vec3d end = dashEnd(holder, horizontal);
        for (int i = 1; i <= LoneWalkerRules.KNIFE_DASH_SAMPLES; i++) {
            Vec3d point = start.lerp(end, (double) i / LoneWalkerRules.KNIFE_DASH_SAMPLES);
            Box around = new Box(point, point).expand(LoneWalkerRules.KNIFE_DASH_HIT_HALF_WIDTH,
                    LoneWalkerRules.KNIFE_DASH_HIT_HALF_HEIGHT, LoneWalkerRules.KNIFE_DASH_HIT_HALF_WIDTH);
            // A Wraith can be in adventure mode. Skip ineligible targets before picking the nearest body.
            // 冤魂也可能处于冒险模式。先排除不能刺中的目标，再选最近的身体。
            ServerPlayerEntity body = world.getEntitiesByClass(ServerPlayerEntity.class, around,
                            candidate -> candidate != holder && GameFunctions.isPlayerAliveAndSurvival(candidate)
                                    && VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(holder, candidate)
                                    && SparkFactionApi.canAffectPlayer(holder, candidate, GameConstants.DeathReasons.KNIFE))
                    .stream()
                    .min(Comparator.comparingDouble(candidate -> candidate.squaredDistanceTo(holder)))
                    .orElse(null);
            if (body != null) {
                return body;
            }
        }
        return null;
    }
}
