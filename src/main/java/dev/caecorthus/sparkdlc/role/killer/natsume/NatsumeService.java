package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerExitReason;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEndReason;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowSessions;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaGrappleService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.factor.WitchFactorService;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.session.RiftSessionService;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.ShopEntry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 夏目安安 server authority: the hypnosis cast ({@code sparkdlc:confirm_natsume_target}, target UUID only, no range or
 * sight limit), the hypnosis window on any player (blindness, the lock read by {@link NatsumeHypnosisGuards}, real-sanity
 * drain with a breakdown credited to the caster, a roar only the victim hears, and the purple-task hand-off when a Book
 * Fangs window runs out), the role-assignment cooldowns of both skills, her special-task tick ({@link NatsumeTasks}),
 * the round's clean-up and her shop. All per-player state lives in {@link NatsumeComponent}; every gate is a pure rule
 * in {@link NatsumeRules}. Both C2S payloads are on the Control Expert stun, Fear, Seeker session, Rift occupant and
 * Knight duel deny lists; this re-checks every gate against server state anyway. Book Fangs itself lives in
 * {@link NatsumeFangsService}, which asks {@link #mayUseFangs}, {@link #isFangsVictim} and {@link #hypnotise}.
 * 夏目安安的服务端权威：催眠施放（{@code sparkdlc:confirm_natsume_target}，只带目标 UUID，无距离或视线限制）、任何玩家身上的
 * 催眠窗口（失明、由 {@link NatsumeHypnosisGuards} 读取的封锁、扣除真实理智且崩溃死亡记在施放者名下、只有受害者听得到的咆哮，
 * 以及书页尖牙窗口结束时转交紫色任务）、两个技能的身份分配冷却、她的特殊任务刻（{@link NatsumeTasks}）、回合清理与她的商店。
 * 所有每名玩家的状态都在 {@link NatsumeComponent} 中；每个门槛都是 {@link NatsumeRules} 中的纯规则。两个 C2S 数据包都在控场专家
 * 眩晕、恐惧、搜寻者会话、裂隙门内与骑士决斗的拦截名单上；这里仍按服务端状态重新检查每个门槛。书页尖牙本身在
 * {@link NatsumeFangsService} 中，它询问 {@link #mayUseFangs}、{@link #isFangsVictim} 并调用 {@link #hypnotise}。
 */
public final class NatsumeService {
    private static boolean registered;

    private NatsumeService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Her kit is built on Close Quarters, and mania lifts the knife cooldown; both go through trait.api hooks so
        // the trait feature names no role. / 她的套路建立在狭路相逢之上，疯魔取消刀的冷却；两者都经 trait.api 钩子登记，
        // 使天赋功能不点名任何职业。
        // She never gets Conscience (owner rule): her mania, hypnosis and tasks are killer-side only.
        // 她永不获得善良（所有者规则）：疯魔、催眠与任务只按杀手方设计。
        SparkTraitsApi.registerRoleRequiredTrait(NatsumeRules::isNatsume, TraitIds.CLOSE_QUARTERS);
        SparkTraitsApi.registerRoleExcludedTraits(NatsumeRules::isNatsume, Set.of(TraitIds.CONSCIENCE));
        SparkTraitsApi.registerItemCooldownWaiver((player, item) ->
                item == WatheItems.KNIFE && NatsumeTasks.manic(player));
        RoleAssigned.EVENT.register(NatsumeService::onRoleAssigned);
        // Every player reset: no hypnosis, purple task, special task or cooldown carries over.
        // 每次玩家重置：催眠、紫色任务、特殊任务与冷却都不会延续。
        ResetPlayer.EVENT.register(NatsumeService::clearPlayer);
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (!SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
                clearPlayer(victim);
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            for (PlayerEntity player : world.getPlayers()) {
                if (player instanceof ServerPlayerEntity server) {
                    clearPlayer(server);
                }
            }
        });
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(NatsumeTasks.MANIA_DEATH));
        // A disconnect ends the victim's hypnosis before Wathe saves the player (NBT never stores it anyway).
        // 断线在 Wathe 保存玩家之前结束受害者的催眠（NBT 本来也不保存它）。
        ServerDisconnectCleanup.register((player, server) -> {
            endHypnosis(player, false);
            NatsumeComponent.KEY.get(player).clearTaskMarks();
        });
        // A completed task ends every task mark on that player, unpaid. / 完成任务会结束该玩家身上的所有任务标记，不奖励。
        TaskComplete.EVENT.register((player, task) -> NatsumeTaskMarks.onTaskCompleted(player));
        ServerTickEvents.END_SERVER_TICK.register(NatsumeService::tick);
        // Her knife special task counts hits on living players; observe only. / 她的持刀特殊任务计数对存活玩家的击打；只观察。
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (player instanceof ServerPlayerEntity actor && target instanceof ServerPlayerEntity victim
                    && actor.getStackInHand(hand).getItem() == WatheItems.KNIFE
                    && GameFunctions.isPlayerPlayingAndAlive(victim)) {
                NatsumeTasks.knifeHit(actor);
            }
            return ActionResult.PASS;
        });
        // Her shop, on both sides (Wathe builds it on both and resolves a purchase by index).
        // 她的商店，两端执行（Wathe 在两端构建商店并按下标解析购买）。
        BuildShopEntries.EVENT.register((player, context) -> {
            if (isNatsume(player)) {
                applyShop(context.getEntries());
            }
        });
        NatsumeFangsService.register();
        NatsumeMischiefService.register();
    }

    public static boolean isNatsume(PlayerEntity player) {
        return NatsumeRules.isNatsume(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /** An exactly ACTIVE round, alive and not spectating. / 对局恰为 ACTIVE、存活且非旁观。 */
    static boolean active(ServerPlayerEntity player) {
        return GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator();
    }

    /**
     * Role assignment clears this player; a drawn 夏目安安 starts her opening cooldowns (60 s hypnosis, 90 s Book
     * Fangs). / 身份分配清空该玩家；抽到夏目安安时开始开局冷却（催眠 60 秒、书页尖牙 90 秒）。
     */
    private static void onRoleAssigned(PlayerEntity player, @Nullable Role role) {
        if (!(player instanceof ServerPlayerEntity serverPlayer)) {
            return;
        }
        clearPlayer(serverPlayer);
        if (NatsumeRules.isNatsume(role)) {
            NatsumeComponent state = NatsumeComponent.KEY.get(serverPlayer);
            long now = serverPlayer.getWorld().getTime();
            state.setCooldownReadyTick(now + NatsumeRules.INITIAL_COOLDOWN_TICKS);
            state.setFangsCooldownReadyTick(now + NatsumeRules.FANGS_INITIAL_COOLDOWN_TICKS);
        }
    }

    private static void clearPlayer(ServerPlayerEntity player) {
        NatsumeComponent state = NatsumeComponent.KEY.get(player);
        endHypnosis(player, false);
        // Removes the purple tasks from Wathe's task map while the mask still names them. / 在掩码仍记录时从 Wathe 任务表移除紫色任务。
        NatsumePurpleTasks.clear(player);
        if (state.maniaUntil > 0) {
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
            if (psycho.getPsychoTicks() > 0) {
                psycho.reset();
            }
            WitchFactorService.concealRoleColor(player);
        }
        state.clear();
    }

    /**
     * Skill 1 from the packet: needs a charge and a ready cooldown, spends one charge and starts the 90 s cooldown,
     * then hypnotises the target for {@link NatsumeRules#durationTicksFor} with blindness for the whole window.
     * 来自数据包的技能一：需要一次催眠次数且冷却就绪，消耗一次并开始 90 秒冷却，然后按 {@link NatsumeRules#durationTicksFor}
     * 催眠目标，整个窗口内失明。
     */
    public static void cast(ServerPlayerEntity caster, UUID targetId) {
        if (caster == null || targetId == null || !mayUse(caster, false)) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(caster.getWorld());
        ServerPlayerEntity target = caster.getServer().getPlayerManager().getPlayer(targetId);
        if (target == null || !isTargetable(caster, target, game)) {
            return;
        }
        NatsumeComponent casterState = NatsumeComponent.KEY.get(caster);
        casterState.setCooldownReadyTick(caster.getWorld().getTime() + NatsumeRules.COOLDOWN_TICKS);
        casterState.spendCharge();
        hypnotise(caster, target, NatsumeRules.durationTicksFor(target, game), true, false);
        // Only this skill-key cast marks for the task reward, never a Book Fangs bite (owner 2026-12-14).
        // 只有技能键施放会为任务奖励做标记，书页尖牙的撕咬不会（所有者 2026-12-14）。
        if (NatsumeComponent.KEY.get(target).hasHypnosis()) {
            NatsumeTaskMarks.onCast(caster, target, game);
        }

        NbtCompound replay = new NbtCompound();
        replay.putString("action", "hypnosis");
        replay.putUuid("target", target.getUuid());
        GameRecordManager.recordSkillUse(caster, NatsumeRules.ROLE_ID, target, replay);
    }

    /**
     * Stable seam for both skills: starts or extends (never shortens) {@code victim}'s hypnosis by {@code ticks}. Both
     * flags are sticky for the window: {@code blindWholeWindow} keeps Blindness on until it ends (skill 1; without it,
     * the caller applies its own blindness), and {@code purpleOnEnd} hands her purple tasks over when it runs out
     * naturally (Book Fangs). Plays the amethyst chime, tells both sides, and interrupts what the victim is doing. A
     * victim that is not an active participant of an ACTIVE round is ignored. {@code caster} is credited with a
     * breakdown inside the window ({@code null} or the victim herself: no killer).
     * 两个技能共用的稳定接缝：开始或延长（绝不缩短）{@code victim} 的催眠 {@code ticks} 刻。两个标志在本窗口内是粘性的：
     * {@code blindWholeWindow} 使失明持续到窗口结束（技能一；没有它时由调用方自行施加失明），{@code purpleOnEnd} 在窗口自然结束时
     * 转交她的紫色任务（书页尖牙）。播放紫水晶声、提示双方，并打断受害者正在进行的行为。不是 ACTIVE 对局活跃参与者的受害者被忽略。
     * 窗口内的崩溃死亡记在 {@code caster} 名下（{@code null} 或受害者本人：没有击杀者）。
     */
    public static void hypnotise(@Nullable ServerPlayerEntity caster, ServerPlayerEntity victim, int ticks,
                                 boolean blindWholeWindow, boolean purpleOnEnd) {
        if (victim == null || ticks <= 0 || !active(victim)) {
            return;
        }
        NatsumeComponent state = NatsumeComponent.KEY.get(victim);
        long now = victim.getWorld().getTime();
        state.startHypnosis(caster == null ? null : caster.getUuid(), victim.getWorld().getRegistryKey(),
                now + ticks, now, blindWholeWindow, purpleOnEnd);
        if (state.blindWholeWindow()) {
            refreshBlindness(victim, state.hypnosisEndTick() - now);
        }
        interruptOngoingActions(victim);

        victim.getWorld().playSound(null, victim.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
                SoundCategory.PLAYERS, 1.0F, 0.7F);
        if (caster != null) {
            caster.sendMessage(Text.translatable("message.sparkdlc.natsume.cast",
                    victim.getGameProfile().getName()).formatted(Formatting.DARK_PURPLE), true);
        }
        victim.sendMessage(Text.translatable("message.sparkdlc.natsume.hypnotised")
                .formatted(Formatting.DARK_PURPLE), true);
    }

    /**
     * The lock refuses new actions, so what is already running stops at the cast, as for a Control Expert stun: an item
     * in use (drink, food, knife, bow or grenade charge) is cancelled without a release, and a Seeker remote session or
     * a Black Raven crow session ends through its own single end path (both idempotent no-ops without a session; the
     * crow ends like a stun, cooldown included). Sessions owned by other mods are not reachable here.
     * 封锁只拒绝新的行为，因此已在进行的行为在施放时停止，与控场专家眩晕相同：正在使用的物品（饮品、食物、刀、弓或手雷蓄力）
     * 被取消且不触发松手；搜寻者遥控会话与黑羽鸦化鸦会话经各自唯一的结束路径结束（无会话时均为幂等空操作；化鸦按眩晕结束，
     * 含冷却）。其他模组拥有的会话在此无法触及。
     */
    private static void interruptOngoingActions(ServerPlayerEntity target) {
        target.clearActiveItem();
        SeekerRemoteSessionService.end(target, SeekerExitReason.BLOCKED);
        BlackRavenCrowSessions.end(target, BlackRavenCrowEndReason.STUNNED);
    }

    /** Caster gate of Book Fangs (its own cooldown; no charge). / 书页尖牙的施放者门槛（使用其自己的冷却；不需要催眠次数）。 */
    public static boolean mayUseFangs(ServerPlayerEntity caster) {
        return caster != null && mayUse(caster, true);
    }

    /**
     * Caster gate ({@link NatsumeRules#casterVerdict}); a Fear refusal tells her why, any other refusal is silent.
     * Ready means the Book Fangs cooldown for {@code fangs}, else the hypnosis cooldown and at least one charge.
     * 施放者门槛（{@link NatsumeRules#casterVerdict}）；恐惧拒绝会提示原因，其他拒绝均静默。就绪指：{@code fangs} 时为书页尖牙
     * 冷却，否则为催眠冷却且至少有一次催眠次数。
     */
    private static boolean mayUse(ServerPlayerEntity caster, boolean fangs) {
        GameWorldComponent game = GameWorldComponent.KEY.get(caster.getWorld());
        NatsumeComponent state = NatsumeComponent.KEY.get(caster);
        long now = caster.getWorld().getTime();
        boolean ready = fangs
                ? state.fangsCooldownRemainingTicks(now) <= 0
                : state.cooldownRemainingTicks(now) <= 0 && state.charges() > 0;
        NatsumeRules.CastVerdict verdict = NatsumeRules.casterVerdict(
                NatsumeRules.isNatsume(game.getRole(caster)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(caster) && !caster.isSpectator()
                        && !NoellesTaotieSeekerBridge.isSwallowed(caster),
                NinjaGrappleService.isHeld(caster) || ControlExpertStun.isStunned(caster),
                NoellesSilenceBridge.isSilenced(caster),
                SparkTraitsApi.isRoleSkillBlocked(caster),
                state.isHypnotised(),
                ready,
                GrandWitchFearService.isPlayerFeared(caster));
        if (verdict == NatsumeRules.CastVerdict.FEARED) {
            GrandWitchFearService.sendSkillBlocked(caster);
        }
        return verdict == NatsumeRules.CastVerdict.USE;
    }

    /** Live skill-1 {@link NatsumeRules#isTargetable}. / 实时的技能一 {@link NatsumeRules#isTargetable}。 */
    static boolean isTargetable(ServerPlayerEntity caster, ServerPlayerEntity target, GameWorldComponent game) {
        return NatsumeRules.isTargetable(
                caster.getUuid().equals(target.getUuid()),
                GameFunctions.isPlayerPlayingAndAlive(target),
                target.isSpectator(),
                target.getWorld() == caster.getWorld(),
                NoellesTaotieSeekerBridge.isSwallowed(target),
                RiftSessionService.isInside(target),
                () -> DirectSkillTargeting.allows(caster, target)
                        && SparkFactionApi.canAffectPlayer(caster, target, NatsumeRules.HYPNOSIS_SKILL_ID, game));
    }

    /**
     * Book Fangs victim filter: anyone but the caster (any faction) who is a living participant, not spectating, in
     * her world, not swallowed, not inside a Rift Gate, and whom the faction core lets {@code sparkdlc:natsume_book_fangs}
     * affect. / 书页尖牙的受害者过滤：除施放者外（任何阵营）的存活参与者，非旁观、与她同一世界、未被吞下、不在裂隙门内，
     * 且阵营核心允许 {@code sparkdlc:natsume_book_fangs} 影响。
     */
    public static boolean isFangsVictim(ServerPlayerEntity caster, ServerPlayerEntity victim) {
        if (caster == null || victim == null || caster.getUuid().equals(victim.getUuid())) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(caster.getWorld());
        return GameFunctions.isPlayerPlayingAndAlive(victim)
                && !victim.isSpectator()
                && victim.getWorld() == caster.getWorld()
                && !NoellesTaotieSeekerBridge.isSwallowed(victim)
                && !RiftSessionService.isInside(victim)
                && SparkFactionApi.canAffectPlayer(caster, victim, NatsumeRules.FANGS_SKILL_ID, game);
    }

    private static void tick(MinecraftServer server) {
        for (ServerWorld world : server.getWorlds()) {
            long now = world.getTime();
            GameWorldComponent game = GameWorldComponent.KEY.get(world);
            boolean roundActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
            List<ServerPlayerEntity> breakdowns = null;
            // A copy: her mania death changes game mode and fires listeners. 使用副本：她的疯魔死亡会切换游戏模式并触发监听器。
            for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
                NatsumeComponent state = NatsumeComponent.KEY.get(player);
                state.refreshCooldownSeconds(now);
                if (state.hasHypnosis() && tickHypnosis(world, game, roundActive, player, state, now)) {
                    if (breakdowns == null) {
                        breakdowns = new ArrayList<>(1);
                    }
                    breakdowns.add(player);
                }
                if (active(player) && isNatsume(player)) {
                    NatsumeTasks.tick(player, state, now);
                    NatsumeTaskMarks.tick(player, state, now);
                } else {
                    // Dead, out of the round or no longer 夏目安安: her task marks end silently.
                    // 死亡、离开对局或不再是夏目安安：她的任务标记静默结束。
                    state.clearTaskMarks();
                }
            }
            // Killed after the loop: a death changes game mode and fires listeners.
            // 循环结束后再处死：死亡会切换游戏模式并触发监听器。
            if (breakdowns != null) {
                for (ServerPlayerEntity victim : breakdowns) {
                    killByBreakdown(server, victim);
                }
            }
        }
    }

    /**
     * One hypnosis tick; true when the victim breaks down and must be killed in the caster's name. Ends the window
     * early, with no message, once the round is no longer ACTIVE or the victim died, spectates or left the cast's
     * world. Blindness is refreshed only for a window that keeps it for its whole length.
     * 一刻催眠；受害者崩溃、需要以施放者的名义处死时返回 true。对局不再是 ACTIVE、受害者死亡、旁观或离开施放时所在世界时，静默
     * 提前结束窗口。只有全程保持失明的窗口才会刷新失明。
     */
    private static boolean tickHypnosis(ServerWorld world, GameWorldComponent game, boolean roundActive,
                                        ServerPlayerEntity victim, NatsumeComponent state, long now) {
        if (!roundActive
                || !GameFunctions.isPlayerPlayingAndAlive(victim)
                || victim.isSpectator()
                || !world.getRegistryKey().equals(state.hypnosisWorld())) {
            endHypnosis(victim, false);
            return false;
        }
        long left = state.hypnosisEndTick() - now;
        if (left > 0L) {
            if (state.blindWholeWindow()) {
                refreshBlindness(victim, left);
            }
            if (NatsumeRules.roarsAt(left)) {
                // Owner: only the victim hears it. 所有者：只有受害者能听到。
                victim.playSoundToPlayer(SoundEvents.ENTITY_WARDEN_ROAR, SoundCategory.HOSTILE, 0.7F, 1.0F);
            }
        }
        Role role = game.getRole(victim);
        boolean realMood = role != null && role.getMoodType() == Role.MoodType.REAL;
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(victim);
        if (realMood && NatsumeRules.drainsOn(state.getHypnosisSeconds(),
                NatsumeRules.secondsLeft(state.hypnosisEndTick(), now))) {
            mood.setMood(NatsumeRules.drained(mood.getMood()));
        }
        // Owner: a breakdown inside the window is the caster's. Wathe would kill at -1 on its next mood tick with no
        // killer. (Her own mania holds her sanity above -1, so a manic 夏目安安 never gets here.)
        // 所有者：窗口内的崩溃死亡记在施放者名下。否则 Wathe 会在下一次理智刻于 -1 处死且没有击杀者。（她自己的疯魔会把理智保持在
        // -1 之上，因此疯魔中的夏目安安不会走到这里。）
        if (realMood && NatsumeRules.breaksDown(mood.getMood())) {
            return true;
        }
        if (left <= 0L) {
            endHypnosis(victim, true);
        } else if (state.refreshHypnosisSeconds(now)) {
            victim.sendMessage(Text.translatable("message.sparkdlc.natsume.remaining", state.getHypnosisSeconds())
                    .formatted(Formatting.DARK_PURPLE), true);
        }
        return false;
    }

    /**
     * Wathe's own breakdown kill ({@code MENTAL_BREAKDOWN}, body, forced), credited to the caster when she is online.
     * A self-hypnosis breakdown has no killer, exactly like Wathe's own.
     * Wathe 自身的崩溃处死（{@code MENTAL_BREAKDOWN}、留尸体、强制），施放者在线时记为击杀者。对自己催眠导致的崩溃没有击杀者，
     * 与 Wathe 自身完全相同。
     */
    private static void killByBreakdown(MinecraftServer server, ServerPlayerEntity victim) {
        NatsumeComponent state = NatsumeComponent.KEY.get(victim);
        UUID casterId = state.hypnosisCaster();
        endHypnosis(victim, false);
        if (!GameFunctions.isPlayerPlayingAndAlive(victim)) {
            return;
        }
        ServerPlayerEntity caster = casterId == null || casterId.equals(victim.getUuid())
                ? null
                : server.getPlayerManager().getPlayer(casterId);
        GameFunctions.killPlayer(victim, true, caster, GameConstants.DeathReasons.MENTAL_BREAKDOWN, true);
    }

    /**
     * Ends the victim's hypnosis. On natural expiry the victim is told and, for a window flagged {@code purpleOnEnd}
     * (Book Fangs), receives her purple tasks ({@link NatsumePurpleTasks#assign}); an early end (death, round end,
     * spectating, world change, disconnect, reset) hands nothing over and also removes a blindness no longer than what
     * was left of the window (so another source's longer blindness stays).
     * 结束受害者的催眠。自然到期时提示受害者，带有 {@code purpleOnEnd} 标志的窗口（书页尖牙）还会获得她的紫色任务
     * （{@link NatsumePurpleTasks#assign}）；提前结束（死亡、回合结束、旁观、切换世界、断线、重置）不转交任何东西，并移除不长于
     * 窗口剩余时间的失明（因此其他来源更长的失明保持不变）。
     */
    private static void endHypnosis(@Nullable ServerPlayerEntity victim, boolean expired) {
        if (victim == null) {
            return;
        }
        NatsumeComponent state = NatsumeComponent.KEY.get(victim);
        if (!state.hasHypnosis()) {
            return;
        }
        long left = Math.max(0L, state.hypnosisEndTick() - victim.getWorld().getTime());
        boolean purple = state.purpleOnEnd();
        state.endHypnosis();
        if (expired) {
            victim.sendMessage(Text.translatable("message.sparkdlc.natsume.ended")
                    .formatted(Formatting.GRAY), true);
            if (purple) {
                NatsumePurpleTasks.assign(victim);
            }
            return;
        }
        StatusEffectInstance blindness = victim.getStatusEffect(StatusEffects.BLINDNESS);
        if (blindness != null && !blindness.isInfinite() && blindness.getDuration() <= left + 1L) {
            victim.removeStatusEffect(StatusEffects.BLINDNESS);
        }
    }

    /**
     * Blindness for exactly the rest of the window (vanilla keeps a longer one), so it ends with the hypnosis.
     * 失明恰好持续到窗口结束（原版会保留更长的失明），因此与催眠同时结束。
     */
    private static void refreshBlindness(ServerPlayerEntity victim, long leftTicks) {
        int duration = (int) Math.clamp(leftTicks, 1L, Integer.MAX_VALUE);
        victim.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, duration, 0, false, false, false));
    }

    /**
     * Applies {@link NatsumeShopRules}: removes the listed rows and reprices the poison vial, rebuilding it with every
     * field the Builder supports (display and actual stack, stock, cooldowns, and the original {@code onBuy}); then
     * appends her own Mischief row (last, so every other row keeps its index on both sides).
     * 应用 {@link NatsumeShopRules}：移除所列条目并为毒药瓶改价，用 Builder 支持的全部字段重建它（展示与实际物品、库存、冷却，
     * 以及原有的 {@code onBuy}）；随后追加她自己的捣蛋鬼条目（放在最后，使其他条目在两端的下标不变）。
     */
    private static void applyShop(List<ShopEntry> entries) {
        for (int index = entries.size() - 1; index >= 0; index--) {
            ShopEntry entry = entries.get(index);
            if (NatsumeShopRules.removes(entry.id())) {
                entries.remove(index);
                continue;
            }
            int price = NatsumeShopRules.priceFor(entry.id(), entry.price());
            if (price != entry.price()) {
                entries.set(index, new ShopEntry.Builder(entry.id(), entry.displayStack(), price, entry.type())
                        .actualStack(entry.getActualStack())
                        .cooldown(entry.cooldownTicks())
                        .initialCooldown(entry.initialCooldownTicks())
                        .stock(entry.maxStock())
                        .onBuy(entry::onBuy)
                        .build());
            }
        }
        NatsumeMischiefService.addShopEntry(entries);
    }
}
