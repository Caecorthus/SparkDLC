package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.item.gun.WatheGunRules;
import dev.caecorthus.sparkdlc.role.WeaponRay;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.gun.ShriekGunTargeting;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheDataComponentTypes;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.item.DerringerItem;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.ShootMuzzleS2CPayload;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Outlaw Gun, ported from StarRailExpress's Loose End gun: Wathe's derringer with a longer reach and a slowing beam.
 * Whoever holds it fires it (items are never bound to a role): nothing here reads the holder's role.
 * <ul>
 *     <li>Ammo is Wathe's derringer rule: one round, spent by a shot (not in creative), reloaded when the holder kills
 *     a player with anything ({@link #registerReload}, the copy of the reload inside Wathe's {@code killPlayer}, which
 *     only knows its own derringer). An empty gun only clicks.</li>
 *     <li>A shot is resolved on the server, in {@link #use}: Wathe's {@code GunShootPayload} cannot carry this item (it
 *     spends the round only for the stock derringer and reads the shooter's role for its punishments). The target is
 *     the first living player the eye ray meets within {@link LoneWalkerRules#GUN_HIT_RANGE}, walls cutting it; the hit
 *     is the derringer's own attack ({@code GunBodyShot}, {@code WatheGunRules.DERRINGER_SHOT_DAMAGE} on the part the
 *     ray strikes, death reason {@code GUN}) struck through {@code Attacks.strike}, so both damage modes land it.</li>
 *     <li>Every other living player within {@link LoneWalkerRules#GUN_SLOW_RADIUS} of the
 *     {@link LoneWalkerRules#GUN_BEAM_LENGTH}-block beam from the eye gets Slowness V for three seconds.</li>
 *     <li>One second of cooldown between shots, Wathe's derringer cooldown.</li>
 * </ul>
 * 亡命徒之枪，移植自 StarRailExpress 亡命徒的枪：射程更远、带减速光束的 Wathe 德林加。谁持有谁就能开火（物品永不绑定身份）：
 * 这里不读取持有者的身份。
 * <ul>
 *     <li>弹药遵循 Wathe 德林加的规则：一发，开火即消耗（创造模式不消耗），持有者用任何方式击杀一名玩家时补弹
 *     （{@link #registerReload}，即 Wathe {@code killPlayer} 内部补弹的复刻——那里只认它自己的德林加）。空枪只会咔哒一声。</li>
 *     <li>射击在服务端的 {@link #use} 中解析：Wathe 的 {@code GunShootPayload} 承载不了这件物品（它只为原版德林加消耗子弹，并按
 *     射手身份决定惩罚）。目标是眼睛射线在 {@link LoneWalkerRules#GUN_HIT_RANGE} 内遇到的第一名存活玩家，墙体会截断射线；这一击
 *     就是德林加自己的攻击（{@code GunBodyShot}，对射线击中的部位造成 {@code WatheGunRules.DERRINGER_SHOT_DAMAGE}，死因
 *     {@code GUN}），经 {@code Attacks.strike} 出手，因此两种伤害模式都能落地。</li>
 *     <li>自眼睛起 {@link LoneWalkerRules#GUN_BEAM_LENGTH} 格的光束附近 {@link LoneWalkerRules#GUN_SLOW_RADIUS} 格内的其他每名
 *     存活玩家获得三秒缓慢 V。</li>
 *     <li>两发之间一秒冷却，即 Wathe 德林加的冷却。</li>
 * </ul>
 */
public class OutlawGunItem extends DerringerItem {

    private static final ClientFire NO_CLIENT_FIRE = player -> {
    };

    private static volatile ClientFire clientFire = NO_CLIENT_FIRE;

    /**
     * Client-only presentation of a shot that will fire: the recoil and the hand particle. The shot itself is
     * server-side. / 仅客户端：一发会打响的射击的表现（后坐与手部粒子）。射击本身在服务端。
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

    /**
     * Fabric seam: a shot or a reload only flips the spent component, so the held gun never replays the equip animation.
     * Fabric 接缝：射击与补弹只切换打空组件，因此手持的枪不会重播换手动画。
     */
    @Override
    public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack,
                                                  ItemStack newStack) {
        return false;
    }

    /** Installed once by the client module. / 由客户端模块安装一次。 */
    public static void installClientFire(ClientFire hook) {
        clientFire = hook == null ? NO_CLIENT_FIRE : hook;
    }

    /**
     * Registers the reload on a kill: Wathe's {@code killPlayer} reloads every spent derringer of the killer, and does
     * the same here for the Outlaw Gun. A {@code KillPlayer.AFTER} observer: it never answers an attack (listed as
     * bookkeeping in {@code damage-parity.gradle}). Called once, from {@code LoneWalkerService.register}.
     * 注册击杀补弹：Wathe 的 {@code killPlayer} 会为击杀者补满每把已打空的德林加，这里对亡命徒之枪做同样的事。它是
     * {@code KillPlayer.AFTER} 观察者，从不应答攻击（在 {@code damage-parity.gradle} 中列为 bookkeeping）。只由
     * {@code LoneWalkerService.register} 调用一次。
     */
    static void registerReload() {
        KillPlayer.AFTER.register((victim, killer, deathReason) -> reloadSpent(killer));
    }

    /**
     * Reloads every spent Outlaw Gun {@code killer} carries, with Wathe's reload sound to the killer alone. Reads the
     * items only. / 为 {@code killer} 携带的每把已打空的亡命徒之枪补弹，并只对击杀者播放 Wathe 的补弹音效。只读取物品。
     */
    static void reloadSpent(@Nullable ServerPlayerEntity killer) {
        if (killer == null) {
            return;
        }
        PlayerInventory inventory = killer.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.getItem() instanceof OutlawGunItem && isSpent(stack)) {
                stack.set(WatheDataComponentTypes.USED, false);
                killer.playSoundToPlayer(WatheSounds.ITEM_DERRINGER_RELOAD, SoundCategory.PLAYERS, 1.0F, 1.0F);
            }
        }
    }

    public static boolean isSpent(ItemStack stack) {
        return stack.getOrDefault(WatheDataComponentTypes.USED, false);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            // Wathe's derringer kicks only when it is loaded. / Wathe 的德林加只有装弹时才有后坐。
            if (!isSpent(stack)) {
                clientFire.fire(user);
            }
            return TypedActionResult.consume(stack);
        }
        if (!(user instanceof ServerPlayerEntity shooter) || shooter.isSpectator()
                || (!shooter.isCreative() && !GameFunctions.isPlayerPlayingAndAlive(shooter))) {
            return TypedActionResult.fail(stack);
        }
        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), WatheSounds.ITEM_REVOLVER_CLICK,
                SoundCategory.PLAYERS, 0.5F, 1.0F + shooter.getRandom().nextFloat() * 0.1F - 0.05F);
        if (isSpent(stack)) {
            return TypedActionResult.fail(stack);
        }
        if (!shooter.isCreative()) {
            stack.set(WatheDataComponentTypes.USED, true);
        }
        fire(shooter, stack);
        if (!shooter.isCreative()) {
            shooter.getItemCooldownManager().set(this, LoneWalkerRules.GUN_COOLDOWN_TICKS);
        }
        return TypedActionResult.consume(stack);
    }

    /**
     * Resolves one shot of {@code shooter}: the hit, the slowing beam, the record, the muzzle flash, sound and smoke.
     * Returns the player the shot struck, or null for a miss.
     * 解析 {@code shooter} 的一次射击：命中、减速光束、记录、枪口火光、音效与烟雾。返回被击中的玩家，未命中时返回 null。
     */
    static @Nullable ServerPlayerEntity fire(ServerPlayerEntity shooter, ItemStack gun) {
        ServerWorld world = shooter.getServerWorld();
        Vec3d eyes = shooter.getEyePos();
        // The use packet sets yaw and pitch, but ProjectileUtil.getCollision reads the previous tick's head yaw.
        // 使用物品包更新水平角和俯仰角，但 ProjectileUtil.getCollision 读的是上一刻的头部水平角。
        Vec3d look = shooter.getRotationVector();
        Vec3d lineEnd = WeaponRay.clipToBlocks(world, eyes,
                eyes.add(look.multiply(LoneWalkerRules.GUN_HIT_RANGE)), shooter);
        // Rewind the target, not the walls. Use that same entry for device priority and impact particles.
        // 只回溯目标，不回溯墙体。设备拦截和命中粒子也按同一入射点计算。
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        ShriekGunTargeting.Hit<ServerPlayerEntity> hit = ShriekGunTargeting.firstHit(shooter, eyes, lineEnd,
                world.getPlayers(), candidate -> canHit(shooter, candidate, game),
                candidate -> PlayerHitboxHistory.hitVolumes(shooter, candidate, 0.0D));
        ServerPlayerEntity target = hit == null ? null : hit.target();
        Vec3d impact = hit == null ? lineEnd : eyes.add(look.multiply(Math.sqrt(hit.distanceSquared())));
        // A nearer Seeker device takes the bullet. / 更近的搜寻者设备吃下子弹。
        Vec3d device = SeekerDeviceHits.breakOnLine(shooter, eyes, lineEnd,
                hit == null ? Double.POSITIVE_INFINITY : hit.distanceSquared(), SeekerBreakSource.OUTLAW_GUN);
        if (device != null) {
            target = null;
            impact = device;
        }

        GameRecordManager.recordItemUse(shooter, Registries.ITEM.getId(gun.getItem()), target, null);
        // Who is slowed is read before the hit, so a victim the shot kills is not slowed after its death.
        // 被减速者在命中之前读取，因此被这一枪打死的受害者不会在死后再被减速。
        List<ServerPlayerEntity> slowed = playersNearBeam(shooter, eyes, eyes.add(look.multiply(LoneWalkerRules.GUN_BEAM_LENGTH)));
        if (target != null) {
            ServerPlayerEntity victim = target;
            Attacks.strike(GunBodyShot.shot(shooter, victim, GameConstants.DeathReasons.GUN)
                            .onRay(shooter, eyes, lineEnd, WatheGunRules.DERRINGER_SHOT_DAMAGE).build(),
                    () -> GameFunctions.killPlayer(victim, true, shooter, GameConstants.DeathReasons.GUN));
        }
        for (ServerPlayerEntity player : slowed) {
            if (GameFunctions.isPlayerAliveAndSurvival(player)) {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,
                        LoneWalkerRules.GUN_SLOW_TICKS, LoneWalkerRules.GUN_SLOW_AMPLIFIER, false, false, true));
            }
        }

        for (ServerPlayerEntity tracking : PlayerLookup.tracking(shooter)) {
            ServerPlayNetworking.send(tracking, new ShootMuzzleS2CPayload(shooter.getUuidAsString()));
        }
        ServerPlayNetworking.send(shooter, new ShootMuzzleS2CPayload(shooter.getUuidAsString()));
        world.spawnParticles(ParticleTypes.SMOKE, impact.x, impact.y, impact.z, 8, 0.15D, 0.15D, 0.15D, 0.02D);
        world.spawnParticles(ParticleTypes.CRIT, impact.x, impact.y, impact.z, 6, 0.2D, 0.2D, 0.2D, 0.1D);
        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 1.0F, 1.6F);
        world.playSound(null, impact.x, impact.y, impact.z,
                SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.PLAYERS, 0.35F, 1.8F);
        return target;
    }

    // Adventure-mode Wraiths are not cover. The same target gates apply to the Outlaw Knife's dash.
    // 冒险模式的冤魂不能挡枪。目标限制与亡命徒之刀的冲刺一致。
    private static boolean canHit(ServerPlayerEntity shooter, ServerPlayerEntity candidate, GameWorldComponent game) {
        if (!GameFunctions.isPlayerAliveAndSurvival(candidate)) {
            return false;
        }
        return !game.isRunning() || VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(shooter, candidate)
                && SparkFactionApi.canAffectPlayer(shooter, candidate, GameConstants.DeathReasons.GUN, game);
    }

    /**
     * Every living player other than {@code shooter} whose body comes within {@link LoneWalkerRules#GUN_SLOW_RADIUS} of
     * the beam {@code start → end}. The beam is not cut by walls (StarRailExpress's beam is not either).
     * 除 {@code shooter} 之外、身体距光束 {@code start → end} 不超过 {@link LoneWalkerRules#GUN_SLOW_RADIUS} 的每名存活玩家。
     * 光束不被墙体截断（StarRailExpress 的光束也不会）。
     */
    static List<ServerPlayerEntity> playersNearBeam(ServerPlayerEntity shooter, Vec3d start, Vec3d end) {
        double radius = LoneWalkerRules.GUN_SLOW_RADIUS;
        List<ServerPlayerEntity> near = new ArrayList<>();
        for (ServerPlayerEntity player : shooter.getServerWorld().getEntitiesByClass(ServerPlayerEntity.class,
                new Box(start, end).expand(radius),
                candidate -> candidate != shooter && GameFunctions.isPlayerAliveAndSurvival(candidate))) {
            if (nearBeam(player.getBoundingBox(), start, end, radius)) {
                near.add(player);
            }
        }
        return near;
    }

    /**
     * Whether {@code body} comes within {@code radius} of the segment {@code start → end} (the box grown by the
     * radius holds the start or is crossed by the segment). Pure.
     * {@code body} 是否距线段 {@code start → end} 不超过 {@code radius}（按半径放大的盒子包含起点或被线段穿过）。纯函数。
     */
    public static boolean nearBeam(Box body, Vec3d start, Vec3d end, double radius) {
        Box grown = body.expand(radius);
        return grown.contains(start) || grown.raycast(start, end).isPresent();
    }
}
