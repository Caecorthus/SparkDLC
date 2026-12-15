package dev.caecorthus.sparkdlc.role.neutral.vulture;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesVultureDecoyGuard;
import dev.caecorthus.sparkdlc.role.AbilityLocks;
import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianDecoyBodies;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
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
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.agmas.noellesroles.vulture.VulturePlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The Vulture eats like Dio feeds (owner 2026-12-13: "秃鹫吃尸体改为像迪奥一样吃尸体（吃完后尸体依旧消失）").
 * <ul>
 *   <li>Two ways to start, one channel: a vanilla right-click on a Wathe body with an empty main hand
 *   ({@code UseEntityCallback} in its own phase after the default one, Dio's interaction: the client answers SUCCESS so
 *   only the {@code interactAt} packet is sent, the server acts on that packet alone), or NoellesRoles' ability key
 *   ({@code noellesroles:vulture}, whose receiver now only starts a channel, see
 *   {@code mixin.role.neutral.vulture.NoellesVultureEatChannelMixin}), so the "press G to eat" prompt stays true.</li>
 *   <li>Start ({@link VultureEatRules#startVerdict}): a living, unswallowed Vulture of an ACTIVE round, not already
 *   eating, NoellesRoles' ability cooldown over, the body within 3 blocks; never while
 *   {@link SparkTraitsApi#isRoleSkillBlocked} (the Decree Mage's 禁止释放技能 says so on the action bar) or an
 *   {@link AbilityLocks#ROLE_SKILL} lock holds; never for a
 *   body NoellesRoles' receiver would refuse: a Hiro / Lone Dancer fake body silently, a Magician decoy with the
 *   decoy line. A Partygoer corpse, the Fiend's and the Charon's fake corpses are eaten as before.</li>
 *   <li>The channel (3 s, {@link VultureEatComponent}): rooted (speed x0), the swimming pose and no jump
 *   ({@code mixin.role.neutral.vulture.PlayerEntityVultureEatMixin}). Dropped, with no eat and no cooldown, once the
 *   Vulture is no longer a living, unswallowed Vulture of an ACTIVE round, or the body is gone or farther than 5
 *   blocks. Somebody else's time stop holds it, as it holds Dio.</li>
 *   <li>Completion: NoellesRoles' own receiver eats the body ({@link NoellesVultureEatReceiver}), so the body still
 *   disappears and every existing hook applies; no Speed III any more. When the eaten count reaches 3, 6, 9, ... the
 *   Vulture is paid {@link VultureEatRules#BONUS_COINS} once per threshold, with an action-bar line.</li>
 * </ul>
 * 秃鹫像迪奥吸食一样进食（所有者 2026-12-13：“秃鹫吃尸体改为像迪奥一样吃尸体（吃完后尸体依旧消失）”）。
 * <ul>
 *   <li>两种开始方式，同一种引导：空主手对 Wathe 尸体的原版右键（{@code UseEntityCallback}，位于默认阶段之后的自有阶段，即迪奥的
 *   交互：客户端答复 SUCCESS，因此只发送 {@code interactAt} 数据包，服务端只对该数据包执行），或 NoellesRoles 的技能键
 *   （{@code noellesroles:vulture}，其接收器现在只开始引导，见 {@code mixin.role.neutral.vulture.NoellesVultureEatChannelMixin}），
 *   因此“按 G 吃掉尸体”的提示仍然正确。</li>
 *   <li>开始条件（{@link VultureEatRules#startVerdict}）：ACTIVE 回合中存活且未被吞噬的秃鹫，未在进食，NoellesRoles 技能冷却已结束，
 *   尸体在 3 格内；{@link SparkTraitsApi#isRoleSkillBlocked}（律令法师的“禁止释放技能”会在动作栏提示）或
 *   {@link AbilityLocks#ROLE_SKILL} 锁成立时不能开始；NoellesRoles
 *   接收器会拒绝的尸体不能开始：希罗 / 怜人的假尸体静默拒绝，魔术师诱饵给出诱饵提示。派对客尸体、魔人与卡戎的假尸体照旧可吃。</li>
 *   <li>引导（3 秒，{@link VultureEatComponent}）：定身（移速 x0）、游泳姿势、不能跳
 *   （{@code mixin.role.neutral.vulture.PlayerEntityVultureEatMixin}）。秃鹫不再是 ACTIVE 回合中存活且未被吞噬的秃鹫，或尸体消失、
 *   远于 5 格时中断，不进食、不进冷却。他人的时停会让它暂停，与迪奥相同。</li>
 *   <li>完成：由 NoellesRoles 自己的接收器吃掉尸体（{@link NoellesVultureEatReceiver}），因此尸体照旧消失，所有既有钩子照常生效；
 *   不再获得速度 III。进食计数达到 3、6、9…时，每个门槛向秃鹫支付一次 {@link VultureEatRules#BONUS_COINS} 金币，并在动作栏
 *   提示。</li>
 * </ul>
 */
public final class VultureEatService {
    static final Identifier EAT_PHASE = SparkDLC.id("vulture_eat");
    private static boolean registered;

    private VultureEatService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, EAT_PHASE);
        UseEntityCallback.EVENT.register(EAT_PHASE, VultureEatService::onUseEntity);
        // Wathe clears status effects but never attribute modifiers, so a reset player loses the root here.
        // Wathe 只清除状态效果、从不清除属性修饰符，因此被重置的玩家在这里解除定身。
        ResetPlayer.EVENT.register(player -> {
            VultureEatComponent.KEY.get(player).clearAll();
            root(player, false);
        });
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> clearWorld(world));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> clearWorld(world));
    }

    private static void clearWorld(World world) {
        if (world instanceof ServerWorld serverWorld) {
            for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                VultureEatComponent.KEY.get(player).clearAll();
                root(player, false);
            }
        }
    }

    /**
     * Both sides. Client: a living Vulture's empty-main-hand click on a body in an ACTIVE round answers SUCCESS, so
     * Fabric sends the {@code interactAt} packet alone; nothing is predicted. Server: {@link #tryStart} for the
     * {@code interactAt} packet (the one with a hit result).
     * 两端可用。客户端：ACTIVE 回合中存活的秃鹫空主手点击尸体时答复 SUCCESS，因此 Fabric 只发送 {@code interactAt} 数据包；不做
     * 预测。服务端：对 {@code interactAt} 数据包（带命中结果的那个）调用 {@link #tryStart}。
     */
    private static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity,
                                            @Nullable EntityHitResult hit) {
        if (hand != Hand.MAIN_HAND || !(entity instanceof PlayerBodyEntity body) || player.isSpectator()
                || !player.getMainHandStack().isEmpty()) {
            return ActionResult.PASS;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!VultureSkateboardRules.isVulture(game.getRole(player))) {
            return ActionResult.PASS;
        }
        if (world.isClient()) {
            return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                    && GameFunctions.isPlayerPlayingAndAlive(player) ? ActionResult.SUCCESS : ActionResult.PASS;
        }
        if (hit == null || !(player instanceof ServerPlayerEntity vulture)) {
            return ActionResult.PASS;
        }
        return tryStart(vulture, body) ? ActionResult.SUCCESS : ActionResult.PASS;
    }

    /**
     * Server, NoellesRoles' ability key: the body the client named, looked up in the Vulture's world.
     * 服务端，NoellesRoles 技能键：客户端指明的尸体，在秃鹫所在世界中查找。
     */
    public static void startFromKey(ServerPlayerEntity vulture, @Nullable UUID bodyUuid) {
        if (bodyUuid == null) {
            return;
        }
        Entity entity = vulture.getServerWorld().getEntity(bodyUuid);
        if (entity instanceof PlayerBodyEntity body) {
            tryStart(vulture, body);
        }
    }

    /** Server: starts a channel on {@code body}; true when it started. / 服务端：对 {@code body} 开始引导；开始时返回 true。 */
    static boolean tryStart(ServerPlayerEntity vulture, PlayerBodyEntity body) {
        if (body.isRemoved() || body.getWorld() != vulture.getWorld()) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(vulture.getWorld());
        if (!VultureSkateboardRules.isVulture(game.getRole(vulture))) {
            return false;
        }
        if (SparkTraitsApi.isRoleSkillBlocked(vulture)) {
            if (Decrees.isRestricted(vulture, Decree.SKILL)) {
                Decrees.notifyBlocked(vulture);
            }
            return false;
        }
        // The Vulture's other skills' locks (Engineer stun, Last Stand pending), as the skateboard and Super Curse.
        // 与滑板、超级骂相同的秃鹫技能锁（工程师定身、待决的背水一战）。
        if (AbilityLocks.isLocked(vulture, AbilityLocks.ROLE_SKILL)) {
            return false;
        }
        VultureEatComponent state = VultureEatComponent.KEY.get(vulture);
        VultureEatRules.StartVerdict verdict = VultureEatRules.startVerdict(
                true,
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(vulture) && !vulture.isSpectator(),
                SwallowedPlayerComponent.isPlayerSwallowed(vulture),
                state.isEating(),
                AbilityPlayerComponent.KEY.get(vulture).getCooldown() > 0,
                true,
                vulture.distanceTo(body));
        if (verdict != VultureEatRules.StartVerdict.START) {
            return false;
        }
        // What NoellesRoles' receiver would refuse (NoellesVultureMealBodiesMixin): a fake body silently, a decoy with
        // its line. / NoellesRoles 接收器会拒绝的（NoellesVultureMealBodiesMixin）：假尸体静默拒绝，诱饵给出提示。
        if (FeigningVictims.isFakeBody(body) || SparkTraitsApi.isFakeDeathBody(body)) {
            return false;
        }
        if (MagicianDecoyBodies.isDecoy(body)) {
            vulture.sendMessage(Text.translatable(NoellesVultureDecoyGuard.DECOY_BODY_MESSAGE), true);
            return false;
        }
        state.start(body.getUuid());
        root(vulture, true);
        vulture.stopUsingItem();
        vulture.getServerWorld().playSound(null, vulture.getX(), vulture.getY(), vulture.getZ(),
                SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.PLAYERS, 1.0F, 0.8F);
        vulture.sendMessage(Text.translatable("message.sparkdlc.vulture.eat.start").formatted(Formatting.GOLD), true);
        return true;
    }

    /** Server, one tick of a running channel ({@link VultureEatComponent#serverTick}). / 服务端，进行中引导的一刻。 */
    static void tick(ServerPlayerEntity vulture, VultureEatComponent state) {
        PlayerBodyEntity body = findBody(vulture, state.body());
        GameWorldComponent game = GameWorldComponent.KEY.get(vulture.getWorld());
        boolean keeps = VultureEatRules.keepsEating(
                VultureSkateboardRules.isVulture(game.getRole(vulture)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(vulture) && !vulture.isSpectator(),
                SwallowedPlayerComponent.isPlayerSwallowed(vulture),
                body != null,
                body == null ? Double.MAX_VALUE : vulture.distanceTo(body));
        if (!keeps) {
            state.finish();
            root(vulture, false);
            return;
        }
        if (TimeStops.isFrozen(vulture)) {
            return;
        }
        if (state.tickDown()) {
            complete(vulture, state, body);
        }
    }

    private static @Nullable PlayerBodyEntity findBody(ServerPlayerEntity vulture, @Nullable UUID bodyUuid) {
        if (bodyUuid == null) {
            return null;
        }
        Entity entity = vulture.getServerWorld().getEntity(bodyUuid);
        return entity instanceof PlayerBodyEntity body && !body.isRemoved() ? body : null;
    }

    private static void complete(ServerPlayerEntity vulture, VultureEatComponent state, PlayerBodyEntity body) {
        UUID bodyUuid = body.getUuid();
        state.finish();
        root(vulture, false);
        VulturePlayerComponent meals = VulturePlayerComponent.KEY.get(vulture);
        int before = meals.getBodiesEaten();
        NoellesVultureEatReceiver.eat(vulture, bodyUuid);
        int after = meals.getBodiesEaten();
        if (after > before) {
            payBonuses(vulture, state, after);
        }
    }

    /** The every-third-body bonus, once per threshold. / 每吃三具尸体的奖励，每个门槛一次。 */
    private static void payBonuses(ServerPlayerEntity vulture, VultureEatComponent state, int bodiesEaten) {
        int coins = VultureEatRules.coinsOwed(bodiesEaten, state.bonusesPaid());
        // Paid up to the count now; a paid count above it (NoellesRoles reset the count) comes down to it.
        // 已付次数对齐到当前计数；高于它时（NoellesRoles 重置了计数）降到当前值。
        state.setBonusesPaid(VultureEatRules.bonusesDue(bodiesEaten));
        if (coins <= 0) {
            return;
        }
        PlayerShopComponent.KEY.get(vulture).addToBalance(coins);
        vulture.sendMessage(Text.translatable("message.sparkdlc.vulture.eat.bonus", bodiesEaten, coins)
                .formatted(Formatting.GOLD), true);
    }

    private static void root(ServerPlayerEntity vulture, boolean rooted) {
        EntityAttributeInstance speed = vulture.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(VultureEatRules.ROOT_MODIFIER_ID);
        if (rooted) {
            speed.addTemporaryModifier(new EntityAttributeModifier(VultureEatRules.ROOT_MODIFIER_ID,
                    VultureEatRules.ROOT_SPEED, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
}
