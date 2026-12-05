package dev.caecorthus.sparkdlc.role.killer.blackraven;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.record.AchievementRecords;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.UUID;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/** Server-authoritative Perception activation, accumulation, and cleanup. */
public final class BlackRavenPerceptionService {
    private static final int MAINTAINED_BLINDNESS_TICKS = 40;

    private BlackRavenPerceptionService() {
    }

    public static boolean activate(ServerPlayerEntity player) {
        UUID matchId = BlackRavenMatch.currentId();
        if (matchId == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        BlackRavenPerceptionPlayerComponent component = BlackRavenPerceptionPlayerComponent.KEY.get(player);
        if (component.isActive()) {
            return false;
        }
        if (!matchId.equals(component.matchId())) {
            component.bindMatch(matchId);
        }
        boolean ownsBlindness = !player.hasStatusEffect(StatusEffects.BLINDNESS);
        if (!component.begin(BlackRavenRules.PERCEPTION_ACTIVE_TICKS, ownsBlindness)) {
            return false;
        }
        maintainBlindness(player);
        return true;
    }

    public static void tick(ServerPlayerEntity player, BlackRavenPerceptionPlayerComponent component) {
        UUID currentMatch = BlackRavenMatch.currentId();
        Role role = GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player);
        if (!component.isActive()) {
            // State left over from another match is dropped with the kit; inside its own match the record stays
            // whatever the role is now (owner 2026-12-01: the ledger's pages follow the holder, not the role).
            // 其他对局遗留的状态连同装备一并清除；在原对局内，无论现在是什么职业都保留记录（所有者 2026-12-01：
            // 感知册的册页跟随持有者，而不是职业）。
            if (component.hasRoundState() && !BlackRavenRules.shouldPreservePerceptionRoundState(
                    component.matchId(),
                    currentMatch
            )) {
                clearForRoleLossOrDeath(player);
                BlackRavenLoadoutService.removeOwnedItems(player);
                return;
            }
            BlackRavenLoadoutService.restoreLedgerIfNeeded(player);
            return;
        }
        if (currentMatch == null || !currentMatch.equals(component.matchId())
                || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            forceEnd(player, component, true);
            return;
        }
        if (!BlackRavenRules.isBlackRaven(role)) {
            // The window is the role's skill; what it already recorded stays. / 感知窗口是职业的技能；已记录的内容保留。
            forceEnd(player, component, false);
            return;
        }

        maintainBlindness(player);
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        // Read once per tick: nothing in the scan moves the player or the crow. / 每刻只读取一次：扫描过程不会移动玩家或乌鸦。
        Vec3d center = BlackRavenPerceptionCenter.of(player);
        for (ServerPlayerEntity target : player.getServerWorld().getPlayers()) {
            if (target == player
                    || !GameFunctions.isPlayerPlayingAndAlive(target)
                    || GameFunctions.isPlayerSpectatingOrCreative(target)
                    || !BlackRavenRules.isWithinPerceptionRadius(center.squaredDistanceTo(target.getPos()))) {
                continue;
            }
            Role targetRole = game.getRole(target);
            if (targetRole == null) {
                continue;
            }
            boolean revealed = component.accumulate(target.getUuid(), 1, () -> new BlackRavenIdentitySnapshot(
                    target.getUuid(),
                    target.getGameProfile().getName()
            ));
            if (revealed) {
                // Achievement record W6 (frozen fields): the reveal itself, with the target's real role read from the
                // game here; the snapshot no longer holds a role.
                // 成就记录 W6（字段冻结）：揭示本身，目标真实职业在此处从对局读取；快照已不再记录职业。
                AchievementRecords.blackRavenPerceived(player, target, targetRole, game);
            }
        }

        int remainingTicks = component.decrementActiveTicks();
        if (remainingTicks <= 0) {
            finishNaturally(player, component);
        } else if (remainingTicks % 20 == 0) {
            component.syncOwner();
        }
        BlackRavenLoadoutService.restoreLedgerIfNeeded(player);
    }

    public static void bindCurrentMatch(ServerPlayerEntity player) {
        UUID matchId = BlackRavenMatch.currentId();
        BlackRavenPerceptionPlayerComponent component = BlackRavenPerceptionPlayerComponent.KEY.get(player);
        if (matchId == null) {
            component.clear();
            return;
        }
        component.bindMatch(matchId);
    }

    public static void clearForRoleLossOrDeath(ServerPlayerEntity player) {
        BlackRavenPerceptionPlayerComponent component = BlackRavenPerceptionPlayerComponent.KEY.get(player);
        removeOwnedBlindness(player, component);
        component.clear();
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        witch.clearDeferredCooldownState();
        witch.sync();
    }

    /**
     * Role loss inside the match: the running window ends and its blindness and deferred cooldown go, but the
     * completed snapshots stay as the pages of the ledger the player keeps.
     * 对局内失去职业：结束进行中的窗口并移除其失明与延迟冷却，但已完成的快照保留，作为玩家所保留感知册的册页。
     */
    public static void endForRoleLoss(ServerPlayerEntity player) {
        forceEnd(player, BlackRavenPerceptionPlayerComponent.KEY.get(player), false);
    }

    public static void cancelForDisconnect(ServerPlayerEntity player) {
        BlackRavenPerceptionPlayerComponent component = BlackRavenPerceptionPlayerComponent.KEY.get(player);
        forceEnd(player, component, false);
    }

    private static void finishNaturally(
            ServerPlayerEntity player,
            BlackRavenPerceptionPlayerComponent component
    ) {
        removeOwnedBlindness(player, component);
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        witch.startDeferredCooldownNow();
        witch.sync();
        component.syncOwner();
    }

    private static void forceEnd(
            ServerPlayerEntity player,
            BlackRavenPerceptionPlayerComponent component,
            boolean clearKnowledge
    ) {
        removeOwnedBlindness(player, component);
        if (clearKnowledge) {
            component.clear();
        } else {
            component.cancelActivePreservingKnowledge();
        }
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        witch.clearDeferredCooldownState();
        witch.sync();
    }

    private static void maintainBlindness(ServerPlayerEntity player) {
        player.addStatusEffect(new StatusEffectInstance(
                StatusEffects.BLINDNESS,
                MAINTAINED_BLINDNESS_TICKS,
                0,
                false,
                false,
                true
        ));
    }

    private static void removeOwnedBlindness(
            ServerPlayerEntity player,
            BlackRavenPerceptionPlayerComponent component
    ) {
        if (component.ownsBlindness()) {
            player.removeStatusEffect(StatusEffects.BLINDNESS);
        }
        component.releaseBlindnessOwnership();
    }
}
