package dev.caecorthus.sparkdlc.role.killer.phantom;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.caecorthus.sparkdlc.replay.role.RoleKitReplayFormatters;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 幽灵背包隐身的服务端权威逻辑。
 *
 * <p>Owner, 2026-12-15: hiding another player and hiding oneself share one cooldown. Both read and write NoellesRoles'
 * {@code AbilityPlayerComponent}, so using either locks both, and whatever touches the ability cooldown (the opening
 * cooldown, forced cooldowns, the Timekeeper's refresh, a disguise swap) covers both without a second counter.
 * 所有者 2026-12-15：给别人隐身和给自己隐身共用一个冷却。两者都读写 NoellesRoles 的 {@code AbilityPlayerComponent}，
 * 因此用了任意一个，两个都进入冷却；凡是影响技能冷却的（开局冷却、强制冷却、计时员刷新、伪装切换）也同时作用于两者，
 * 不需要第二份计数。</p>
 */
public final class PhantomBackpackService {
    private PhantomBackpackService() {
    }

    public static void clearPlayer(ServerPlayerEntity player) {
        PhantomBackpackTargetComponent.KEY.get(player).reset();
    }

    public static void tryUseBackpackInvisibility(ServerPlayerEntity phantom, UUID targetUuid) {
        if (phantom == null || targetUuid == null) {
            return;
        }

        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(phantom.getWorld());
        if (!gameWorld.isRole(phantom, Noellesroles.PHANTOM) || !canUseBackpackAbility(phantom)) {
            return;
        }

        AbilityPlayerComponent ability = AbilityPlayerComponent.KEY.get(phantom);
        if (ability.getCooldown() > 0) {
            return;
        }

        // 只要合法幽灵点击了背包按钮，就先进入冷却，避免用非法 UUID 试探目标状态。
        ability.setCooldown(PhantomBackpackRules.COOLDOWN_TICKS);

        ServerPlayerEntity target = phantom.getServer().getPlayerManager().getPlayer(targetUuid);
        if (!isValidTarget(phantom, target)) {
            return;
        }

        target.addStatusEffect(new StatusEffectInstance(
                StatusEffects.INVISIBILITY,
                PhantomBackpackRules.INVISIBILITY_DURATION_TICKS,
                0,
                true,
                false,
                true
        ));
        PhantomBackpackTargetComponent.KEY.get(target).startInvisibility();
        recordInvisibilityStarted(phantom, target);
    }

    private static boolean canUseBackpackAbility(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player)
                && GameFunctions.isPlayerAliveAndSurvival(player)
                && !SwallowedPlayerComponent.isPlayerSwallowed(player);
    }

    private static boolean isValidTarget(ServerPlayerEntity user, @Nullable ServerPlayerEntity target) {
        return target != null
                && target.getServerWorld() == user.getServerWorld()
                && !target.getUuid().equals(user.getUuid())
                && DirectSkillTargeting.allows(user, target)
                && GameFunctions.isPlayerPlayingAndAlive(target)
                && GameFunctions.isPlayerAliveAndSurvival(target)
                && !SwallowedPlayerComponent.isPlayerSwallowed(target);
    }

    private static void recordInvisibilityStarted(ServerPlayerEntity phantom, ServerPlayerEntity target) {
        if (!(phantom.getWorld() instanceof ServerWorld serverWorld)) {
            return;
        }

        NbtCompound extra = new NbtCompound();
        extra.putUuid("target", target.getUuid());
        GameRecordManager.recordGlobalEvent(
                serverWorld,
                RoleKitReplayFormatters.PHANTOM_BACKPACK_INVISIBILITY_STARTED,
                phantom,
                extra
        );
    }
}
