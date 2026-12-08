package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.item.DerringerItem;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * The Lone Walker's gun: the stock derringer's shape with a 20-block reach, an impact slow and no ammo count.
 * <p>
 * Wathe's own {@code GunShootPayload} cannot carry this item: it burns the {@code USED} component only for the stock
 * derringer (so this gun would stay loaded forever) and it decides the slow itself. The shot is therefore resolved on
 * the server, in {@link #fire(ServerPlayerEntity)}: a 20-block raycast kills the player it lands on, every player within
 * three blocks of the impact gets Slowness V for three seconds, and nothing is consumed — a hit or a kill never has to
 * be reloaded.
 * <p>
 * 孤行者的枪：原版德林加的外形、20 格射程、落点减速、没有弹药计数。
 * Wathe 自己的 {@code GunShootPayload} 承载不了这把枪：它只对原版德林加烧 {@code USED} 组件（这把枪会永远满弹），
 * 减速也由它自己决定。因此射击在服务端解析，见 {@link #fire(ServerPlayerEntity)}：20 格射线命中即击杀，
 * 落点三格内所有玩家获得缓慢 V 三秒，且不消耗任何东西——命中或击杀都不需要换弹。
 */
public class OutlawGunItem extends DerringerItem {

    /** Upstream {@code BEAM_LENGTH}, also the raycast reach. / 上游的 BEAM_LENGTH，同时是射线长度。 */
    public static final double RANGE = 20.0D;

    /** Radius around the impact that gets slowed. / 落点周围获得减速的半径。 */
    public static final double SLOW_RADIUS = 3.0D;

    /** Slow duration, three seconds. / 减速时长，三秒。 */
    public static final int SLOW_TICKS = 60;

    /** Amplifier 4 is Slowness V. / 放大器 4 即缓慢 V。 */
    public static final int SLOW_AMPLIFIER = 4;

    /** Ticks between two shots, purely to stop machine-gunning the packet. / 两发之间的间隔，只为防连点刷包。 */
    private static final int COOLDOWN_TICKS = 8;

    private static final ClientFire NO_CLIENT_FIRE = player -> {
    };

    private static volatile ClientFire clientFire = NO_CLIENT_FIRE;

    /**
     * Client-only presentation: the recoil and the hand particle. The shot itself is server-side.
     * 仅客户端表现：后坐与手部粒子。射击本身在服务端。
     */
    @FunctionalInterface
    public interface ClientFire {
        void fire(PlayerEntity player);
    }

    public OutlawGunItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    /** Installed once by the client module. / 由客户端模块安装一次。 */
    public static void installClientFire(ClientFire hook) {
        clientFire = hook == null ? NO_CLIENT_FIRE : hook;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            clientFire.fire(user);
            return TypedActionResult.consume(stack);
        }
        if (!(user instanceof ServerPlayerEntity shooter)) {
            return TypedActionResult.fail(stack);
        }
        // One chamber, refilled only by a kill: this is the requirement's "射击距离加长的德林加".
        // 一发子弹，只有击杀才补满：这就是需求里"改了射击距离的德林加"。
        if (Boolean.TRUE.equals(stack.get(dev.doctor4t.wathe.index.WatheDataComponentTypes.USED))) {
            world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                    net.minecraft.sound.SoundEvents.BLOCK_LEVER_CLICK, net.minecraft.sound.SoundCategory.PLAYERS, 1.0F, 0.6F);
            return TypedActionResult.fail(stack);
        }
        stack.set(dev.doctor4t.wathe.index.WatheDataComponentTypes.USED, Boolean.TRUE);
        if (fire(shooter)) {
            // The kill refills the chamber.
            // 击杀补弹。
            stack.set(dev.doctor4t.wathe.index.WatheDataComponentTypes.USED, Boolean.FALSE);
        }
        shooter.getItemCooldownManager().set(this, COOLDOWN_TICKS);
        return TypedActionResult.consume(stack);
    }

    /**
     * Resolves one shot: raycast, kill, slow around the impact, sound and smoke.
     * 解析一次射击：射线、击杀、落点减速、音效与烟雾。
     */
    private static boolean fire(ServerPlayerEntity shooter) {
        ServerWorld world = shooter.getServerWorld();
        HitResult collision = ProjectileUtil.getCollision(
                shooter,
                entity -> entity instanceof ServerPlayerEntity candidate
                        && candidate != shooter
                        && GameFunctions.isPlayerAliveAndSurvival(candidate),
                RANGE);

        Vec3d impact;
        boolean killed = false;
        if (collision instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof ServerPlayerEntity target) {
            impact = entityHit.getPos();
            GameFunctions.killPlayer(target, true, shooter, GameConstants.DeathReasons.GUN);
            killed = true;
        } else if (collision instanceof BlockHitResult blockHit) {
            impact = blockHit.getPos();
        } else {
            impact = shooter.getEyePos().add(shooter.getRotationVector().multiply(RANGE));
        }

        Box area = Box.of(impact, SLOW_RADIUS * 2.0D, SLOW_RADIUS * 2.0D, SLOW_RADIUS * 2.0D);
        for (ServerPlayerEntity nearby : world.getEntitiesByClass(ServerPlayerEntity.class, area,
                candidate -> candidate != shooter && GameFunctions.isPlayerAliveAndSurvival(candidate))) {
            nearby.addStatusEffect(new StatusEffectInstance(
                    StatusEffects.SLOWNESS, SLOW_TICKS, SLOW_AMPLIFIER, false, false, true));
        }

        world.spawnParticles(ParticleTypes.SMOKE, impact.x, impact.y, impact.z, 8, 0.15D, 0.15D, 0.15D, 0.02D);
        world.spawnParticles(ParticleTypes.CRIT, impact.x, impact.y, impact.z, 6, 0.2D, 0.2D, 0.2D, 0.1D);
        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 1.0F, 1.6F);
        world.playSound(null, impact.x, impact.y, impact.z,
                SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.35F, 1.8F);
        shooter.swingHand(Hand.MAIN_HAND);
        return killed;
    }
}
