package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.item.KnifeItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Comparator;
import java.util.List;

/**
 * The Lone Walker's knife, ported from StarRailExpress {@code DesperadoKnifeItem}: a normal Wathe knife that, once held
 * for {@link #CHARGE_TICKS} ticks, launches its wielder forward on release.
 * <p>
 * 孤行者的刀，移植自 StarRailExpress 的 {@code DesperadoKnifeItem}：一把普通的 Wathe 刀，按住
 * {@link #CHARGE_TICKS} tick 后松手会把持有者向前弹出去。
 * <p>
 * Upstream separates the dash (this item) from the stab (the stock knife's own release check). Wathe's knife refuses
 * to stab before 10 ticks, so a 4-tick charge could never connect; the dash therefore carries the stab itself, hitting
 * only the single closest player along the path.
 * <p>
 * 上游把冲刺（本物品）与刺杀（原版刀自己的松手判定）分开。Wathe 的刀在 10 tick 之前拒绝刺杀，4 tick 蓄力永远打不到人；
 * 因此这里让冲刺自己带上刺杀，且只命中路径上最近的一名玩家。
 */
public class OutlawKnifeItem extends KnifeItem {

    /** Ticks the knife has to be held before it counts as charged. / 蓄力所需 tick 数。 */
    public static final int CHARGE_TICKS = 4;

    /** Upstream keeps 60% of the original 1.35 impulse. / 上游保留原始 1.35 冲量的 60%。 */
    private static final double DASH_SPEED = 1.35D * 0.6D;

    /** How far the dash carries the blade, in blocks. / 冲刺带刀的距离（格）。 */
    private static final double REACH = 2.6D;

    /** How many samples the swept path is split into. / 路径采样点数。 */
    private static final int SAMPLES = 8;

    /** Cooldown after a successful kill, in ticks (1.5 s). / 击杀后的冷却 tick 数（1.5 秒）。 */
    private static final int KILL_COOLDOWN_TICKS = 30;

    public OutlawKnifeItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        // Client keeps vanilla's own release path, so the stock stab (right-click after the charge) still fires;
        // the dash itself is server-authoritative and runs below.
        // 客户端继续走原版自己的松手路径，保留原版刺杀（蓄力后右键）；冲刺本身由服务端裁定，在下面执行。
        if (world.isClient) {
            super.onStoppedUsing(stack, world, user, remainingUseTicks);
            return;
        }
        if (!(user instanceof ServerPlayerEntity attacker) || attacker.isSpectator()) {
            return;
        }
        int usedTicks = this.getMaxUseTime(stack, user) - remainingUseTicks;
        if (usedTicks < CHARGE_TICKS) {
            return;
        }
        dashForward(attacker);
        stabAlongPath(attacker);
    }

    /**
     * Mirrors upstream {@code dashForward}: horizontal impulse, an explicit velocity packet because the server may not
     * resend it, and a swing so the arm animation reads.
     * 对齐上游 {@code dashForward}：水平冲量、显式速度包（服务端不一定重发）、以及一次挥手让手臂动画读得出来。
     */
    private static void dashForward(ServerPlayerEntity attacker) {
        Vec3d forward = attacker.getRotationVector();
        Vec3d horizontal = new Vec3d(forward.x, 0.0D, forward.z);
        if (horizontal.lengthSquared() > 1.0E-4D) {
            Vec3d dash = horizontal.normalize().multiply(DASH_SPEED);
            attacker.setVelocity(dash.x, attacker.getVelocity().y, dash.z);
            attacker.velocityModified = true;
            attacker.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(attacker.getId(), dash.multiply(0.8D)));
            attacker.fallDistance = 0.0F;
        }
        World world = attacker.getWorld();
        world.playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(),
                WatheSounds.ITEM_KNIFE_STAB, SoundCategory.PLAYERS, 0.7F, 1.15F);
        world.playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(),
                SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.9F, 1.05F);
        attacker.swingHand(Hand.MAIN_HAND, true);
    }

    /**
     * Walks the dash path and kills the first player the blade actually collides with. A wall stops the sweep, so the
     * knife can never kill through blocks; the dash is a body collision, not a cone in front of the camera.
     * 沿冲刺路径逐点判定，只击杀刀刃真正撞到的第一名玩家。墙体会截断扫掠，因此这把刀不可能隔墙击杀；
     * 判定的是身体碰撞，而不是镜头前方的扇形。
     */
    private void stabAlongPath(ServerPlayerEntity attacker) {
        Vec3d forward = attacker.getRotationVector();
        Vec3d horizontal = new Vec3d(forward.x, 0.0D, forward.z);
        if (horizontal.lengthSquared() <= 1.0E-4D) {
            return;
        }
        World world = attacker.getWorld();
        Vec3d start = attacker.getPos().add(0.0D, attacker.getHeight() * 0.5D, 0.0D);
        Vec3d end = start.add(horizontal.normalize().multiply(REACH));

        // Stop at the first wall: everything past it is out of reach even if a player stands there.
        // 遇到第一面墙就截断：墙后的玩家即使站着也打不到。
        net.minecraft.util.hit.BlockHitResult wall = world.raycast(new net.minecraft.world.RaycastContext(
                start, end,
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE,
                attacker));
        if (wall.getType() != net.minecraft.util.hit.HitResult.Type.MISS) {
            end = wall.getPos();
        }

        for (int i = 1; i <= SAMPLES; i++) {
            double t = (double) i / SAMPLES;
            Vec3d point = start.lerp(end, t);
            Box box = new Box(point, point).expand(0.9D, 1.0D, 0.9D);
            var victims = world.getEntitiesByClass(ServerPlayerEntity.class, box,
                    candidate -> candidate != attacker && GameFunctions.isPlayerAliveAndSurvival(candidate));
            if (victims.isEmpty()) {
                continue;
            }
            ServerPlayerEntity victim = victims.get(0);
            GameFunctions.killPlayer(victim, true, attacker, dev.doctor4t.wathe.game.GameConstants.DeathReasons.KNIFE);
            attacker.getItemCooldownManager().set(this, KILL_COOLDOWN_TICKS);
            return;
        }
    }
}
