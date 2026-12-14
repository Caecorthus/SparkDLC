package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 夏目安安's task marks (owner 2026-12-14). A skill-1 cast ({@link NatsumeService#cast}, never a Book Fangs bite) on a
 * player with real sanity (the effective mood type, after traits) who holds at least one unfinished Wathe task marks that player for
 * {@link NatsumeRules#TASK_MARK_TICKS} (45 s): pink in her instinct view (client {@code NatsumeTaskMarkInstinctHooks}).
 * If the player completes any task first ({@code TaskComplete}, or a Bell Ringer Echo or purple task, whose
 * {@code TaskComplete} is suppressed, or a finished map scene task or minigame, {@code MapTaskService}), the mark ends
 * with no reward. If the 45 s run out first, she gets {@link NatsumeRules#TASK_MARK_REWARD}
 * coins on her own wallet (Wathe's {@code addToBalance}, ordinary killer income) and a chat line, and the mark ends.
 * One reward per mark; a new cast on a marked player starts the 45 s again. The mark ends silently when the marked
 * player dies, leaves the round or goes offline, and all her marks end silently when she dies, is no longer an active
 * 夏目安安 (role change), disconnects, or the round ends. State: {@link NatsumeComponent} on her, server only and never
 * saved; the owner receives the marked players for the outline. Server thread only.
 * 夏目安安的任务标记（所有者 2026-12-14）。技能一的施放（{@link NatsumeService#cast}，书页尖牙的撕咬不算）落在拥有真实理智（按词条后的有效理智类型）、
 * 且至少持有一项未完成 Wathe 任务的玩家身上时，标记该玩家 {@link NatsumeRules#TASK_MARK_TICKS}（45 秒）：在她的本能视野中显示
 * 粉色（客户端 {@code NatsumeTaskMarkInstinctHooks}）。若该玩家先完成任意一项任务（{@code TaskComplete}，或其
 * {@code TaskComplete} 被屏蔽的敲钟人回响任务与紫色任务，或完成的地图场景任务与小游戏，{@code MapTaskService}），标记结束且没有奖励。若 45 秒先到，她的个人钱包获得
 * {@link NatsumeRules#TASK_MARK_REWARD} 金币（Wathe 的 {@code addToBalance}，普通杀手收入）并收到一条聊天提示，标记结束。每个标记
 * 只奖励一次；对已被标记的玩家再次施放会重新计时 45 秒。被标记者死亡、离开对局或离线时标记静默结束；她死亡、不再是活动的
 * 夏目安安（职业变更）、断线或回合结束时，她的全部标记静默结束。状态在她的 {@link NatsumeComponent} 上，仅服务端且不存档；
 * 本人收到被标记者名单用于描边。仅限服务端线程。
 */
public final class NatsumeTaskMarks {
    private NatsumeTaskMarks() {
    }

    /**
     * After a skill-1 cast took hold: marks {@code target} (or starts its mark again) when {@link NatsumeRules#marksTaskTarget}
     * allows. / 技能一施放生效后：若 {@link NatsumeRules#marksTaskTarget} 允许，则标记 {@code target}（或重新计时）。
     */
    static void onCast(ServerPlayerEntity caster, ServerPlayerEntity target, GameWorldComponent game) {
        // Effective mood (trait.api): a Conscience killer runs real sanity and real tasks; an Impostor civilian does not.
        // 有效理智（trait.api）：善良杀手拥有真实理智与真实任务；内鬼平民则没有。
        boolean realMood = SparkTraitsApi.effectiveMoodType(target, game.getRole(target)) == Role.MoodType.REAL;
        if (!NatsumeRules.marksTaskTarget(caster.getUuid().equals(target.getUuid()), realMood,
                !PlayerMoodComponent.KEY.get(target).tasks.isEmpty())) {
            return;
        }
        NatsumeComponent.KEY.get(caster).putTaskMark(target.getUuid(),
                caster.getWorld().getTime() + NatsumeRules.TASK_MARK_TICKS);
    }

    /**
     * {@code player} completed a task: every mark on it ends, unpaid. Wathe's {@code TaskComplete} and the Echo / purple-task
     * completion seam ({@code PlayerMoodComponentBellEchoMixin}) and the map scene tasks ({@code MapTaskService}) call this. / {@code player} 完成了一项任务：其身上的所有标记结束且不奖励。Wathe 的
     * {@code TaskComplete} 与回响 / 紫色任务完成接缝（{@code PlayerMoodComponentBellEchoMixin}）与地图场景任务（{@code MapTaskService}）都会调用这里。
     */
    public static void onTaskCompleted(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        UUID target = player.getUuid();
        // Every world: a caster in another world still drops her mark. / 遍历所有世界：在其他世界的施放者同样移除标记。
        for (ServerWorld world : server.getWorlds()) {
            for (ServerPlayerEntity caster : world.getPlayers()) {
                NatsumeComponent.KEY.get(caster).removeTaskMark(target);
            }
        }
    }

    /**
     * Each server tick of an active 夏目安安: ends the marks of players who are gone or no longer alive in the round,
     * and pays the ones whose deadline passed. / 活动的夏目安安每个服务端刻调用：结束已离开或不再存活于对局中的被标记者的标记，
     * 并为期限已过的标记发放奖励。
     */
    static void tick(ServerPlayerEntity caster, NatsumeComponent state, long now) {
        Map<UUID, Long> marks = state.taskMarks();
        if (marks.isEmpty()) {
            return;
        }
        MinecraftServer server = caster.getServer();
        for (Map.Entry<UUID, Long> mark : List.copyOf(marks.entrySet())) {
            ServerPlayerEntity target = server == null ? null : server.getPlayerManager().getPlayer(mark.getKey());
            if (target == null || !GameFunctions.isPlayerPlayingAndAlive(target) || target.isSpectator()) {
                state.removeTaskMark(mark.getKey());
            } else if (now >= mark.getValue() && state.removeTaskMark(mark.getKey())) {
                pay(caster, target);
            }
        }
    }

    private static void pay(ServerPlayerEntity caster, ServerPlayerEntity target) {
        PlayerShopComponent.KEY.get(caster).addToBalance(NatsumeRules.TASK_MARK_REWARD);
        caster.sendMessage(Text.translatable("message.sparkdlc.natsume.task_mark_reward",
                target.getGameProfile().getName(), NatsumeRules.TASK_MARK_REWARD).formatted(Formatting.LIGHT_PURPLE),
                false);
    }
}
