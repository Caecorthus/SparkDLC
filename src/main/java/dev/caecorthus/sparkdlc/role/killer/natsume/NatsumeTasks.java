package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.factor.WitchFactorService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/**
 * 夏目安安's own task loop and the purple-task seams other code calls. She never gets Wathe's normal tasks; instead she
 * has four special tasks (watch a real corpse 5 s, hit players with the knife 10 times, stay 10 blocks from every living
 * player 5 s, poison once with Wathe's poison vial), handed out at Wathe's refresh, which runs twice as fast for her
 * ({@link NatsumeRules#taskInterval}). Each completion gives +0.5 sanity, every two grant a hypnosis charge (at most 2,
 * spent by her hypnosis), and all four done resets them; each unfinished one drains sanity at Wathe's task rate. When her
 * sanity drops below 0 she turns manic: a self-made witch factor, her role colour exposed in the factor view, 20 s with
 * no knife cooldown, then death ({@link #MANIA_DEATH}); sanity is held above Wathe's -1 breakdown meanwhile.
 * 夏目安安自己的任务循环，以及其他代码调用的紫色任务接缝。她从不获得 Wathe 常规任务，而是有四项特殊任务（观察一具真实尸体
 * 5 秒、持刀击打玩家 10 次、远离所有存活玩家 10 格 5 秒、用 Wathe 毒药瓶下毒一次），按 Wathe 的刷新时机发放，对她而言刷新速度
 * 加倍（{@link NatsumeRules#taskInterval}）。每完成一项 +0.5 理智，每两项获得一次催眠次数（最多 2 次，由她的催眠消耗），四项全部
 * 完成后重置；每项未完成的任务按 Wathe 任务速率消耗理智。理智低于 0 时进入疯魔：获得自生
 * 魔女因子、在因子视图中暴露身份色，20 秒内刀无冷却，到时死亡（{@link #MANIA_DEATH}）；期间理智被保持在 Wathe 的 -1 崩溃线之上。
 */
public final class NatsumeTasks {
    public static final Identifier MANIA_DEATH = SparkDLC.id("natsume_mania");
    private static final int WATCH = 1;
    private static final int KNIFE = 2;
    private static final int ALONE = 4;
    private static final int POISON = 8;
    private static final int ALL_TASKS = WATCH | KNIFE | ALONE | POISON;
    private static final int MANIA_TICKS = 400;

    private NatsumeTasks() {}

    /** Whether this player's mania timer is running (both sides). / 该玩家的疯魔计时是否在进行（两端可用）。 */
    public static boolean manic(PlayerEntity player) {
        return NatsumeComponent.KEY.get(player).isManic();
    }

    /** Assigns one special task at Wathe's regular refresh. / 按 Wathe 的常规任务刷新时机发放一项特殊任务。 */
    public static void generateSpecialTask(ServerPlayerEntity player) {
        if (!NatsumeService.active(player) || !NatsumeService.isNatsume(player)
                || manic(player) || hasPurpleTask(player)) return;
        NatsumeComponent state = NatsumeComponent.KEY.get(player);
        int available = ALL_TASKS & ~(state.taskMask | state.activeTaskMask);
        if (available == 0) return;
        int index = player.getRandom().nextInt(Integer.bitCount(available));
        for (int i = 0; i < index; i++) available &= ~Integer.lowestOneBit(available);
        state.activeTaskMask |= Integer.lowestOneBit(available);
        state.sync();
    }

    /**
     * Whether this player holds a purple task right now: a thin alias of {@link NatsumePurpleTasks#hasPurple}.
     * 该玩家此刻是否持有紫色任务：{@link NatsumePurpleTasks#hasPurple} 的薄别名。
     */
    public static boolean hasPurpleTask(PlayerEntity player) {
        return NatsumePurpleTasks.hasPurple(player);
    }

    /**
     * After every {@code setMood}: a living 夏目安安 whose sanity went below 0 turns manic (once).
     * 每次 {@code setMood} 之后：理智降到 0 以下的存活夏目安安进入疯魔（只触发一次）。
     */
    public static void onMoodChanged(PlayerEntity player, PlayerMoodComponent mood) {
        if (!(player instanceof ServerPlayerEntity server) || !NatsumeService.isNatsume(player)
                || !NatsumeService.active(server) || mood.getMood() >= 0 || manic(player)) return;
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
        if (psycho.getPsychoTicks() > 0) psycho.stopPsycho();
        NatsumeComponent.KEY.get(player).setMania(player.getWorld().getTime() + MANIA_TICKS);
        startPsychoPresentation(psycho, MANIA_TICKS);
        WitchFactorService.grantSelfMade(server);
        WitchFactorService.exposeRoleColor(server);
        player.getItemCooldownManager().remove(WatheItems.KNIFE);
        server.sendMessage(Text.translatable("message.sparkdlc.natsume.mania"), true);
        // Never fall into the native -1 breakdown while the independent twenty-second timer is armed.
        // 独立的 20 秒计时启动后，避免再触发原生 -1 理智崩溃。
        if (mood.getMood() <= -1.0F) mood.setMood(-0.99F);
    }

    private static void startPsychoPresentation(PlayerPsychoComponent psycho, int ticks) {
        if (psycho.startPsycho(PsychoType.PUBLIC)) {
            psycho.setPsychoTicks(ticks);
            psycho.setArmour(0);
        }
    }

    static void tick(ServerPlayerEntity player, NatsumeComponent state, long now) {
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        if (state.maniaUntil > 0) {
            if (now >= state.maniaUntil) {
                GameFunctions.killPlayer(player, true, null, MANIA_DEATH, true);
            } else {
                PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                long remaining = state.maniaUntil - now;
                if (psycho.getPsychoTicks() <= 0 && remaining > 1) {
                    startPsychoPresentation(psycho, (int) Math.min(remaining, MANIA_TICKS));
                }
                player.getItemCooldownManager().remove(WatheItems.KNIFE);
            }
            return;
        }
        int pending = Integer.bitCount(state.activeTaskMask);
        if (pending == 0) return;
        mood.setMood(mood.getMood() - pending * GameConstants.MOOD_DRAIN);
        if (manic(player)) return;
        watchCorpse(player, state);
        if ((state.activeTaskMask & ALONE) != 0) {
            boolean surrounded = player.getServerWorld().getPlayers().stream().anyMatch(other -> other != player
                    && GameFunctions.isPlayerPlayingAndAlive(other) && player.squaredDistanceTo(other) <= 100);
            state.aloneTicks = surrounded ? 0 : state.aloneTicks + 1;
            if (state.aloneTicks >= 100) complete(player, state, ALONE);
        }
    }

    private static void watchCorpse(ServerPlayerEntity player, NatsumeComponent state) {
        if ((state.activeTaskMask & WATCH) == 0) return;
        Vec3d eye = player.getEyePos();
        Vec3d ray = player.getRotationVec(1.0F).multiply(4.5);
        var hit = ProjectileUtil.raycast(player, eye, eye.add(ray),
                player.getBoundingBox().stretch(ray).expand(1),
                target -> target instanceof PlayerBodyEntity, 4.5 * 4.5);
        Entity target = hit == null ? null : hit.getEntity();
        if (!(target instanceof PlayerBodyEntity body) || !player.canSee(body) || !body.isAlive()
                || FeigningVictims.isFakeBody(body) || SparkTraitsApi.isFakeDeathBody(body)
                || !GameWorldComponent.KEY.get(player.getWorld()).isPlayerDead(body.getPlayerUuid())) {
            state.watchedCorpse = null;
            state.corpseTicks = 0;
            return;
        }
        if (!body.getUuid().equals(state.watchedCorpse)) {
            state.watchedCorpse = body.getUuid();
            state.corpseTicks = 0;
        }
        if (++state.corpseTicks >= 100) complete(player, state, WATCH);
    }

    static void knifeHit(ServerPlayerEntity player) {
        if (!NatsumeService.active(player) || !NatsumeService.isNatsume(player) || manic(player)) return;
        NatsumeComponent state = NatsumeComponent.KEY.get(player);
        if ((state.activeTaskMask & KNIFE) == 0) return;
        if (++state.knifeHits >= 10) complete(player, state, KNIFE);
        else state.sync();
    }

    /**
     * A recorded item use; Wathe's poison vial completes her poison task.
     * 一次已记录的物品使用；Wathe 毒药瓶会完成她的下毒任务。
     */
    public static void poisoned(ServerPlayerEntity actor, Identifier item) {
        if (!Identifier.of("wathe", "poison_vial").equals(item) || !NatsumeService.active(actor)
                || !NatsumeService.isNatsume(actor) || manic(actor)) return;
        complete(actor, NatsumeComponent.KEY.get(actor), POISON);
    }

    private static void complete(ServerPlayerEntity player, NatsumeComponent state, int task) {
        if ((state.activeTaskMask & task) == 0) return;
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        mood.setMood(mood.getMood() + 0.5F);
        state.completeTask(task);
    }
}
