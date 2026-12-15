package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 夏目安安's purple tasks (the "安安特殊任务"): when a Book Fangs hypnosis window runs out naturally, the victim's Wathe
 * tasks are replaced by all four Wathe task types at once (sleep, go outside, eat, drink), marked in
 * {@link NatsumeComponent#purpleMask()}. They have no time limit; while any is pending Wathe hands out no new task;
 * completing one pays no money and fires no {@code TaskComplete}, and gives only {@link NatsumeRules#PURPLE_SANITY_REWARD}
 * sanity; each pending one drains {@link NatsumeRules#PURPLE_DRAIN_MULTIPLIER} times Wathe's per-task drain. The mood
 * seams are in {@code PlayerMoodComponentBellEchoMixin}, which only asks this class. The Bell Ringer's Echo wins: an
 * Echo landing on a purple holder drops the purple tasks ({@link #dropForEcho}), and a player holding an Echo gets
 * none ({@link #assign}). Planner recommendations and slips, and the Minimalism refresh, leave a purple holder's task
 * map alone (they ask {@link #hasPurple}).
 * 夏目安安的紫色任务（“安安特殊任务”）：书页尖牙的催眠窗口自然结束时，受害者的 Wathe 任务被同时替换为全部四种 Wathe 任务
 * （睡觉、去室外、进食、喝饮料），并记录在 {@link NatsumeComponent#purpleMask()} 中。它们没有时限；只要还有未完成的紫色任务，
 * Wathe 就不发放新任务；完成一项不发金币、不触发 {@code TaskComplete}，只回复 {@link NatsumeRules#PURPLE_SANITY_REWARD} 理智；
 * 每项未完成的紫色任务按 Wathe 单任务消耗的 {@link NatsumeRules#PURPLE_DRAIN_MULTIPLIER} 倍消耗理智。情绪接缝在
 * {@code PlayerMoodComponentBellEchoMixin} 中，它只询问本类。敲钟人的回响优先：回响落在持有紫色任务的玩家身上时清除紫色任务
 * （{@link #dropForEcho}），持有回响的玩家不会获得紫色任务（{@link #assign}）。规划大师的推荐与任务单、极简主义的补刷都不改动
 * 持有紫色任务的玩家的任务表（它们询问 {@link #hasPurple}）。
 */
public final class NatsumePurpleTasks {
    private static final PlayerMoodComponent.Task[] TASKS = ExtraMoodTasks.builtIns(); // Wathe's own four only / 仅 Wathe 自己的四种

    private NatsumePurpleTasks() {
    }

    /**
     * Server: replaces every Wathe task of {@code player} with the four purple tasks. The cleared tasks pay nothing
     * (no sanity, no money, no {@code TaskComplete}); {@code timesGotten} is left untouched, so Wathe's later task odds do
     * not change (the Bell Ringer Echo precedent). A player holding a Bell Ringer Echo, or no longer active in an ACTIVE
     * round, gets none. The mask is synced before the mood, so the owner's HUD never shows them as ordinary lines.
     * 服务端：把 {@code player} 的全部 Wathe 任务替换为四项紫色任务。被清除的任务不结算（不回理智、不发金币、不触发
     * {@code TaskComplete}）；不改动 {@code timesGotten}，因此 Wathe 之后的任务概率不变（沿用敲钟人回响的先例）。持有敲钟人回响、
     * 或已不在 ACTIVE 对局中活动的玩家不会获得。掩码先于情绪组件同步，使本人 HUD 不会把它们显示为普通任务行。
     */
    public static void assign(ServerPlayerEntity player) {
        if (BellRingerEchoRuntime.holdsNormalTasks(player) || !NatsumeService.active(player)) {
            return;
        }
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        mood.tasks.clear();
        int mask = 0;
        for (PlayerMoodComponent.Task type : TASKS) {
            mood.tasks.put(type, create(type));
            mask |= bit(type);
        }
        NatsumeComponent.KEY.get(player).setPurpleMask(mask);
        mood.sync();
    }

    /**
     * Server, silent: removes the purple tasks still pending from Wathe's task map and clears the mask, with no
     * penalty, pay or message. Ordinary tasks are left alone.
     * 服务端，静默：从 Wathe 任务表中移除仍未完成的紫色任务并清空掩码，不惩罚、不结算、不提示。普通任务不受影响。
     */
    public static void clear(ServerPlayerEntity player) {
        NatsumeComponent state = NatsumeComponent.KEY.get(player);
        int mask = state.purpleMask();
        if (mask == 0) {
            return;
        }
        state.setPurpleMask(0);
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.getNullable(player);
        if (mood == null) {
            return;
        }
        boolean removed = false;
        for (PlayerMoodComponent.Task type : TASKS) {
            if ((mask & bit(type)) != 0) {
                removed |= mood.tasks.remove(type) != null;
            }
        }
        if (removed) {
            mood.sync();
        }
    }

    /**
     * Server, silent: a Bell Ringer Echo is about to land on {@code player}. Drops the purple tasks ({@link #clear})
     * and the pending "purple tasks when the hypnosis ends" flag, so the Echo wins both ways.
     * 服务端，静默：敲钟人的回响即将落在 {@code player} 身上。清除紫色任务（{@link #clear}）以及待生效的“催眠结束时发放紫色任务”
     * 标志，使回响在两个方向上都优先。
     */
    public static void dropForEcho(ServerPlayerEntity player) {
        clear(player);
        NatsumeComponent.KEY.get(player).setPurpleOnEnd(false);
    }

    /**
     * Both sides: whether {@code player} has any purple task pending (the client reads the owner-synced mask).
     * 双端：{@code player} 是否有未完成的紫色任务（客户端读取仅同步给本人的掩码）。
     */
    public static boolean hasPurple(PlayerEntity player) {
        return NatsumeComponent.KEY.get(player).hasAnyPurple();
    }

    /** Both sides: whether {@code type} is one of {@code player}'s purple tasks. / 双端：{@code type} 是否为该玩家的紫色任务。 */
    public static boolean isPurple(PlayerEntity player, @Nullable PlayerMoodComponent.Task type) {
        return NatsumeComponent.KEY.get(player).hasPurple(type);
    }

    /**
     * Mixin seam (server): when {@code completed} is one of {@code player}'s purple tasks, clears that bit and returns
     * true, so the caller swaps in the suppressed {@code TaskComplete} invoker. Wathe's (halved) sanity and the
     * task-complete arrow have already happened by then and are kept.
     * Mixin 接口（服务端）：若完成的任务是该玩家的紫色任务，则清除该位并返回 true，由调用方换用被屏蔽的 {@code TaskComplete}
     * 调用器。Wathe（减半后）的理智回复与任务完成箭头此前已发生并予以保留。
     */
    public static boolean consumeCompletion(PlayerEntity player, @Nullable PlayerMoodComponent.TrainTask completed) {
        if (completed == null || player.getWorld().isClient) {
            return false;
        }
        NatsumeComponent state = NatsumeComponent.KEY.get(player);
        if (!state.hasPurple(completed.getType())) {
            return false;
        }
        state.setPurpleMask(state.purpleMask() & ~bit(completed.getType()));
        return true;
    }

    /**
     * Mixin seam (both sides): Wathe's per-task drain for a purple holder, times
     * {@link NatsumeRules#PURPLE_DRAIN_MULTIPLIER}. Every task such a player holds is purple, since generation is held.
     * Mixin 接口（双端）：持有紫色任务的玩家的 Wathe 单任务消耗乘以 {@link NatsumeRules#PURPLE_DRAIN_MULTIPLIER}。由于任务生成
     * 被暂停，这样的玩家持有的每项任务都是紫色任务。
     */
    public static float scaleDrain(PlayerEntity player, float drain) {
        return hasPurple(player) ? drain * NatsumeRules.PURPLE_DRAIN_MULTIPLIER : drain;
    }

    /**
     * Mixin seam (server): Wathe's +0.5 completion sanity for {@code completed}; a purple task gives at most
     * {@link NatsumeRules#PURPLE_SANITY_REWARD}. {@code min}, not a replacement, so a gain another seam already lowered
     * (Noa's lock answers 0) stays lowered whatever order the handlers run in.
     * Mixin 接口（服务端）：Wathe 为 {@code completed} 回复的 +0.5 理智；紫色任务至多回复 {@link NatsumeRules#PURPLE_SANITY_REWARD}。
     * 用 {@code min} 而非替换，使其他接缝已降低的回复（诺亚的锁定给出 0）无论处理器按何种顺序执行都保持降低。
     */
    public static float completionReward(PlayerEntity player, @Nullable PlayerMoodComponent.TrainTask completed,
                                         float reward) {
        return completed != null && isPurple(player, completed.getType())
                ? Math.min(reward, NatsumeRules.PURPLE_SANITY_REWARD)
                : reward;
    }

    /**
     * Server, every tick of a purple holder: drops the mask once the player is no longer active (round left ACTIVE,
     * death, spectating, e.g. swallowed by a Taotie), and drops the bit of a purple task that left the task map by any
     * other way (an admin command, another mod), so the mask never holds generation for a task that is gone.
     * 服务端，持有紫色任务的玩家每刻调用：玩家不再处于活动状态时（对局离开 ACTIVE、死亡、旁观，例如被饕餮吞下）清除掩码；
     * 紫色任务以其他方式离开任务表时（管理命令、其他模组）清除对应位，使掩码绝不为已不存在的任务暂停任务生成。
     */
    static void tick(ServerPlayerEntity player) {
        NatsumeComponent state = NatsumeComponent.KEY.get(player);
        int mask = state.purpleMask();
        if (mask == 0) {
            return;
        }
        if (!NatsumeService.active(player)) {
            clear(player);
            return;
        }
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        int live = mask;
        for (PlayerMoodComponent.Task type : TASKS) {
            if ((live & bit(type)) != 0 && !mood.tasks.containsKey(type)) {
                live &= ~bit(type);
            }
        }
        if (live != mask) {
            state.setPurpleMask(live);
        }
    }

    private static int bit(PlayerMoodComponent.Task type) {
        return 1 << type.ordinal();
    }

    private static PlayerMoodComponent.TrainTask create(PlayerMoodComponent.Task type) {
        return switch (type) {
            case SLEEP -> new PlayerMoodComponent.SleepTask(GameConstants.SLEEP_TASK_DURATION);
            case OUTSIDE -> new PlayerMoodComponent.OutsideTask(GameConstants.OUTSIDE_TASK_DURATION);
            case EAT -> new PlayerMoodComponent.EatTask();
            case DRINK -> new PlayerMoodComponent.DrinkTask();
        };
    }
}
