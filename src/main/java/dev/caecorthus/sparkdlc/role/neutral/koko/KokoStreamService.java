package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.skill.mana.WitchManaRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.event.CanTargetBody;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Server side of Koko's corpse stream and of her per-round world tick:
 * <ul>
 *   <li>The corpse stream is a vanilla right-click on a Wathe body ({@code UseEntityCallback}, main hand): the clicked
 *   body glows for everyone for 50 s, +20 mana (never past her natural cap) and +100 traffic, once per dead player,
 *   then its own 30 s cooldown; refused while she is live. Her own client answers SUCCESS for any body so the held
 *   item is never used by the same click; the server alone decides.</li>
 *   <li>About twice a second, for every living Koko: recount the split-screen holders and sync them to her when they
 *   changed, unlock Speed III at the threshold and keep it applied while it is on, latch her win threshold, and drop a
 *   live flag no session
 *   backs any more.</li>
 * </ul>
 * The live stream itself is {@link KokoLiveService}; the speed switch is {@link KokoSpeedService}.
 * Client/server authority: the client only sends the vanilla interaction; role, round, control states, cooldown and
 * Fear are all checked here.
 * 可可尸体直播与每局世界刻的服务端部分：尸体直播是对 Wathe 尸体的一次原版右键（{@code UseEntityCallback}，主手）：被点中的
 * 尸体对所有人发光 50 秒，+20 魔力（不超过自然上限）与 +100 流量，每名死者一次，之后进入它自己的 30 秒冷却；直播中拒绝。
 * 她自己的客户端对任何尸体都回答 SUCCESS，使同一次点击不会再使用手中物品；是否生效只由服务端决定。约每秒两次，对每名存活的
 * 可可：重新统计小分屏持有者并在变化时同步给她，达到阈值时解锁速度 III 并在开启期间保持效果，锁存获胜阈值，以及清掉已没有会话支撑的直播
 * 标记。直播本身见 {@link KokoLiveService}，速度开关见 {@link KokoSpeedService}。客户端/服务端权威：客户端只发送原版交互；
 * 职业、回合、受控状态、冷却与恐惧全部在这里校验。
 */
public final class KokoStreamService {
    /**
     * Runs after the default phase of {@code UseEntityCallback}, so every lock guard (stun, hypnosis, Rift Gate,
     * Kidnapper control, Knight duel seal, opening safe time, Taotie daze) has already refused a locked player's click
     * before the corpse stream sees it.
     * 排在 {@code UseEntityCallback} 默认阶段之后，因此所有锁定拦截（眩晕、催眠、裂隙门、绑匪控制、骑士决斗封印、开局安全
     * 时间、饕餮眩晕）都已先行拒绝被锁定玩家的点击，尸体直播才会看到它。
     */
    static final Identifier CORPSE_PHASE = SparkDLC.id("koko_corpse_stream");

    private KokoStreamService() {
    }

    static void register() {
        UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, CORPSE_PHASE);
        UseEntityCallback.EVENT.register(CORPSE_PHASE, (player, world, hand, entity, hit) ->
                onUseEntity(player, world, hand, entity));
        ServerTickEvents.END_WORLD_TICK.register(KokoStreamService::tick);
    }

    /**
     * Swallowed by a Taotie, stunned by a Control Expert, or role-skill-blocked by a trait (Last Escape, a silenced
     * effective killer). The other locks are payload or interaction guards that run before this code.
     * 被饕餮吞下、被控场专家眩晕，或被词条禁用职业技能（脱险、被沉默的有效杀手）。其余锁定是先于本代码运行的数据包
     * 或交互拦截。
     */
    static boolean isControlled(PlayerEntity player) {
        return NoellesTaotieSeekerBridge.isSwallowed(player)
                || ControlExpertStun.isStunned(player)
                || SparkTraitsApi.isRoleSkillBlocked(player);
    }

    /**
     * Both sides. Client: a living Koko's main-hand click on a body answers SUCCESS, so Fabric sends the interaction
     * and vanilla does not go on to use the held item (a lightstick would otherwise fire from the same click); it
     * predicts nothing else. Server: {@link #streamCorpse}.
     * 两端都会执行。客户端：存活的可可用主手点击尸体时回答 SUCCESS，于是 Fabric 发送该交互，而原版不会继续使用手中物品
     * （否则同一次点击还会用掉应援棒）；除此之外不做任何预测。服务端：见 {@link #streamCorpse}。
     */
    private static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity) {
        if (hand != Hand.MAIN_HAND || !(entity instanceof PlayerBodyEntity body) || player.isSpectator()) {
            return ActionResult.PASS;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!KokoRules.isKoko(game.getRole(player))) {
            return ActionResult.PASS;
        }
        if (world.isClient()) {
            return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                    && GameFunctions.isPlayerPlayingAndAlive(player) ? ActionResult.SUCCESS : ActionResult.PASS;
        }
        return player instanceof ServerPlayerEntity serverPlayer
                ? streamCorpse(serverPlayer, body, game) : ActionResult.PASS;
    }

    /**
     * Server thread. Vanilla has already checked the interaction range; the body must also be hittable (NoellesRoles
     * makes a Scavenger-hidden body unhittable, which is what keeps a crosshair off it; a forged packet is refused the
     * same way), targetable ({@code CanTargetBody}) and in her line of sight. Only the clicked body is streamed. A fake
     * body (a feigned death) is streamed like a real one, so the stream never tells her which bodies are fake; "once"
     * is counted per dead player ({@link #corpseKey}), so a player who keeps feigning death pays her only once.
     * 服务端线程。原版已检查交互距离；尸体还必须可被命中（NoellesRoles 让被清道夫藏起的尸体不可命中，准星因此对不上它；
     * 伪造的数据包同样被拒绝）、可被瞄准（{@code CanTargetBody}）且在她的视线内。只直播被点中的那具尸体。假尸体（假死）与
     * 真尸体一样可以直播，因此直播不会告诉她哪些尸体是假的；“一次”按死者计（{@link #corpseKey}），反复假死的玩家只会让她
     * 得到一次奖励。
     */
    private static ActionResult streamCorpse(ServerPlayerEntity player, PlayerBodyEntity body, GameWorldComponent game) {
        long now = player.getServerWorld().getTime();
        KokoComponent state = KokoComponent.KEY.get(player);
        KokoRules.CorpseVerdict verdict = KokoRules.corpseVerdict(
                true,
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player),
                isControlled(player),
                body.canHit() && CanTargetBody.EVENT.invoker().canTarget(player, body) && player.canSee(body),
                GrandWitchFearService.isPlayerFeared(player),
                state.isLive(),
                state.corpseCooldownRemaining(now) <= 0,
                state.hasStreamed(corpseKey(body)));
        switch (verdict) {
            case PASS -> {
                return ActionResult.PASS;
            }
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case LIVE -> tell(player, Text.translatable("message.sparkdlc.koko.corpse.live"));
            case COOLING -> tell(player, Text.translatable("message.sparkdlc.koko.corpse.cooldown",
                    TickTime.ceilSeconds(state.corpseCooldownRemaining(now))));
            case ALREADY_STREAMED -> tell(player, Text.translatable("message.sparkdlc.koko.corpse.already"));
            case USE -> {
                // The body lights up for 50 s for everyone: vanilla Glowing, as the NoellesRoles Noisemaker does.
                // 尸体对所有人发光 50 秒：原版发光，与 NoellesRoles 大嗓门的做法相同。
                body.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, KokoRules.CORPSE_GLOW_TICKS,
                        0, false, false));
                state.recordCorpseStream(corpseKey(body), now);
                int manaGain = addCorpseMana(player, game);
                KokoReplay.recordCorpseStream(player, body.getPlayerUuid());
                cue(player, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8F, 0.8F);
                player.sendMessage(Text.translatable("message.sparkdlc.koko.corpse.streamed",
                        KokoRules.CORPSE_TRAFFIC, manaGain), true);
                KokoSpeedService.checkUnlock(player, state, game.getAllPlayers().size());
                return ActionResult.SUCCESS;
            }
        }
        // A refusal still consumes the click, as her client predicted. / 被拒绝的点击同样被吞掉，与她客户端的预测一致。
        return ActionResult.FAIL;
    }

    /**
     * +{@link KokoRules#CORPSE_MANA}, never past her natural cap ({@code WitchManaRules.naturalCap}); returns what was
     * added.
     * +{@link KokoRules#CORPSE_MANA}，不超过她的自然上限（{@code WitchManaRules.naturalCap}）；返回实际增加的量。
     */
    private static int addCorpseMana(ServerPlayerEntity player, GameWorldComponent game) {
        WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(player);
        if (!mana.hasManaSystem()) {
            return 0;
        }
        int gain = KokoRules.corpseManaGain(mana.getMana(), WitchManaRules.naturalCap(game.getRole(player)));
        mana.addMana(gain);
        return gain;
    }

    /**
     * What "each corpse only once" counts: the dead player the body belongs to, or the body entity itself when it has
     * no owner. A second body of the same player (a repeated feigned death, a fake body and then the real one) is the
     * same corpse to her.
     * “每具尸体只能一次”的计数对象：尸体所属的死者；尸体没有主人时退回到尸体实体本身。同一名玩家的第二具尸体（反复假死，或先
     * 假尸体后真尸体）对她来说是同一具。
     */
    static UUID corpseKey(PlayerBodyEntity body) {
        UUID owner = body.getPlayerUuid();
        return owner != null ? owner : body.getUuid();
    }

    private static void tell(ServerPlayerEntity player, Text message) {
        player.sendMessage(message.copy().formatted(Formatting.RED), true);
    }

    /** The corpse-stream cue is heard by the players around her. / 尸体直播的提示音附近的玩家都能听到。 */
    private static void cue(ServerPlayerEntity player, SoundEvent sound, float volume, float pitch) {
        player.getWorld().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundCategory.PLAYERS,
                volume, pitch);
    }

    /**
     * Every {@link KokoRules#SPLIT_SCREEN_REFRESH_TICKS} world ticks. A player who is neither a Koko nor holds any
     * Koko state costs one role lookup and one component lookup; the holders are counted once per world, and only when
     * a living Koko is in it.
     * 每 {@link KokoRules#SPLIT_SCREEN_REFRESH_TICKS} 个世界刻执行。既不是可可、也没有可可状态的玩家只花一次职业查询与一次组件
     * 查询；持有者每个世界只统计一次，而且只在其中有存活的可可时统计。
     */
    private static void tick(ServerWorld world) {
        if (world.getTime() % KokoRules.SPLIT_SCREEN_REFRESH_TICKS != 0L) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        boolean roundActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        Set<UUID> holders = null;
        for (ServerPlayerEntity player : world.getPlayers()) {
            boolean koko = KokoRules.isKoko(game.getRole(player));
            KokoComponent state = KokoComponent.KEY.get(player);
            if (!koko && state.idle()) {
                continue;
            }
            // A live flag with no session behind it (a server restart, a lost session) would block her forever.
            // 没有会话支撑的直播标记（服务器重启、丢失的会话）会让她永远无法开播。
            if (state.isLive() && !KokoLiveService.hasSession(player.getUuid())) {
                state.endLive(world.getTime());
            }
            boolean livingKoko = koko && roundActive && GameFunctions.isPlayerPlayingAndAlive(player)
                    && !player.isSpectator();
            if (!livingKoko) {
                state.setSplitScreenHolders(Set.of());
                continue;
            }
            if (holders == null) {
                holders = KokoSplitScreenService.holderIds(KokoSplitScreenService.holders(world, game));
            }
            state.setSplitScreenHolders(holders);
            KokoSpeedService.checkUnlock(player, state, game.getAllPlayers().size());
            if (state.speedOn()) {
                KokoSpeedService.apply(player);
            }
        }
    }

    /**
     * Role assignment and Wathe's {@code ResetPlayer}: aborts her live session, clears every timer and her traffic,
     * and takes back her Speed III.
     * 身份分配与 Wathe 的 {@code ResetPlayer}：中断她的直播会话，清空全部计时与流量，并收回她的速度 III。
     */
    static void clear(ServerPlayerEntity player) {
        KokoLiveService.abort(player);
        KokoComponent.KEY.get(player).clear();
        KokoSpeedService.removePermanentSpeed(player);
    }

    /** A living, non-spectator participant of an ACTIVE round; safe on both sides. / ACTIVE 回合中存活且非旁观的参与者；两端均可调用。 */
    static boolean inActiveRound(@Nullable PlayerEntity player) {
        return player != null
                && GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator();
    }
}
