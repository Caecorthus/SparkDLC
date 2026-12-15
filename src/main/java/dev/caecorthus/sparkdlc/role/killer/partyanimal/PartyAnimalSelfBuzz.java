package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.partyanimal.PartyAnimalPlayerComponent;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;
import org.jetbrains.annotations.Nullable;

/**
 * The Party Animal's voice change on herself, behind a confirm (owner 2026-12-14: 「派对狂现在对自己使用技能会弹出
 * 确认对自己使用技能吗？是 否。选择是会对自己使用变声，不是则无事发生」).
 * <p>NoellesRoles' skill key handler (the {@code noellesroles:party_animal_buzz} receiver) falls back to the Party
 * Animal herself whenever she has no mark and the packet names no other valid player: no one in the crosshair, too far
 * (beyond 3 blocks), out of sight, dead or swallowed. That self branch is now held at the receiver's HEAD
 * ({@code mixin.role.killer.partyanimal.PartyAnimalSelfBuzzConfirmMixin}): the press is dropped and the server asks the
 * client ({@link PartyAnimalSelfBuzzPackets.Ask}), leaving one pending request for 30 s (a self press while it is open
 * is ignored; a client without the prompt's receiver keeps the old self buzz). The answer
 * ({@link PartyAnimalSelfBuzzPackets.Confirm}) consumes it; 是 then checks every gate again (an ACTIVE round
 * included) and runs the self branch exactly as NoellesRoles 1.7.6 does it: the voice goes one level up (at most 3)
 * for 7 min 30 s, the skill cools down 60 s, no coins, the same chat line and replay record. 否, Escape, closing the
 * screen, a client that could not show it, an expired or missing request: nothing is spent. The request is also
 * dropped on death, disconnect, a role change, a reset and the round end. Marking and releasing on another player
 * are untouched.
 * <p>派对狂对自己变声，需先确认（所有者 2026-12-14）。NoellesRoles 的技能键处理（{@code noellesroles:party_animal_buzz}
 * 接收器）在她没有标记、且数据包没有指向其他有效玩家时（准星没对着人、超出 3 格、看不见、已死亡或被吞下）会改为作用于她自己。
 * 这一自身分支现在在接收器 HEAD 被拦下（{@code mixin.role.killer.partyanimal.PartyAnimalSelfBuzzConfirmMixin}）：本次按键作废，
 * 服务端询问客户端（{@link PartyAnimalSelfBuzzPackets.Ask}），并留下一个 30 秒内有效的待确认请求（请求未答复时再按会被忽略；没有询问
 * 接收器的客户端保留原本的自身变声）。答复
 * （{@link PartyAnimalSelfBuzzPackets.Confirm}）会消耗该请求；选“是”时重新检查全部门槛（包括 ACTIVE 对局），并与
 * NoellesRoles 1.7.6 完全相同地执行自身分支：声音升高一级（最高 3 级）、持续 7 分 30 秒、技能冷却 60 秒、没有金币、相同的
 * 聊天提示与回放记录。选“否”、按 Esc、关闭界面、客户端无法显示界面、请求已过期或不存在：都不消耗任何东西。死亡、掉线、职业
 * 变更、重置与对局结束时请求也会被清除。对其他玩家的标记与释放不受影响。
 */
public final class PartyAnimalSelfBuzz {
    /** NoellesRoles' Party Animal skill id: its replay line and its {@code canAffectPlayer} action. / NoellesRoles 派对狂技能 id。 */
    static final Identifier SKILL_ID = PartyAnimalRules.PARTY_ANIMAL_ID;
    // NoellesRoles 1.7.6's numbers for the buzz (GameConstants.getInTicks(7, 30) and (1, 0); level cap 3; 3 blocks).
    // NoellesRoles 1.7.6 中变声的数值（GameConstants.getInTicks(7, 30) 与 (1, 0)；等级上限 3；3 格）。
    static final int DURATION_TICKS = GameConstants.getInTicks(7, 30);
    static final int COOLDOWN_TICKS = GameConstants.getInTicks(1, 0);
    static final int MAX_LEVEL = 3;
    /** How long a prompt stays answerable. / 询问保持可答复的时长。 */
    static final int PENDING_TICKS = PartyAnimalSelfBuzzPackets.ANSWER_WINDOW_TICKS;
    private static final double TARGET_RANGE_SQUARED = 3.0 * 3.0;
    /** Player -> server tick after which the pending prompt no longer counts. Server thread only. / 仅服务端主线程。 */
    private static final Map<UUID, Integer> PENDING = new HashMap<>();
    private static boolean registered;

    private PartyAnimalSelfBuzz() {
    }

    /**
     * Drops a pending prompt on death, disconnect, a role change, a reset, the round end and server stop.
     * 在死亡、掉线、职业变更、重置、对局结束与服务器停止时清除待确认请求。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.AFTER.register((victim, killer, reason) -> PENDING.remove(victim.getUuid()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PENDING.remove(handler.player.getUuid()));
        RoleAssigned.EVENT.register((player, role) -> PENDING.remove(player.getUuid()));
        ResetPlayer.EVENT.register(player -> PENDING.remove(player.getUuid()));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> PENDING.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
    }

    /**
     * Called at the HEAD of NoellesRoles' buzz receiver: when this press would take the self branch and the client can
     * show the prompt, drop it (true means "cancel the receiver"); in an ACTIVE round, also leave a pending request and
     * ask the client, unless a request of hers is still open (then the press is just ignored). A client without the
     * prompt's receiver keeps NoellesRoles' own self buzz. A press that would be refused anyway (not a living Party
     * Animal, cooling down, skill blocked, or the named player is protected by the faction rules) is left to the
     * receiver and its other guards, so no screen opens for it.
     * 在 NoellesRoles 变声接收器的 HEAD 调用：本次按键将走自身分支且客户端能显示询问时作废它（返回 true 表示取消接收器）；在
     * ACTIVE 对局中还会留下待确认请求并询问客户端，除非她仍有未答复的请求（此时本次按键只是被忽略）。没有询问接收器的客户端保留
     * NoellesRoles 原本的自身变声。本来就会被拒绝的按键（不是存活的派对狂、冷却中、技能被封锁，或所指玩家受阵营规则保护）交给
     * 接收器及其他守卫处理，不打开界面。
     */
    public static boolean holdForConfirm(ServerPlayerEntity player, @Nullable UUID namedTarget) {
        if (!wouldBuzzSelf(player, namedTarget)) {
            return false;
        }
        // A client that cannot show the prompt keeps NoellesRoles' own self buzz, unchanged.
        // 无法显示询问界面的客户端保留 NoellesRoles 原本的自身变声，不作改变。
        if (!ServerPlayNetworking.canSend(player, PartyAnimalSelfBuzzPackets.Ask.ID)) {
            return false;
        }
        if (!isActiveRound(player) || player.getServer() == null) {
            return true;
        }
        // One prompt at a time: a press while one is still open is ignored; it neither restarts it nor asks again.
        // 同一时间只有一个询问：仍有询问未答复时的按键被忽略，既不重新计时，也不再次询问。
        if (hasPending(player)) {
            return true;
        }
        PENDING.put(player.getUuid(), player.getServer().getTicks() + PENDING_TICKS);
        ServerPlayNetworking.send(player, new PartyAnimalSelfBuzzPackets.Ask());
        return true;
    }

    /**
     * The answer to a prompt: it consumes the pending request; 是 then re-checks every gate (the press may be old) and
     * runs the self branch. Without a live request, or on 否, nothing changes.
     * 对询问的答复：消耗待确认请求；选“是”时重新检查全部门槛（按键可能已过时）并执行自身分支。没有有效请求或选“否”时不改变任何东西。
     */
    public static void answer(ServerPlayerEntity player, boolean accepted) {
        if (player == null || player.getServer() == null) {
            return;
        }
        Integer deadline = PENDING.remove(player.getUuid());
        if (deadline == null || player.getServer().getTicks() > deadline || !accepted
                || !isActiveRound(player) || !wouldBuzzSelf(player, player.getUuid())) {
            return;
        }
        apply(player);
    }

    /** Whether a prompt of {@code player} is still answerable. / {@code player} 的询问是否仍可答复。 */
    static boolean hasPending(ServerPlayerEntity player) {
        Integer deadline = PENDING.get(player.getUuid());
        return deadline != null && player.getServer() != null && player.getServer().getTicks() <= deadline;
    }

    /** NoellesRoles 1.7.6's self branch. / NoellesRoles 1.7.6 的自身分支。 */
    private static void apply(ServerPlayerEntity player) {
        HeliumBuzzPlayerComponent buzz = HeliumBuzzPlayerComponent.KEY.get(player);
        int current = buzz.isActive() ? buzz.getAmplifier() + 1 : 0;
        int level = Math.min(MAX_LEVEL, current + 1);
        buzz.apply(DURATION_TICKS, level - 1);
        AbilityPlayerComponent.KEY.get(player).setCooldown(COOLDOWN_TICKS);
        player.sendMessage(Text.translatable("tip.partyanimal.self", level).formatted(Formatting.LIGHT_PURPLE), true);
        NbtCompound data = new NbtCompound();
        data.putString("action", "self_buzz");
        data.putInt("level", level);
        GameRecordManager.recordSkillUse(player, SKILL_ID, null, data);
    }

    private static boolean isActiveRound(ServerPlayerEntity player) {
        return GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }

    /**
     * Whether a press naming {@code namedTarget} takes NoellesRoles' self branch and may run: a living Party Animal
     * (raw role, playing, not swallowed) whose skill is off cooldown, not blocked (Last Escape, silenced killer, a
     * round-wide block), with no running mark, and {@code namedTarget} is no valid other player. A named player the
     * faction rules protect refuses the whole press (the receiver's affect guard), so it is no self press either.
     * 指向 {@code namedTarget} 的按键是否会走 NoellesRoles 的自身分支且可以执行：存活的派对狂（真实身份、参与对局、未被吞下），
     * 技能不在冷却、未被封锁（绝处逢生、被沉默的杀手、全局封锁），没有进行中的标记，且 {@code namedTarget} 不是有效的其他玩家。
     * 所指玩家受阵营规则保护时整次按键都会被拒绝（接收器的影响守卫），因此也不算对自己按键。
     */
    static boolean wouldBuzzSelf(ServerPlayerEntity player, @Nullable UUID namedTarget) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (!PartyAnimalRules.isPartyAnimal(game.getRole(player))
                || !GameFunctions.isPlayerPlayingAndAlive(player)
                || SwallowedPlayerComponent.isPlayerSwallowed(player)
                || AbilityPlayerComponent.KEY.get(player).getCooldown() > 0
                || SparkTraitsApi.isRoleSkillBlocked(player)
                || PartyAnimalPlayerComponent.KEY.get(player).hasMarkedTarget()) {
            return false;
        }
        ServerPlayerEntity named = namedTarget == null || player.getServer() == null
                ? null : player.getServer().getPlayerManager().getPlayer(namedTarget);
        if (named != null && named != player && !SparkFactionApi.allowsPlayerAction(player, named, SKILL_ID)) {
            return false;
        }
        return !isValidOtherTarget(player, namedTarget);
    }

    /** NoellesRoles' own test for a mark target. / NoellesRoles 自身的标记目标判定。 */
    private static boolean isValidOtherTarget(ServerPlayerEntity player, @Nullable UUID namedTarget) {
        if (namedTarget == null) {
            return false;
        }
        PlayerEntity found = player.getWorld().getPlayerByUuid(namedTarget);
        return found instanceof ServerPlayerEntity other
                && !other.equals(player)
                && GameFunctions.isPlayerPlayingAndAlive(other)
                && !SwallowedPlayerComponent.isPlayerSwallowed(other)
                && player.squaredDistanceTo(other) <= TARGET_RANGE_SQUARED
                && player.canSee(other);
    }
}
