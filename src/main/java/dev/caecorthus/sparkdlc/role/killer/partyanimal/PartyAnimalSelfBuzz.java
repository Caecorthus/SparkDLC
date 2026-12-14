package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import java.util.UUID;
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
 * client ({@link PartyAnimalSelfBuzzPackets.Ask}). 是 sends {@link PartyAnimalSelfBuzzPackets.Confirm}, and
 * {@link #confirm} checks every gate again and runs the self branch exactly as NoellesRoles 1.7.6 does it: the voice
 * goes one level up (at most 3) for 7 min 30 s, the skill cools down 60 s, no coins, the same chat line and replay
 * record. 否 or closing the screen sends nothing, so nothing is spent. Marking and releasing on another player are
 * untouched.
 * <p>派对狂对自己变声，需先确认（所有者 2026-12-14）。NoellesRoles 的技能键处理（{@code noellesroles:party_animal_buzz}
 * 接收器）在她没有标记、且数据包没有指向其他有效玩家时（准星没对着人、超出 3 格、看不见、已死亡或被吞下）会改为作用于她自己。
 * 这一自身分支现在在接收器 HEAD 被拦下（{@code mixin.role.killer.partyanimal.PartyAnimalSelfBuzzConfirmMixin}）：本次按键作废，
 * 服务端询问客户端（{@link PartyAnimalSelfBuzzPackets.Ask}）。选“是”发送 {@link PartyAnimalSelfBuzzPackets.Confirm}，
 * {@link #confirm} 重新检查全部门槛，并与 NoellesRoles 1.7.6 完全相同地执行自身分支：声音升高一级（最高 3 级）、持续 7 分 30 秒、
 * 技能冷却 60 秒、没有金币、相同的聊天提示与回放记录。选“否”或关闭界面不发送任何东西，因此不消耗任何东西。对其他玩家的标记与
 * 释放不受影响。
 */
public final class PartyAnimalSelfBuzz {
    /** NoellesRoles' Party Animal skill id: its replay line and its {@code canAffectPlayer} action. / NoellesRoles 派对狂技能 id。 */
    static final Identifier SKILL_ID = PartyAnimalRules.PARTY_ANIMAL_ID;
    // NoellesRoles 1.7.6's numbers for the buzz (GameConstants.getInTicks(7, 30) and (1, 0); level cap 3; 3 blocks).
    // NoellesRoles 1.7.6 中变声的数值（GameConstants.getInTicks(7, 30) 与 (1, 0)；等级上限 3；3 格）。
    static final int DURATION_TICKS = GameConstants.getInTicks(7, 30);
    static final int COOLDOWN_TICKS = GameConstants.getInTicks(1, 0);
    static final int MAX_LEVEL = 3;
    private static final double TARGET_RANGE_SQUARED = 3.0 * 3.0;

    private PartyAnimalSelfBuzz() {
    }

    /**
     * Called at the HEAD of NoellesRoles' buzz receiver: when this press would take the self branch, drop it and ask
     * the client instead (true means "cancel the receiver"). A press that would be refused anyway (not a living Party
     * Animal, cooling down, skill blocked, or the named player is protected by the faction rules) is left to the
     * receiver and its other guards, so no screen opens for it.
     * 在 NoellesRoles 变声接收器的 HEAD 调用：本次按键将走自身分支时作废它并改为询问客户端（返回 true 表示取消接收器）。
     * 本来就会被拒绝的按键（不是存活的派对狂、冷却中、技能被封锁，或所指玩家受阵营规则保护）交给接收器及其他守卫处理，不打开界面。
     */
    public static boolean holdForConfirm(ServerPlayerEntity player, @Nullable UUID namedTarget) {
        if (!wouldBuzzSelf(player, namedTarget)) {
            return false;
        }
        if (ServerPlayNetworking.canSend(player, PartyAnimalSelfBuzzPackets.Ask.ID)) {
            ServerPlayNetworking.send(player, new PartyAnimalSelfBuzzPackets.Ask());
        }
        return true;
    }

    /**
     * The player chose 是: every gate again (the press may be old), then the self branch. A refusal changes nothing.
     * 玩家选了“是”：重新检查全部门槛（按键可能已过时），然后执行自身分支。被拒绝时不改变任何东西。
     */
    public static void confirm(ServerPlayerEntity player) {
        if (player == null || !wouldBuzzSelf(player, player.getUuid())) {
            return;
        }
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
