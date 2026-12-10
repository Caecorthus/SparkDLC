/*
 * Derived from StarRailExpress DIORoleData (feedOnCorpse, completeFeeding) and RiceEventRegister at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianDecoyBodies;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCorpseComponent;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanFeignService;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendFakeBodies;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.CanTargetBody;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Dio feeds on bodies (吸食尸体, owner 2026-12-09).
 * <ul>
 *   <li>A vanilla right-click on a Wathe body with an empty main hand ({@code UseEntityCallback}, in a phase after the
 *   default one, so every interaction lock, a time-stop freeze included, has already refused a locked player's click).
 *   An empty hand only, as the Cat Necromancer's revival and the Detective's deduction: an item used on a body (the
 *   body bag, the T-Virus, ...) is never swallowed by the role. The client answers SUCCESS for a click that could be
 *   his, so only the {@code interactAt} packet is sent; the server acts on that packet alone.</li>
 *   <li>The body must be real (no fake body of any feature, no Partygoer corpse, nothing {@code CanTargetBody} hides,
 *   its owner really dead), within 3 blocks and not fed on before ({@link DioFedBodyComponent}); it is marked at the
 *   start and stays where it is, so revivals and every other body feature still work on it.</li>
 *   <li>One click starts a forced 3 s channel ({@link DioComponent#serverTick}): Dio cannot walk or jump and lies in
 *   the swimming pose ({@code mixin.role.killer.dio.PlayerEntityDioFeedMixin}); nothing ends it early but his death,
 *   the loss of the role or the round's end. A Dio frozen by somebody else's time stop waits; inside his own he goes
 *   on.</li>
 *   <li>On completion: feed count +1, +30 coins, Speed II for 5 s, a time-stop charge on feeds 1, 4, 7, ... (5 at
 *   most), the Final Carnival unlocked by the 8th. A feed started during the Carnival adds 30 s to it at once.</li>
 * </ul>
 * 迪奥吸食尸体（所有者 2026-12-09）。
 * <ul>
 *   <li>空主手对 Wathe 尸体的原版右键（{@code UseEntityCallback}，位于默认阶段之后的阶段，因此每个交互锁——包括时停冻结——都已
 *   拒绝被锁玩家的点击）。只认空手，与猫娘召唤师的复活、侦探的推理一致：对尸体使用的物品（裹尸袋、T 病毒等）绝不会被职业吞掉。
 *   客户端对可能属于他的点击答复 SUCCESS，因此只发送 {@code interactAt} 数据包；服务端只对该数据包执行。</li>
 *   <li>尸体必须是真的（不是任何功能的假尸体、不是派对客尸体、未被 {@code CanTargetBody} 隐藏、其主人确已死亡）、在 3 格之内且
 *   此前未被吸食（{@link DioFedBodyComponent}）；开始时即做标记，尸体留在原地，因此复活与其他尸体功能照常对它生效。</li>
 *   <li>一次点击开始 3 秒的强制引导（{@link DioComponent#serverTick}）：迪奥不能行走或跳跃，并保持游泳姿势
 *   （{@code mixin.role.killer.dio.PlayerEntityDioFeedMixin}）；除了他的死亡、失去职业或回合结束，没有任何东西能提前结束它。
 *   被他人时停冻结的迪奥原地等待；在自己的时停里则继续。</li>
 *   <li>完成时：吸食次数 +1、+30 金币、5 秒速度 II，第 1、4、7…次给予一次时停充能（最多 5 次），第 8 次解锁最后的狂欢。
 *   狂欢期间开始的吸食立刻为其增加 30 秒。</li>
 * </ul>
 */
public final class DioFeedService {
    static final Identifier FEED_PHASE = SparkDLC.id("dio_feed");
    private static boolean registered;

    private DioFeedService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, FEED_PHASE);
        UseEntityCallback.EVENT.register(FEED_PHASE, DioFeedService::onUseEntity);
    }

    /**
     * Both sides. Client: a living Dio's empty-main-hand click on a body in an ACTIVE round answers SUCCESS, so Fabric
     * sends the {@code interactAt} packet alone; nothing else is predicted. Server: {@link #tryFeed} for the
     * {@code interactAt} packet (the one with a hit result); the plain {@code interact} packet of the same click passes.
     * 两端可用。客户端：ACTIVE 回合中存活的迪奥空主手点击尸体时答复 SUCCESS，因此 Fabric 只发送 {@code interactAt} 数据包；不做
     * 其他预测。服务端：对 {@code interactAt} 数据包（带命中结果的那个）调用 {@link #tryFeed}；同一次点击的普通 {@code interact}
     * 数据包放行。
     */
    private static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity,
                                            @Nullable EntityHitResult hit) {
        if (hand != Hand.MAIN_HAND || !(entity instanceof PlayerBodyEntity body) || player.isSpectator()
                || !player.getMainHandStack().isEmpty()) {
            return ActionResult.PASS;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!DioRules.isDio(game.getRole(player))) {
            return ActionResult.PASS;
        }
        if (world.isClient()) {
            return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                    && GameFunctions.isPlayerPlayingAndAlive(player) ? ActionResult.SUCCESS : ActionResult.PASS;
        }
        if (hit == null || !(player instanceof ServerPlayerEntity dio)) {
            return ActionResult.PASS;
        }
        return tryFeed(dio, body);
    }

    /**
     * Server only: answers a click. PASS when the click is not his to answer; SUCCESS when a feed started; FAIL (the
     * click consumed, a short action-bar line) for a body fed on before.
     * 仅服务端：答复一次点击。点击不该由他答复时 PASS；吸食开始时 SUCCESS；尸体此前已被吸食时 FAIL（消耗这次点击，并显示一行
     * 动作栏提示）。
     */
    public static ActionResult tryFeed(ServerPlayerEntity dio, PlayerBodyEntity body) {
        if (body.isRemoved() || body.getWorld() != dio.getWorld()) {
            return ActionResult.PASS;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(dio.getWorld());
        if (!DioRules.isDio(game.getRole(dio))) {
            return ActionResult.PASS;
        }
        // 禁止释放技能 (Decree Mage) and every other role-skill block (Last Escape, a silenced killer, the Lone Walker
        // Moment), as for Dio's time stop: no feed starts, the body stays unfed; a channel already running goes on.
        // “禁止释放技能”（律令法师）以及其他所有职业技能封锁（脱险、被沉默的杀手、孤行者时刻），与迪奥的时停相同：不会开始
        // 吸食，尸体保持未被吸食；已在进行的引导照常继续。
        if (SparkTraitsApi.isRoleSkillBlocked(dio)) {
            if (Decrees.isRestricted(dio, Decree.SKILL)) {
                Decrees.notifyBlocked(dio);
            }
            return ActionResult.PASS;
        }
        DioComponent state = DioComponent.KEY.get(dio);
        DioRules.FeedVerdict verdict = DioRules.feedVerdict(
                true,
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(dio) && !dio.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(dio),
                state.isFeeding(),
                isRealBody(dio, game, body),
                dio.distanceTo(body) <= DioRules.FEED_RANGE,
                DioFedBodyComponent.isFed(body));
        switch (verdict) {
            case START -> {
                begin(dio, state, body);
                return ActionResult.SUCCESS;
            }
            case EATEN -> {
                dio.sendMessage(Text.translatable("message.sparkdlc.dio.feed.eaten"), true);
                return ActionResult.FAIL;
            }
            default -> {
                return ActionResult.PASS;
            }
        }
    }

    /**
     * A body Dio may feed on: no feature's fake body (a feigning Charon or Fiend, Hiro's victims and the Lone Dancer,
     * the Magician's decoy, a pending Last Stand, Depression), no Partygoer corpse, nothing Wathe's body-targeting
     * seam hides (the Scavenger's hidden bodies), and an owner who is really dead.
     * 迪奥可以吸食的尸体：不是任何功能的假尸体（假死的卡戎或魔人、希罗的受害者与怜人、魔术师的替身、待定的背水一战、抑郁），
     * 不是派对客尸体，未被 Wathe 的尸体索敌接缝隐藏（清道夫藏起的尸体），且其主人确已死亡。
     */
    static boolean isRealBody(ServerPlayerEntity dio, GameWorldComponent game, PlayerBodyEntity body) {
        UUID owner = body.getPlayerUuid();
        return owner != null
                && !FerrymanFeignService.isFakeBody(body)
                && !FiendFakeBodies.isFake(body)
                && !FeigningVictims.isFakeBody(body)
                && !MagicianDecoyBodies.isDecoy(body)
                && !SparkTraitsApi.isFakeDeathBody(body)
                && !PartygoerCorpseComponent.isPartygoerCorpse(body)
                && game.isPlayerDead(owner)
                && CanTargetBody.EVENT.invoker().canTarget(dio, body);
    }

    private static void begin(ServerPlayerEntity dio, DioComponent state, PlayerBodyEntity body) {
        DioFedBodyComponent.KEY.get(body).mark();
        state.startFeed();
        root(dio, true);
        dio.stopUsingItem();
        sound(dio, SoundEvents.ENTITY_GENERIC_EAT, 0.8F);
        dio.sendMessage(Text.translatable("message.sparkdlc.dio.feed.start").formatted(Formatting.RED), true);
        // "下一次吸食尸体增加30s临时生命": applied when the feed starts, every started feed (StarRailExpress).
        // “下一次吸食尸体增加30s临时生命”：在吸食开始时生效，每次开始的吸食都算（StarRailExpress）。
        DioCarnival.onFeedStarted(dio, state);
    }

    /** Whether a running channel goes on: still a living Dio of an ACTIVE round. / 进行中的引导是否继续：仍是 ACTIVE 回合中存活的迪奥。 */
    static boolean keepsFeeding(ServerPlayerEntity dio) {
        GameWorldComponent game = GameWorldComponent.KEY.get(dio.getWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && DioRules.isDio(game.getRole(dio))
                && GameFunctions.isPlayerPlayingAndAlive(dio);
    }

    /** A Dio frozen by somebody else's time stop does not chew. / 被他人时停冻结的迪奥不会继续吸食。 */
    static boolean waits(ServerPlayerEntity dio) {
        return TimeStops.isFrozen(dio);
    }

    /** Ends a channel without a feed (death, role lost, round over); the body stays marked. / 不计吸食地结束引导（死亡、失去职业、回合结束）；尸体的标记保留。 */
    static void cancel(ServerPlayerEntity dio, DioComponent state) {
        state.stopFeed();
        root(dio, false);
    }

    static void complete(ServerPlayerEntity dio, DioComponent state) {
        root(dio, false);
        int chargesBefore = state.charges();
        boolean readyBefore = state.carnivalUnlocked();
        state.recordFeed();
        PlayerShopComponent.KEY.get(dio).addToBalance(DioRules.FEED_COINS);
        dio.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, DioRules.FEED_SPEED_TICKS,
                DioRules.FEED_SPEED_AMPLIFIER, false, false, true));
        sound(dio, SoundEvents.ENTITY_PLAYER_BURP, 1.0F);
        // The two unlock lines go to chat: the action bar holds one line, and the result line below would replace them.
        // 两条解锁提示发到聊天栏：动作栏只能显示一行，下面的结果提示会把它们顶掉。
        if (state.charges() > chargesBefore) {
            dio.sendMessage(Text.translatable("message.sparkdlc.dio.time_stop.unlocked", state.charges())
                    .formatted(Formatting.GOLD), false);
        }
        if (state.carnivalUnlocked() && !readyBefore) {
            dio.sendMessage(Text.translatable("message.sparkdlc.dio.final_carnival.unlocked")
                    .formatted(Formatting.DARK_RED, Formatting.BOLD), false);
        }
        dio.sendMessage(Text.translatable("message.sparkdlc.dio.feed.complete", DioRules.FEED_COINS)
                .formatted(Formatting.GREEN), true);
    }

    private static void root(ServerPlayerEntity dio, boolean rooted) {
        EntityAttributeInstance speed = dio.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(DioRules.FEED_ROOT_MODIFIER_ID);
        if (rooted) {
            speed.addTemporaryModifier(new EntityAttributeModifier(DioRules.FEED_ROOT_MODIFIER_ID,
                    DioRules.FEED_ROOT_SPEED, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void sound(ServerPlayerEntity dio, SoundEvent sound, float pitch) {
        dio.getServerWorld().playSound(null, dio.getX(), dio.getY(), dio.getZ(), sound, SoundCategory.PLAYERS, 1.0F,
                pitch);
    }
}
