package dev.caecorthus.sparkdlc.compat.mapcontent.player;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import dev.caecorthus.sparkdlc.health.StaminaCorrection;
import dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheAttributes;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * Applies the map's player baseline ({@link MapPlayerSettings}) to every player in a world whose round is running: base movement speed and
 * base maximum stamina, each as one {@code ADD_MULTIPLIED_TOTAL} modifier (value = multiplier − 1), so
 * they multiply with every role, trait, injury and item modifier instead of replacing them. Wathe's speed
 * override keeps the ratio of the movement-speed attribute to its base, so the speed modifier carries
 * through it; Wathe's stamina cap is the {@code MAX_SPRINT_TIME} attribute value, so the cap modifier
 * does too. Both attributes are tracked, so the client predicts with the same values.
 * <p>
 * Stamina recovery scales with the cap ({@link #scaleRegen}): Wathe regenerates a fixed 0.25 per tick, so
 * on its own a 3× cap would take three times as long to refill. The gained amount of each tick is scaled
 * by the same multiplier, and so is the stamina level that ends exhaustion, so an empty bar refills and
 * unlocks sprinting in the same time at any multiplier.
 * 在对局中应用地图玩家基准（{@link MapPlayerSettings}）：基础移速与基础体力上限，各为一个
 * {@code ADD_MULTIPLIED_TOTAL} 修饰符（值 = 倍率 − 1），与职业、词条、伤病与物品修饰符相乘而非取代。Wathe 的
 * 移速覆盖保留移速属性与其基础值之比，所以移速修饰符能穿透；Wathe 的体力上限即 {@code MAX_SPRINT_TIME}
 * 属性值，所以上限修饰符同样生效。两个属性都会同步，客户端以相同数值预测。体力恢复随上限缩放：Wathe 每刻
 * 固定恢复 0.25，单靠上限 3× 会让回满耗时变为三倍；因此每刻恢复量与解除力竭的体力线都乘以同一倍率，任何倍率下
 * 空槽回满、重新可疾跑的时间都不变。
 */
public final class MapPlayerBaselineService {
    public static final Identifier MOVE_SPEED_MODIFIER_ID = SparkDLC.id("map_move_speed");
    public static final Identifier MAX_STAMINA_MODIFIER_ID = SparkDLC.id("map_max_stamina");
    private static final int REFRESH_INTERVAL_TICKS = 10;
    /** Wathe's regeneration per tick, also its exhaustion-exit factor. / Wathe 每刻恢复量，也是其解除力竭系数。 */
    private static final float BASE_REGEN = 0.25F;
    /** Wathe truncates the cap to an int, and 200 × (1 − 0.9) is 19.999…; a hair above keeps 0.1× at 20. /
     * Wathe 把上限截断为整数，而 200 × (1 − 0.9) 为 19.999…；略微上浮使 0.1× 仍为 20。 */
    private static final double CAP_EPSILON = 1.0E-6;
    private static boolean registered;

    private MapPlayerBaselineService() {
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % REFRESH_INTERVAL_TICKS != 0) return;
            Map<ServerWorld, double[]> perWorld = new IdentityHashMap<>();
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                refresh(player, perWorld);
            }
        });
        ResetPlayer.EVENT.register(player -> {
            if (player instanceof ServerPlayerEntity server) clear(server);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                refresh(player, new IdentityHashMap<>()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) clear(player);
        });
    }

    private static void refresh(ServerPlayerEntity player, Map<ServerWorld, double[]> perWorld) {
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        // In-round only, whatever the game mode. / 只在对局中生效，与游戏模式无关。
        if (game == null || !game.isRunning()) {
            clear(player);
            return;
        }
        double[] multipliers = perWorld.computeIfAbsent(world, MapPlayerBaselineService::multipliers);
        set(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, MOVE_SPEED_MODIFIER_ID, multipliers[0] - 1.0);
        setStamina(player, multipliers[1]);
    }

    /**
     * Sets the cap modifier and keeps the bar's fill fraction: Wathe fills the bar to the unmodified cap at round
     * start, so without this a 3× map would start every player at a third. / 设置上限修饰符并保持体力条的填充比例：
     * Wathe 在开局时按未修改的上限填满体力，否则 3× 地图上每名玩家开局只有三分之一。
     */
    private static void setStamina(ServerPlayerEntity player, double multiplier) {
        double value = multiplier == 1.0 ? 0.0 : multiplier - 1.0 + CAP_EPSILON;
        if (!set(player, WatheAttributes.MAX_SPRINT_TIME, MAX_STAMINA_MODIFIER_ID, value)) return;
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        int oldMax = stamina.getMaxSprintTime();
        EntityAttributeInstance cap = player.getAttributeInstance(WatheAttributes.MAX_SPRINT_TIME);
        int newMax = cap == null ? oldMax : (int) cap.getValue();
        // Rescale against the caps Wathe actually uses (the cached int and the new truncated value), and update
        // the cached cap with it: in a world whose round is not running Wathe never refreshes it. / 按 Wathe
        // 实际使用的上限（缓存整数与新的截断值）缩放，并一并更新缓存上限：对局未进行的世界里 Wathe 不会刷新它。
        if (oldMax > 0 && newMax > 0 && !stamina.isInfiniteStamina()) {
            StaminaCorrection.set(stamina, Math.min(newMax, stamina.getSprintingTicks() * newMax / (float) oldMax));
            stamina.setMaxSprintTime(newMax);
        }
        stamina.sync();
    }

    private static double[] multipliers(ServerWorld world) {
        var runtime = NativeSlimeWorld.find(world);
        if (runtime != null) {
            return new double[]{runtime.playerMultiplier(MapPlayerSettings.Field.MOVE_SPEED),
                    runtime.playerMultiplier(MapPlayerSettings.Field.MAX_STAMINA)};
        }
        var document = MapTaskService.configuration(world);
        return new double[]{MapPlayerSettings.get(document, MapPlayerSettings.Field.MOVE_SPEED),
                MapPlayerSettings.get(document, MapPlayerSettings.Field.MAX_STAMINA)};
    }

    /** Takes both modifiers off, touching only what is there. / 移除两个修饰符，只动已存在的。 */
    public static void clear(ServerPlayerEntity player) {
        set(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, MOVE_SPEED_MODIFIER_ID, 0.0);
        setStamina(player, 1.0);
    }

    /** Makes the {@code ADD_MULTIPLIED_TOTAL} modifier {@code id} equal {@code value} (0: absent); returns whether it changed. */
    private static boolean set(ServerPlayerEntity player, RegistryEntry<EntityAttribute> attribute, Identifier id, double value) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) return false;
        EntityAttributeModifier current = instance.getModifier(id);
        if (Math.abs(value) < 1.0E-9) {
            if (current == null) return false;
            instance.removeModifier(id);
            return true;
        }
        if (current != null && current.value() == value
                && current.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
            return false;
        }
        if (current != null) instance.removeModifier(id);
        instance.addTemporaryModifier(new EntityAttributeModifier(id, value, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        return true;
    }

    /**
     * Stamina before Wathe's sprint tick, or NaN for a player this side does not simulate (other players on a
     * client). / Wathe 疾跑刻之前的体力；本端不模拟的玩家（客户端上的其他玩家）返回 NaN。
     */
    public static float capture(PlayerEntity player) {
        if (!(player instanceof ServerPlayerEntity) && !player.isMainPlayer()) return Float.NaN;
        return PlayerStaminaComponent.KEY.get(player).getSprintingTicks();
    }

    public static boolean captureExhausted(PlayerEntity player) {
        return PlayerStaminaComponent.KEY.get(player).isExhausted();
    }

    /**
     * Scales this tick's stamina recovery and the exhaustion exit line by the map's stamina multiplier, at the
     * end of {@code tickMovement}. Runs on the server for every player and on a client for its own player, like
     * Wathe's own regeneration, so the bar fills at the server's rate; the server stays the authority.
     * 在 {@code tickMovement} 末尾按地图体力倍率缩放本刻体力恢复量与解除力竭的体力线。服务端对所有玩家、客户端对本地
     * 玩家执行，与 Wathe 自身的恢复一致，体力条按服务端速率增长；服务端仍是权威。
     */
    public static void scaleRegen(PlayerEntity player, float previous, boolean wasExhausted) {
        if (Float.isNaN(previous)) return;
        double multiplier = staminaMultiplier(player);
        if (multiplier == 1.0) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        // Wathe only runs its stamina tick for players it counts as alive (not spectator, not creative); the
        // correction follows the same tick. / Wathe 只对其视为存活（非旁观、非创造）的玩家执行体力刻；修正跟随同一刻。
        if (game == null || !game.isRunning() || !GameFunctions.isPlayerAliveAndSurvival(player)) return;
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        int max = stamina.getMaxSprintTime();
        if (max <= 0 || stamina.isInfiniteStamina()) return;
        float current = stamina.getSprintingTicks();
        float next = current;
        if (!player.isSprinting() && current > previous) {
            // Wathe has already clamped this tick's gain to the cap; near the top that hides the real gain,
            // so it is at least Wathe's base 0.25. / Wathe 已把本刻增量夹到上限；接近满格时会掩盖真实增量，
            // 因此至少按 Wathe 的基础 0.25 计。
            float gain = current >= max ? Math.max(current - previous, BASE_REGEN) : current - previous;
            next = (float) Math.min(max, previous + gain * multiplier);
        }
        boolean exhausted = stamina.isExhausted();
        if (wasExhausted) {
            // Wathe ends exhaustion when the stamina before this tick's recovery reaches a fixed level; scale
            // that level with the cap so the lockout lasts the same time, never above the cap so a small cap
            // can still recover. / Wathe 在本刻恢复之前的体力达到固定线时解除力竭；该线随上限缩放，使锁定
            // 时长不变，且不超过上限，使小上限仍能解除。
            float exit = (float) Math.min(max, stamina.getExhaustionRecoveryTicks() * BASE_REGEN * multiplier);
            exhausted = previous < exit;
        }
        if (next != current) StaminaCorrection.set(stamina, next);
        if (exhausted != stamina.isExhausted()) {
            stamina.setExhausted(exhausted);
            if (exhausted) player.setSprinting(false);
        }
    }

    /**
     * The stamina multiplier this player carries, read from its own cap modifier, so a client predicts with
     * the server's value without a separate sync. / 该玩家携带的体力倍率，从其自身的上限修饰符读取，客户端无需额外同步
     * 即可按服务端数值预测。
     */
    private static double staminaMultiplier(PlayerEntity player) {
        EntityAttributeInstance instance = player.getAttributeInstance(WatheAttributes.MAX_SPRINT_TIME);
        if (instance == null) return 1.0;
        EntityAttributeModifier modifier = instance.getModifier(MAX_STAMINA_MODIFIER_ID);
        return modifier == null ? 1.0 : 1.0 + modifier.value();
    }
}
