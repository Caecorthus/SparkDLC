/*
 * Derived from StarRailExpress THRemiliaRole (rightClickEntity, getRandomDeathReason) at commit eaabe9d
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remilia;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.agmas.noellesroles.scavenger.HiddenBodiesWorldComponent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Remilia's active (owner 2026-12-09: "右键尸体可更改其死因", StarRailExpress {@code rightClickEntity}): a vanilla
 * right-click with an empty main hand on a Wathe body gives the body a random other death cause.
 * <ul>
 *   <li>The click has the Cat Necromancer's shape ({@code UseEntityCallback}, a phase of its own after the default one,
 *   so every interaction lock has already refused a locked player's click; an empty hand only, so an item used on a
 *   body is never swallowed; the client answers SUCCESS for a click that could be hers, so only the {@code interactAt}
 *   packet is sent and the server acts on that one alone). The gates are {@link RemiliaRules#corpseClick}; there is no
 *   cooldown.</li>
 *   <li>Only the cause the body shows changes (Wathe's tracked {@code DeathReason} of the body, which every reader of
 *   a body's cause reads: the body HUD of whoever may see it, the Xia Ke's inquest). The shown role, the death record,
 *   the dead player's {@code DeathCause.last} and everything derived from the real death (kill credit, statistics, the
 *   replay) are not touched.</li>
 *   <li>The Detective's deduction and the Xia Ke's inquest find a body's death record by its tick, owner and reason; so
 *   that a changed body still finds its record, the reason the body had first is kept on the body as a command tag
 *   ({@link #recordedReason}). Server-side and saved with the body; a client never sees it.</li>
 * </ul>
 * 蕾米莉亚的主动（所有者 2026-12-09：“右键尸体可更改其死因”，StarRailExpress {@code rightClickEntity}）：空主手对 Wathe 尸体的一次
 * 原版右键，使尸体换成另一个随机死因。点击的写法与猫娘召唤师相同（{@code UseEntityCallback}，位于默认阶段之后的自有阶段，所有交互
 * 锁定都已先拒绝被锁定玩家的点击；只限空手，对尸体使用的物品永远不会被吞掉；客户端对可能属于她的点击回答 SUCCESS，于是只发送
 * {@code interactAt} 数据包，服务端也只处理这一个）。门槛见 {@link RemiliaRules#corpseClick}；没有冷却。只改变尸体显示的死因（尸体
 * 上 Wathe 的同步数据 {@code DeathReason}，所有读取尸体死因的地方都读它：有权查看者的尸体 HUD、侠客的审判）。显示的身份、死亡记录、
 * 死者的 {@code DeathCause.last} 以及由真实死亡派生的一切（击杀归属、统计、回放）都不改动。侦探的推理与侠客的审判按死亡时刻、主人与
 * 死因查找尸体的死亡记录；为了让改过的尸体仍能找到记录，尸体最初的死因以命令标签的形式留在尸体上（{@link #recordedReason}）。只在
 * 服务端、随尸体保存；客户端永远看不到。
 */
public final class RemiliaDeathCauseService {
    /**
     * Runs after the default phase of {@code UseEntityCallback}, as the Cat Necromancer's revival does.
     * 与猫娘召唤师的复活一样，排在 {@code UseEntityCallback} 默认阶段之后。
     */
    static final Identifier CHANGE_PHASE = SparkDLC.id("remilia_death_cause");
    /**
     * Prefix of the command tag that keeps the reason a changed body had first; saved data of the body.
     * 记录被更改尸体最初死因的命令标签前缀；属于尸体的存档数据。
     */
    static final String RECORDED_REASON_TAG = "sparkdlc.remilia_recorded_reason=";
    static final String CHANGED_KEY = "message.sparkdlc.remilia.death_cause.changed";
    static final String REPLAY_KEY = "replay.global.sparkdlc.remilia_death_cause_changed";

    private static boolean registered;

    private RemiliaDeathCauseService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, CHANGE_PHASE);
        UseEntityCallback.EVENT.register(CHANGE_PHASE, (player, world, hand, entity, hit) ->
                onUseEntity(player, world, hand, entity, hit));
        RemiliaReplay.registerPair(RemiliaRules.DEATH_CAUSE_CHANGED_EVENT, REPLAY_KEY);
    }

    /**
     * The reason a body's death was recorded with: what it showed before Remilia first changed it, else what it shows.
     * For the readers that look a body's death record up by its reason (the Detective, the Xia Ke); what a body shows
     * is {@code body.getDeathReason()}.
     * 尸体的死亡被记录时所用的死因：蕾米莉亚第一次更改之前它显示的死因，未被更改时即它现在显示的死因。供按死因查找尸体死亡记录的
     * 读取方使用（侦探、侠客）；尸体显示的死因是 {@code body.getDeathReason()}。
     */
    public static Identifier recordedReason(PlayerBodyEntity body) {
        for (String tag : body.getCommandTags()) {
            if (tag.startsWith(RECORDED_REASON_TAG)) {
                Identifier recorded = Identifier.tryParse(tag.substring(RECORDED_REASON_TAG.length()));
                if (recorded != null) {
                    return recorded;
                }
            }
        }
        return body.getDeathReason();
    }

    /**
     * Both sides. Client: a living Remilia's empty-main-hand click on a body in an ACTIVE round answers SUCCESS, so
     * Fabric sends the {@code interactAt} packet alone and the off hand is never used by the same click. Server:
     * {@link #tryChange} for the {@code interactAt} packet (the one with a hit result); the plain {@code interact}
     * packet of the same click passes.
     * 两端都会执行。客户端：ACTIVE 回合中存活的蕾米莉亚空主手点击尸体时回答 SUCCESS，于是 Fabric 只发送 {@code interactAt} 数据包，
     * 同一次点击也不会使用副手。服务端：对 {@code interactAt} 数据包（带命中结果的那个）执行 {@link #tryChange}；同一次点击的普通
     * {@code interact} 数据包放行。
     */
    private static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity,
                                            @Nullable EntityHitResult hit) {
        if (hand != Hand.MAIN_HAND || !(entity instanceof PlayerBodyEntity body) || player.isSpectator()
                || !player.getMainHandStack().isEmpty()) {
            return ActionResult.PASS;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!RemiliaRules.isRemilia(game.getRole(player))) {
            return ActionResult.PASS;
        }
        if (world.isClient()) {
            return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                    && GameFunctions.isPlayerPlayingAndAlive(player) ? ActionResult.SUCCESS : ActionResult.PASS;
        }
        if (hit == null || !(player instanceof ServerPlayerEntity user)) {
            return ActionResult.PASS;
        }
        return tryChange(user, body);
    }

    /**
     * Server only: answers a click. PASS when it is not hers to answer; FAIL (the click consumed, the Fear line) when
     * she is feared; SUCCESS when the body shows another cause now, and also, with nothing changed and nothing said, for
     * a click within {@link RemiliaRules#DEATH_CAUSE_CLICK_GAP_TICKS} of her last change.
     * 仅服务端：答复一次点击。与她无关时为 PASS；被恐惧时为 FAIL（点击被消耗，给出恐惧提示）；尸体已换成另一个死因时为 SUCCESS；距她上次更改不足
     * {@link RemiliaRules#DEATH_CAUSE_CLICK_GAP_TICKS} 的点击同样为 SUCCESS，但什么都不改、什么都不说。
     */
    public static ActionResult tryChange(ServerPlayerEntity user, PlayerBodyEntity body) {
        if (!(body.getWorld() instanceof ServerWorld world) || body.isRemoved() || user.getServerWorld() != world) {
            return ActionResult.PASS;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        UUID ownerId = body.getPlayerUuid();
        RemiliaRules.CorpseClick verdict = RemiliaRules.corpseClick(
                RemiliaRules.isRemilia(game.getRole(user)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                SparkPlayers.isLivingParticipant(user),
                NoellesTaotieSeekerBridge.isSwallowed(user),
                ControlExpertStun.isStunned(user),
                SparkTraitsApi.isRoleSkillBlocked(user),
                ownerId != null && HiddenBodiesWorldComponent.KEY.get(world).isHidden(ownerId),
                GrandWitchFearService.isPlayerFeared(user));
        switch (verdict) {
            case PASS -> {
                return ActionResult.PASS;
            }
            case FEARED -> {
                GrandWitchFearService.sendSkillBlocked(user);
                return ActionResult.FAIL;
            }
            case CHANGE -> {
                // A held right click repeats every few ticks: the click is hers and is consumed, but the corpse is
                // rerolled (and the replay written) at most once per gap.
                // 按住右键每隔几刻重复一次：这次点击属于她并被消耗，但尸体在每个间隔内最多重掷一次（回放也最多写一次）。
                RemiliaComponent state = RemiliaComponent.KEY.get(user);
                long now = world.getTime();
                if (now < state.deathCauseReadyTick()) {
                    return ActionResult.SUCCESS;
                }
                state.setDeathCauseReadyTick(now + RemiliaRules.DEATH_CAUSE_CLICK_GAP_TICKS);
                Identifier before = body.getDeathReason();
                Identifier after = RemiliaRules.changedDeathCause(before, ThreadLocalRandom.current());
                change(body, before, after);
                user.sendMessage(Text.translatable(CHANGED_KEY, Text.translatable(
                        "death_reason." + after.getNamespace() + "." + after.getPath())).formatted(Formatting.GREEN), true);
                NbtCompound extra = new NbtCompound();
                if (ownerId != null) {
                    extra.putUuid("target", ownerId);
                }
                extra.putString("from", before.toString());
                extra.putString("to", after.toString());
                GameRecordManager.recordGlobalEvent(world, RemiliaRules.DEATH_CAUSE_CHANGED_EVENT, user, extra);
                return ActionResult.SUCCESS;
            }
        }
        return ActionResult.PASS;
    }

    /**
     * The body shows {@code after}; the reason it had before the first change stays on it for {@link #recordedReason}.
     * 尸体改为显示 {@code after}；第一次更改之前的死因留在尸体上，供 {@link #recordedReason} 读取。
     */
    private static void change(PlayerBodyEntity body, Identifier before, Identifier after) {
        boolean recorded = false;
        for (String tag : body.getCommandTags()) {
            if (tag.startsWith(RECORDED_REASON_TAG)) {
                recorded = true;
                break;
            }
        }
        if (!recorded) {
            body.addCommandTag(RECORDED_REASON_TAG + before);
        }
        body.setDeathReason(after);
    }
}
