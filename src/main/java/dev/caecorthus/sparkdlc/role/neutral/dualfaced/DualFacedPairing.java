package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class DualFacedPairing {
    private DualFacedPairing() {}

    public static void register() {
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (!(world instanceof ServerWorld serverWorld)) return;
            List<ServerPlayerEntity> pair = new ArrayList<>();
            for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                DualFacedPair.KEY.get(player).reset(null);
                if (DualFacedRoles.is(game.getRole(player), DualFacedRoles.INITIAL)) pair.add(player);
            }
            // Forced assignments may create extra pairs; a spare player never shares someone else's partner.
            // 强制分配可产生多组搭档，落单者不会串入其他组合。
            for (int i = 1; i < pair.size(); i += 2) {
                ServerPlayerEntity first = pair.get(i - 1);
                ServerPlayerEntity second = pair.get(i);
                DualFacedPair.KEY.get(first).reset(second.getUuid());
                DualFacedPair.KEY.get(second).reset(first.getUuid());
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                for (ServerPlayerEntity player : serverWorld.getPlayers()) DualFacedPair.KEY.get(player).reset(null);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.player;
            ServerPlayerEntity other = partnerOf(player);
            if (other == null) return;
            if (DualFacedPair.KEY.get(other).completed() == 4) DualFacedPair.KEY.get(player).markPartnerReady();
            if (DualFacedPair.KEY.get(player).completed() == 4) DualFacedPair.KEY.get(other).markPartnerReady();
        });
        TaskComplete.EVENT.register((player, task) -> {
            if (!isInitial(player) || !DualFacedPair.KEY.get(player).recordCompletion(task)) return;
            ServerPlayerEntity partner = partnerOf(player);
            if (partner != null) DualFacedPair.KEY.get(partner).markPartnerReady();
            DualFacedService.onTasksComplete(player);
        });
        DualFacedService.register();
    }

    private static boolean isInitial(PlayerEntity player) {
        return DualFacedRoles.is(GameWorldComponent.KEY.get(player.getWorld()).getRole(player), DualFacedRoles.INITIAL);
    }

    /** Wathe already generated the first task. Complete its deal BEFORE Wathe iterates the map, and return the task
     * Wathe inserts: the generated one, or a built-in in place of an appended StarRailExpress task, so the deal stays
     * Wathe's four.
     * Wathe 首次正常生成任务后、遍历任务表前补齐其他类型，保留已存在任务的进度；返回 Wathe 要插入的任务：生成的那个，
     * 或在抽到追加的残月任务时换成一个内置任务，使发牌仍是 Wathe 的四种。 */
    public static PlayerMoodComponent.TrainTask firstDeal(PlayerEntity player, PlayerMoodComponent mood,
                                                         PlayerMoodComponent.TrainTask generated) {
        if (generated == null || !isInitial(player) || !DualFacedPair.KEY.get(player).beginFirstDeal()) return generated;
        PlayerMoodComponent.TrainTask inserted = generated;
        boolean replace = ExtraMoodTasks.isExtra(generated.getType());
        for (PlayerMoodComponent.Task type : ExtraMoodTasks.builtIns()) {
            if (!replace && type == generated.getType() || mood.tasks.containsKey(type)) continue;
            PlayerMoodComponent.TrainTask task = switch (type) {
                case SLEEP -> new PlayerMoodComponent.SleepTask(GameConstants.SLEEP_TASK_DURATION);
                case OUTSIDE -> new PlayerMoodComponent.OutsideTask(GameConstants.OUTSIDE_TASK_DURATION);
                case EAT -> new PlayerMoodComponent.EatTask();
                case DRINK -> new PlayerMoodComponent.DrinkTask();
            };
            if (replace) {
                // Wathe inserts and counts this one in place of the appended task. / 由 Wathe 代替追加任务插入并计数。
                inserted = task;
                replace = false;
                continue;
            }
            mood.tasks.put(type, task);
            mood.timesGotten.merge(type, 2, (previous, ignored) -> previous + 1);
        }
        return inserted;
    }

    private static @Nullable ServerPlayerEntity partnerOf(ServerPlayerEntity player) {
        UUID id = DualFacedPair.partner(player);
        if (id == null || !(player.getServerWorld().getPlayerByUuid(id) instanceof ServerPlayerEntity partner)) return null;
        return player.getUuid().equals(DualFacedPair.partner(partner)) ? partner : null;
    }

    static void use(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !GameFunctions.isPlayerPlayingAndAlive(player) || player.isSpectator()
                || NoellesTaotieSeekerBridge.isSwallowed(player) || NoellesSilenceBridge.isSilenced(player)
                || SparkTraitsApi.isRoleSkillBlocked(player) || GrandWitchFearService.denyRoleSkillIfFeared(player)) return;
        DualFacedPair state = DualFacedPair.KEY.get(player);
        if (DualFacedRoles.is(game.getRole(player), DualFacedRoles.AVENGER)) {
            long now = player.getWorld().getTime();
            if (now < state.revealReady()) return;
            UUID target = DualFacedService.revengeTarget(player);
            if (target != null) state.reveal(target, now);
            return;
        }
        if (!isInitial(player) || state.completed() != 4 || state.proposed()) return;
        ServerPlayerEntity partner = partnerOf(player);
        if (partner == null || !isInitial(partner) || !GameFunctions.isPlayerPlayingAndAlive(partner)
                || partner.isSpectator() || DualFacedPair.KEY.get(partner).completed() != 4
                || !aimsAt(player, partner)) return;
        // Forced roles can draw a second pair; only one oath runs at a time, and the later pair is told so.
        // 强制分配可能产生第二对；同一时间只进行一组影誓，后来的一对会收到提示。
        if (DualFacedRound.KEY.get(player.getServerWorld()).phase != DualFacedRound.Phase.UNBOUND) {
            player.sendMessage(Text.translatable("message.sparkdlc.dual_faced.oath_taken"), true);
            return;
        }
        if (DualFacedPair.KEY.get(partner).proposed()) {
            DualFacedService.onOath(partner, player);
        } else {
            state.propose();
            player.sendMessage(Text.translatable("message.sparkdlc.dual_faced.proposed"), true);
            partner.sendMessage(Text.translatable("message.sparkdlc.dual_faced.incoming"), true);
        }
    }

    private static boolean aimsAt(ServerPlayerEntity player, ServerPlayerEntity partner) {
        Vec3d start = player.getEyePos();
        Vec3d end = player.raycast(3.0D, 1.0F, false).getPos();
        Vec3d delta = end.subtract(start);
        EntityHitResult hit = ProjectileUtil.raycast(player, start, end, player.getBoundingBox().stretch(delta).expand(1),
                entity -> !entity.isSpectator() && entity.canHit(), delta.lengthSquared());
        return hit != null && hit.getEntity() == partner;
    }
}
