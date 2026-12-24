package dev.caecorthus.sparkdlc.trait.killer.escape;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mixin.minecraft.PlayerManagerAccessor;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraitService;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionTraitService;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Owns the finite escape phase separately from the round's consumed/visual memory. */
public final class LastEscapeService {
    /**
     * The Last Escape window as a protection (an immunity, both sides). Not saved, not on the wire.
     * 脱险窗口作为一项保护（免疫，双方）。不保存，也不上线路。
     */
    public static final Identifier WINDOW_PROTECTION = SparkDLC.id("last_escape_window");

    private static final Identifier SPEED = SparkDLC.id("last_escape_speed");
    private static final Map<UUID, ServerPlayerEntity> offline = new HashMap<>();
    private static boolean registered;
    private static net.minecraft.server.MinecraftServer runningServer;

    private LastEscapeService() {}

    public static void register() {
        if (registered) return;
        registered = true;
        SparkFactionApi.registerEntityCollisionExemption(entity -> entity instanceof PlayerEntity player && isActive(player));
        // The train exception retains attribution, but cannot be vetoed as friendly fire: a train death of an active
        // Last Escape holder is let through before any player-affect policy is asked.
        // 列车例外保留归因，但不能被当作友伤否决：绝处逢生生效者的坠车死亡在询问任何玩家影响策略之前即被放行。
        SparkFactionApi.registerPlayerAffectExemption(
                (actor, target, reason) -> isActive(target) && isTrainDeath(reason));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> runningServer = server);
        GameEvents.ON_GAME_START.register(mode -> {
            if (runningServer != null) runningServer.getWorlds().forEach(LastEscapeService::clearRound);
        });
        ServerTickEvents.END_WORLD_TICK.register(LastEscapeService::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            offline.remove(handler.player.getUuid());
            updateSpeed(handler.player);
            TraitWorldComponent.KEY.get(handler.player.getWorld()).sync();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (isActive(handler.player)) offline.put(handler.player.getUuid(), handler.player);
            removeSpeed(handler.player);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { offline.clear(); runningServer = null; });
    }

    /** Most players who may hold Last Escape in a round: half the round's killer count, rounded down.
     *  每局最多持有绝处逢生的人数：本局杀手人数的一半，向下取整。 */
    public static int holderCap(int killerCount) {
        return Math.max(0, killerCount) / 2;
    }

    public static boolean isActive(PlayerEntity player) {
        return player != null && TraitWorldComponent.KEY.get(player.getWorld()).isLastEscapeActive(player.getUuid());
    }

    /** No lethal hit or trait activation: only the timed window. / 不涉及致命攻击或词条触发，只给予限时保护。 */
    public static void grantWindow(ServerPlayerEntity player, int ticks) {
        TraitWorldComponent state = TraitWorldComponent.KEY.get(player.getWorld());
        state.lastEscape().grantWindow(player.getUuid(), player.getWorld().getTime() + ticks);
        player.clearActiveItem();
        updateSpeed(player);
        player.currentScreenHandler.syncState();
        state.sync();
    }

    /** Bilateral vehicle/direct-push supplement to the faction core's collision exemption; no block collision changes.
     *  双向补齐载具/直接推挤路径，不改变方块碰撞。 */
    public static boolean blocksEntityCollision(Entity first, Entity second) {
        return (first instanceof PlayerEntity firstPlayer && isActive(firstPlayer))
                || (second instanceof PlayerEntity secondPlayer && isActive(secondPlayer));
    }

    public static boolean hasGrayscale(PlayerEntity player) {
        return player != null && TraitWorldComponent.KEY.get(player.getWorld()).hasLastEscapeGrayscale(player.getUuid());
    }

    public static boolean isTrainDeath(Identifier reason) {
        return GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(reason);
    }

    public static boolean blocksDeath(PlayerEntity player, Identifier reason) {
        return isActive(player) && !isTrainDeath(reason)
                && dev.caecorthus.sparkdlc.trait.lifecycle.TerminalDeathRules.allowsLastEscape(reason);
    }

    /**
     * The window as an immunity, the same in both damage modes ({@code SparkDLC#registerProtections}): an attack on a
     * holder in the window is voided where {@link #blocksDeath} refuses its reason, the first immunity classic meets
     * (its hook, the traits' wrap in {@code TraitKillRulesMixin}, asks it through {@code ClassicProtection}). Victim side
     * only, as classic always was (2026-12-03, mode parity: the pool used to void a hit the holder answered for too; the
     * window's own attacks are refused where they start, by the Last Escape attack, gun and interaction guards, in both
     * modes). A blast still leaves a holder out of its rays altogether ({@code GrenadeBlastService.victims}): a rule voids
     * an attack, it cannot make a body let rays through.
     * 脱险窗口作为一项免疫，两种伤害模式相同（{@code SparkDLC#registerProtections}）：凡 {@link #blocksDeath} 拒绝其死因的、落在
     * 窗口内持有者身上的攻击判为无效；这是原模式遇到的第一项免疫（其钩子即 {@code TraitKillRulesMixin} 中的词条包装，经
     * {@code ClassicProtection} 询问它）。只作用于受害方，与原模式一贯相同（2026-12-03，模式互通：血量池曾经也把由持有者负责的
     * 受击判为无效；窗口内持有者自己的攻击在两种模式下都由脱险的攻击、枪械与交互守卫在发起处拒绝）。爆炸仍让持有者完全不参与其
     * 射线（{@code GrenadeBlastService.victims}）：规则只能把攻击判为无效，无法让身体放行射线。
     */
    public static ProtectionAnswer answer(Attack attack) {
        return blocksDeath(attack.victim(), attack.deathReason())
                ? ProtectionAnswer.voided()
                : ProtectionAnswer.pass();
    }

    public static boolean tryActivate(ServerPlayerEntity player) {
        var traits = TraitPlayerComponent.KEY.get(player);
        var game = GameWorldComponent.KEY.get(player.getWorld());
        if (!GameFunctions.isPlayerPlayingAndAlive(player)
                || !traits.hasActiveTrait(KillerTraits.LAST_ESCAPE)
                || !KillerTraitService.canSelectKillerTrait(game.getRole(player), traits.getActiveTraitIds())) return false;
        var worldState = TraitWorldComponent.KEY.get(player.getWorld());
        if (!worldState.lastEscape().activate(player.getUuid(), player.getWorld().getTime())) return false;
        // Mark before any psycho cleanup: armour disappearance here is not a shield absorption.
        KillerTraitService.terminateKillAttempt();
        LastEscapeKillScope.halveCooldowns(player);
        player.clearActiveItem(); // stopUsingItem would release a queued knife/bow attack.
        if (!DepressionTraitService.endPsychoForLastEscape(player)) {
            var psycho = PlayerPsychoComponent.KEY.get(player);
            if (psycho.getPsychoTicks() > 0) {
                psycho.stopPsycho();
                psycho.sync();
            }
        }
        updateSpeed(player);
        traits.revealToOwner(KillerTraits.LAST_ESCAPE);
        player.currentScreenHandler.syncState();
        worldState.sync();
        return true;
    }

    public static void onDeath(ServerPlayerEntity player) {
        var state = TraitWorldComponent.KEY.get(player.getWorld());
        state.lastEscape().onDeath(player.getUuid());
        offline.remove(player.getUuid());
        removeSpeed(player);
        state.sync();
    }

    public static void clearRound(ServerWorld world) {
        TraitWorldComponent.KEY.get(world).lastEscape().clear();
        world.getPlayers().forEach(LastEscapeService::removeSpeed);
        offline.entrySet().removeIf(entry -> entry.getValue().getWorld() == world);
        TraitWorldComponent.KEY.get(world).sync();
    }

    private static void tick(ServerWorld world) {
        // Most ticks, the lobby included, have no Last Escape running: only a leftover speed modifier can remain.
        boolean anyActive = TraitWorldComponent.KEY.get(world).lastEscape().hasAnyActive(world.getTime());
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!anyActive) {
                removeSpeed(player);
                continue;
            }
            if (isActive(player)) player.clearActiveItem();
            updateSpeed(player);
        }
        if (offline.isEmpty()) return;
        // Wathe's disconnect death was deferred by immunity. Settle it once, at the original
        // deadline, using Wathe's normal terminal route rather than leaving an immortal member.
        for (ServerPlayerEntity player : java.util.List.copyOf(offline.values())) {
            if (player.getWorld() != world) continue;
            var manager = world.getServer().getPlayerManager();
            // JOIN usually drops the old entity; also guard the pre-JOIN replacement window.
            // JOIN 通常会移除旧实体；仍须防止重连实体在 JOIN 前被旧记录结算。
            if (manager.getPlayer(player.getUuid()) != null) {
                offline.remove(player.getUuid());
                continue;
            }
            if (isActive(player)) continue;
            GameFunctions.killPlayer(player, true, null, GameConstants.DeathReasons.ESCAPED, true);
            if (!GameWorldComponent.KEY.get(world).isPlayerDead(player.getUuid())) continue;
            offline.remove(player.getUuid());
            // The disconnect save preceded this death/reset and still contains the old inventory
            // and traits. Never overwrite a replacement entity's data after death callbacks.
            // 断线存档早于本次死亡/重置，仍含旧物品与词条；死亡回调后不可覆盖重连实体。
            if (manager.getPlayer(player.getUuid()) == null) {
                ((PlayerManagerAccessor) manager).sparkdlc$savePlayerData(player);
            }
        }
    }

    private static void removeSpeed(ServerPlayerEntity player) {
        var speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SPEED);
    }

    private static void updateSpeed(ServerPlayerEntity player) {
        var speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null) return;
        // Owned Speed-II-equivalent contribution: never remove or weaken another mod's potion.
        var effect = player.getStatusEffect(StatusEffects.SPEED);
        double existing = effect == null ? 1.0 : 1.0 + 0.2 * (effect.getAmplifier() + 1);
        double amount = isActive(player) ? Math.max(0.0, 1.4 / existing - 1.0) : 0.0;
        var previous = speed.getModifier(SPEED);
        if (previous != null && Double.compare(previous.value(), amount) == 0) return;
        speed.removeModifier(SPEED);
        if (amount > 0.0) speed.addTemporaryModifier(new EntityAttributeModifier(SPEED, amount,
                EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
