/*
 * Derived from StarRailExpress TomatoHeadRoleData (useTransform, serverTick, endTomatoForm, tickStepOn) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.item.tomato.TomatoEffects;
import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The Tomato Head's transform (变成西红柿, owner 2026-12-09) and the tomato form's whole lifecycle, on the Barbarian's
 * Smoke Breath pattern: the empty {@code sparkdlc:use_tomato_head_transform} payload (common initializer, so both
 * sides know the type; only the server receiver acts), the replay line and the cooldown.
 *
 * <p><b>Start.</b> A request that passes {@link TomatoHeadRules#verdict} takes the 100 coins, starts the 90 s cooldown
 * (counted from the cast) and sets the form's end tick in {@link TomatoHeadComponent}, which every client receives.
 * From that tick {@link TomatoForm#isInForm} holds, and with it everything the form is: the 0.25 box, no entity
 * pushing, the shrunken part hitboxes, no pickups, and the input hold ({@code ControlExpertStun.isStunned}: no item
 * use, attack, block or entity interaction, no weapon or skill payload, no drop or throw, and on the owner's client no
 * movement, jump, hotbar or inventory key; chat, the player list and voice stay, {@code ControlExpertStun.isLightHold}).
 * The server also ends an item use and a ride, closes an open container, stops the player where it stands (falling
 * goes on), remembers that position and holds the player's walking itself: the transient ×0
 * {@code GENERIC_MOVEMENT_SPEED} modifier {@link TomatoHeadRules#FORM_HOLD_MODIFIER_ID}, so a client without the key
 * lock does not walk either; a knockback is velocity and still moves the tomato.</p>
 *
 * <p><b>While it runs</b> (end of every server tick): a living participant whose box meets the tomato's box grown by
 * (0.15, 0.25, 0.15) trips for 3 s ({@link TomatoEffects#trip}), and the same tomato cannot trip the same player again
 * for 3 s.</p>
 *
 * <p><b>End.</b> At its end tick, with the action-bar line; without a word on the player's death, any role assignment,
 * a Wathe reset, the round's end, and as soon as the player is no living Tomato Head of an ACTIVE round. Every end
 * takes the walking hold off. A tomato can be knocked into a gap a player does not fit in, so an end that leaves the
 * player alive in an ACTIVE round settles the body ({@link #settle}): a pose vanilla would choose by itself (standing,
 * else sneaking, else crawling) at the spot or within the width the box grows by, else back to where the form began.
 * A form survives a relog in the component and is picked up again at the join (the hold is put back; a join without
 * a form takes a stale hold off).</p>
 * 特码头的变身（变成西红柿，所有者 2026-12-09）与西红柿形态的完整生命周期，沿用野人烟雾吐息的写法：空的
 * {@code sparkdlc:use_tomato_head_transform} 数据包（在通用初始化器中注册，两端都知道该类型；只有服务端接收器会执行）、回放文案与
 * 冷却。
 *
 * <p><b>开始。</b>通过 {@link TomatoHeadRules#verdict} 的请求扣除 100 金币、开始 90 秒冷却（自施放起算），并在
 * {@link TomatoHeadComponent} 中设置形态结束刻（所有客户端都会收到）。自该刻起 {@link TomatoForm#isInForm} 成立，形态的一切随之
 * 生效：0.25 的碰撞箱、不参与实体推挤、缩小的部位判定箱、不能拾取，以及输入定身（{@code ControlExpertStun.isStunned}：不能使用物品、
 * 攻击、与方块或实体交互，不能发送武器或技能数据包，不能丢弃或投掷，本人客户端上移动、跳跃、快捷栏与背包按键全部失效；聊天、玩家
 * 列表与语音保留，见 {@code ControlExpertStun.isLightHold}）。服务端还会结束正在进行的物品使用与骑乘、关闭打开的容器、让玩家原地
 * 停下（下落照常）、记住该位置，并亲自定住玩家的行走：临时的 ×0 {@code GENERIC_MOVEMENT_SPEED} 修饰符
 * {@link TomatoHeadRules#FORM_HOLD_MODIFIER_ID}，因此没有按键锁的客户端同样走不动；击退是速度，仍能推动西红柿。</p>
 *
 * <p><b>进行中</b>（每个服务端刻末）：碰撞箱与西红柿放大 (0.15, 0.25, 0.15) 后的箱体相交的存活参与者摔倒 3 秒
 * （{@link TomatoEffects#trip}），同一颗西红柿 3 秒内不会再次绊倒同一名玩家。</p>
 *
 * <p><b>结束。</b>到达结束刻时结束并显示动作栏提示；玩家死亡、任何身份分配、Wathe 重置、回合结束，以及玩家不再是 ACTIVE 回合中存活的
 * 特码头时静默结束。每种结束都会解除行走定身。西红柿可能被击退进容不下玩家的缝隙，因此在 ACTIVE 回合中且玩家仍存活的结束会安置身体
 * （{@link #settle}）：在原地或碰撞箱变宽的范围内采用原版自己会选择的姿势（站立，否则潜行，否则匍匐），都不行则回到形态开始的位置。
 * 形态通过组件在重新登录后保留，并在加入时重新接管（重新加上定身；没有形态的加入会移除残留的定身）。</p>
 */
public final class TomatoHeadTransformService {
    public static final String USED_KEY = "message.sparkdlc.tomato_head.transform.used";
    public static final String COOLDOWN_KEY = "message.sparkdlc.tomato_head.transform.cooldown";
    public static final String NO_COINS_KEY = "message.sparkdlc.tomato_head.transform.no_coins";
    public static final String FORM_END_KEY = "message.sparkdlc.tomato_head.form_end";
    /**
     * Players whose form runs, each with who it tripped and until when that player is safe from it; server thread.
     * 形态进行中的玩家，各自附带它绊倒过谁、对方在何时之前不会再被它绊倒；仅服务端线程。
     */
    private static final Map<UUID, Map<UUID, Long>> RUNNING = new LinkedHashMap<>();
    /** The poses {@link #settle} tries, in vanilla's fallback order. / {@link #settle} 依次尝试的姿势，按原版回退顺序。 */
    private static final List<EntityPose> SETTLE_POSES = List.of(EntityPose.STANDING, EntityPose.CROUCHING,
            EntityPose.SWIMMING);
    /** A free spot nearer than this (squared) is the spot itself: no teleport. / 比这更近（平方）的空位视为原地：不传送。 */
    private static final double SETTLE_MOVE_EPSILON_SQUARED = 1.0E-8;
    private static boolean registered;

    private TomatoHeadTransformService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(UseTomatoHeadTransformC2SPacket.ID,
                UseTomatoHeadTransformC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseTomatoHeadTransformC2SPacket.ID,
                (payload, context) -> tryUse(context.player()));
        TomatoHeadReplay.register();
        // Every role assignment and every Wathe reset starts from "ready" and out of the form: neither follows a
        // player into another round or another role. There is no opening cooldown (StarRailExpress sets none).
        // 每次身份分配与每次 Wathe 重置都回到“就绪”且不在形态中：二者都不会跟着玩家进入下一局或另一个职业。没有开局冷却
        // （StarRailExpress 未设置）。
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                end(serverPlayer, false);
            }
            TomatoHeadComponent.KEY.get(player).setReadyTick(0L);
        });
        ResetPlayer.EVENT.register(player -> {
            end(player, false);
            TomatoHeadComponent.KEY.get(player).setReadyTick(0L);
        });
        // A death ends the form first, a death Last Stand intercepts included (the player stands up as a player); the
        // hub's own AFTER listener then drops the tomato of a final death.
        // 死亡先结束形态，被背水一战拦截的死亡也一样（玩家以玩家形态重新站起）；注册中心自己的 AFTER 监听随后为最终死亡掉落西红柿。
        KillPlayer.AFTER.register((victim, killer, reason) -> end(victim, false));
        ServerTickEvents.END_SERVER_TICK.register(TomatoHeadTransformService::tick);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> endAll(world.getServer()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> resume(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RUNNING.clear());
    }

    /**
     * Called on the server thread for every request. The safe-time, stun, daze, session, duel and Fear payload guards
     * already drop most refused requests; this re-checks every gate against server state, so the client can only ask.
     * 每个请求都在服务端线程调用。安全时间、眩晕、饕餮眩晕、各类会话、决斗与恐惧的数据包拦截已丢弃大多数被拒请求；此处按服务端状态
     * 重新检查每个门槛，客户端只能“请求”。
     */
    public static void tryUse(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        TomatoHeadComponent state = TomatoHeadComponent.KEY.get(player);
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        int cooldown = state.cooldownRemaining(now);
        TomatoHeadRules.Verdict verdict = TomatoHeadRules.verdict(
                TomatoHeadRules.isTomatoHead(game.getRole(player)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(player),
                ControlExpertStun.isStunned(player),
                SparkTraitsApi.isRoleSkillBlocked(player),
                state.formEndTick() != 0L,
                cooldown <= 0,
                GrandWitchFearService.isPlayerFeared(player),
                shop.getBalance() >= TomatoHeadRules.TRANSFORM_COST);
        switch (verdict) {
            // Decree Mage 禁止变身: a bound Tomato Head cannot transform; asked last, before the coins and the
            // cooldown. / 律令法师“禁止变身”：受约束的特码头不能变身；最后询问，早于扣金币与冷却。
            case USE -> {
                if (!DecreeEntryGates.refuseMorph(player)) {
                    transform(player, shop, state, now);
                }
            }
            case COOLING_DOWN -> refuse(player, Text.translatable(COOLDOWN_KEY, TickTime.ceilSeconds(cooldown)));
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case NO_COINS -> refuse(player, Text.translatable(NO_COINS_KEY, TomatoHeadRules.TRANSFORM_COST));
            case REFUSE -> {
            }
        }
    }

    private static void refuse(ServerPlayerEntity player, Text message) {
        player.sendMessage(message.copy().formatted(Formatting.RED), true);
    }

    private static void transform(ServerPlayerEntity player, PlayerShopComponent shop, TomatoHeadComponent state,
                                  long now) {
        // addToBalance with a negative amount, the house way for skill costs. / 以负数调用 addToBalance，与其他技能扣费方式相同。
        shop.addToBalance(-TomatoHeadRules.TRANSFORM_COST);
        state.setReadyTick(now + TomatoHeadRules.TRANSFORM_COOLDOWN_TICKS);
        // The line goes out before the hold begins. / 提示在定身开始前发出。
        player.sendMessage(Text.translatable(USED_KEY).formatted(Formatting.GRAY), true);
        TomatoHeadReplay.recordTransform(player);
        start(player, now + TomatoHeadRules.FORM_TICKS);
    }

    /**
     * Server only: puts {@code player} into the form until {@code endTick} (see the class comment). The skill is the
     * only caller in play.
     * 仅服务端：让 {@code player} 进入形态直到 {@code endTick}（见类注释）。对局中只有技能会调用。
     */
    public static void start(ServerPlayerEntity player, long endTick) {
        player.clearActiveItem();
        player.stopRiding();
        player.closeHandledScreen();
        TomatoHeadComponent state = TomatoHeadComponent.KEY.get(player);
        // A form restarted while one runs keeps the first start position. / 形态进行中再次开始时保留最初的起始位置。
        Vec3d began = state.formStart();
        state.startForm(endTick, began != null ? began : player.getPos());
        RUNNING.put(player.getUuid(), new HashMap<>());
        hold(player, true);
        player.calculateDimensions();
        // Stops the owner's client where it stands; gravity goes on. / 让本人客户端原地停下；重力照常。
        Vec3d velocity = player.getVelocity();
        player.setVelocity(0.0, Math.min(velocity.y, 0.0), 0.0);
        player.velocityModified = true;
    }

    /**
     * Server only: ends the form of {@code player}; nothing when none runs (a stale walking hold is still taken off).
     * {@code announce} adds the action-bar line of a form that ran its time. A player who stays alive in an ACTIVE
     * round is settled into space ({@link #settle}); on every other path (death, round start and end, reset) Wathe
     * moves or removes the player itself.
     * 仅服务端：结束 {@code player} 的形态；没有形态时什么也不做（残留的行走定身仍会被移除）。{@code announce} 为到时结束的形态附加
     * 动作栏提示。在 ACTIVE 回合中仍存活的玩家会被安置到容得下的空间（{@link #settle}）；其余路径（死亡、回合开始与结束、重置）由
     * Wathe 自行移动或移除玩家。
     */
    public static void end(ServerPlayerEntity player, boolean announce) {
        TomatoHeadComponent state = TomatoHeadComponent.KEY.get(player);
        RUNNING.remove(player.getUuid());
        hold(player, false);
        if (state.formEndTick() == 0L) {
            return;
        }
        Vec3d began = state.formStart();
        state.setFormEndTick(0L);
        player.calculateDimensions();
        if (player.isAlive() && !player.isSpectator() && GameFunctions.isPlayerPlayingAndAlive(player)
                && GameWorldComponent.KEY.get(player.getWorld()).getGameStatus()
                == GameWorldComponent.GameStatus.ACTIVE) {
            settle(player, began);
        }
        if (announce) {
            player.sendMessage(Text.translatable(FORM_END_KEY).formatted(Formatting.YELLOW), true);
        }
    }

    /**
     * Server only, "无法移动" on the server: adds or removes the form's ×0 walking-speed modifier. Transient (never
     * saved; {@link #resume} puts it back after a relog) and under an id of its own, so no other speed rule of the mod
     * (each owns its id) adds, removes or reads it; multiplied on the total, it also zeroes a sprint, the leg and foot
     * penalties and any bonus. Velocity is not speed: knockback, gravity and falling are untouched.
     * 仅服务端，服务端上的“无法移动”：添加或移除形态的 ×0 行走速度修饰符。它是临时的（从不保存；重新登录后由 {@link #resume} 重新
     * 加上），并使用自己的 id，因此模组中其他速度规则（各有各的 id）不会添加、移除或读取它；它乘在总值上，疾跑、腿脚惩罚与任何加成
     * 同样归零。速度向量不是移速：击退、重力与下落不受影响。
     */
    static void hold(ServerPlayerEntity player, boolean held) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        if (!held) {
            speed.removeModifier(TomatoHeadRules.FORM_HOLD_MODIFIER_ID);
        } else if (!speed.hasModifier(TomatoHeadRules.FORM_HOLD_MODIFIER_ID)) {
            speed.addTemporaryModifier(new EntityAttributeModifier(TomatoHeadRules.FORM_HOLD_MODIFIER_ID, -1.0D,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** Server only: whether the form's walking hold is on {@code player}. / 仅服务端：{@code player} 身上是否有形态的行走定身。 */
    public static boolean isWalkingHeld(ServerPlayerEntity player) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(TomatoHeadRules.FORM_HOLD_MODIFIER_ID);
    }

    /**
     * Server only, right after the form ended and the player has its own dimensions again: makes sure the body is in
     * free space. Vanilla never checks a player whose box grows ({@code Entity#calculateDimensions} leaves players out
     * of its own correction), so a tomato knocked under a ledge or against a wall would end inside blocks. The poses
     * are tried in the order vanilla's {@code PlayerEntity#updatePose} falls back through (standing, sneaking,
     * crawling: the ones it puts a player into by itself when the taller one collides), each at the spot or moved
     * sideways by at most half the width the box grew by, with vanilla's own search for a growing entity
     * ({@code findClosestCollision}); the first that fits is taken (the pose set, the player moved if needed, never
     * through a wall: the move is shorter than the body is wide). When none fits, the player returns to
     * {@code formStart}, where it stood as a player when the form began. Block collisions only; other entities do not
     * count.
     * 仅服务端，在形态刚结束、玩家恢复自身尺寸之后调用：确保身体处于空闲空间。原版从不检查碰撞箱变大的玩家
     * （{@code Entity#calculateDimensions} 的自动修正把玩家排除在外），被击退到矮檐下或墙边的西红柿会在方块里结束形态。按原版
     * {@code PlayerEntity#updatePose} 的回退顺序尝试各姿势（站立、潜行、匍匐：较高的姿势发生碰撞时原版自己会让玩家进入的姿势），每种
     * 姿势都在原地或横向移动至多“碰撞箱变宽量的一半”的范围内，用原版为变大的实体所做的搜索（{@code findClosestCollision}）；采用第
     * 一个容得下的（设置姿势，必要时移动玩家；移动距离小于身体宽度，绝不会穿墙）。都容不下时，玩家回到 {@code formStart}，即形态开始
     * 时它以玩家身份站立的位置。只考虑方块碰撞，不考虑其他实体。
     */
    static void settle(ServerPlayerEntity player, @Nullable Vec3d formStart) {
        ServerWorld world = player.getServerWorld();
        double slack = Math.max(0.0F, player.getDimensions(EntityPose.STANDING).width() - TomatoHeadRules.FORM_WIDTH)
                + 1.0E-6;
        for (EntityPose pose : SETTLE_POSES) {
            EntityDimensions dimensions = player.getDimensions(pose);
            Vec3d centre = player.getPos().add(0.0, dimensions.height() / 2.0, 0.0);
            Optional<Vec3d> free = world.findClosestCollision(player,
                    VoxelShapes.cuboid(Box.of(centre, slack, 1.0E-6, slack)), centre, dimensions.width(),
                    dimensions.height(), dimensions.width());
            if (free.isEmpty()) {
                continue;
            }
            Vec3d feet = free.get().add(0.0, -dimensions.height() / 2.0, 0.0);
            // setPose refreshes the dimensions itself; the pose is tracked data, so every observer follows, and the
            // owner's client reaches the same pose by its own updatePose.
            // setPose 会自行刷新尺寸；姿势是追踪数据，所有观察者随之更新，本人客户端则通过自己的 updatePose 得到同一姿势。
            player.setPose(pose);
            if (feet.squaredDistanceTo(player.getPos()) > SETTLE_MOVE_EPSILON_SQUARED) {
                player.requestTeleport(feet.x, feet.y, feet.z);
            }
            return;
        }
        if (formStart != null) {
            player.setPose(EntityPose.STANDING);
            player.setVelocity(Vec3d.ZERO);
            player.requestTeleport(formStart.x, formStart.y, formStart.z);
        }
    }

    /** End of the server tick: settles every running form and trips whoever stepped on one. / 服务端刻末：结算每个进行中的形态并绊倒踩到的人。 */
    public static void tick(MinecraftServer server) {
        if (RUNNING.isEmpty()) {
            return;
        }
        List<UUID> running = new ArrayList<>(RUNNING.keySet());
        for (UUID uuid : running) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (player == null) {
                RUNNING.remove(uuid);
                continue;
            }
            tickForm(player);
        }
    }

    /** One end-of-tick step of {@code player}'s form. / {@code player} 的形态在刻末的一步。 */
    static void tickForm(ServerPlayerEntity player) {
        TomatoHeadComponent state = TomatoHeadComponent.KEY.get(player);
        if (state.formEndTick() == 0L) {
            RUNNING.remove(player.getUuid());
            return;
        }
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        boolean livingTomatoHead = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && TomatoHeadRules.isTomatoHead(game.getRole(player))
                && GameFunctions.isPlayerPlayingAndAlive(player);
        if (!livingTomatoHead) {
            end(player, false);
            return;
        }
        if (!state.isInForm(now)) {
            end(player, true);
            return;
        }
        if (TomatoForm.isInForm(player)) {
            tripWalkers(player, world, now);
        }
    }

    private static void tripWalkers(ServerPlayerEntity tomato, ServerWorld world, long now) {
        Map<UUID, Long> tripped = RUNNING.computeIfAbsent(tomato.getUuid(), uuid -> new HashMap<>());
        Box box = tomato.getBoundingBox().expand(TomatoHeadRules.STEP_INFLATE_XZ, TomatoHeadRules.STEP_INFLATE_Y,
                TomatoHeadRules.STEP_INFLATE_XZ);
        for (ServerPlayerEntity walker : world.getPlayers()) {
            Long safeUntil = tripped.get(walker.getUuid());
            if (!TomatoHeadRules.stepTrips(walker == tomato, TomatoRules.PARTICIPANT.test(walker),
                    TomatoForm.isInForm(walker), walker.getBoundingBox().intersects(box),
                    safeUntil == null || now >= safeUntil)) {
                continue;
            }
            TomatoEffects.trip(walker, TomatoHeadRules.STEP_TRIP_TICKS);
            tripped.put(walker.getUuid(), now + TomatoHeadRules.STEP_TRIP_TICKS);
        }
    }

    private static void endAll(@Nullable MinecraftServer server) {
        if (server != null) {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                end(player, false);
            }
        }
        RUNNING.clear();
    }

    /**
     * A join: a saved form is picked up again with its walking hold (the modifier is transient, so a relog lost it);
     * without a form a stale hold is taken off. / 加入时：已保存的形态连同行走定身被重新接管（修饰符是临时的，重新登录后已丢失）；
     * 没有形态时移除残留的定身。
     */
    public static void resume(ServerPlayerEntity player) {
        boolean running = TomatoHeadComponent.KEY.get(player).formEndTick() != 0L;
        hold(player, running);
        if (running) {
            RUNNING.putIfAbsent(player.getUuid(), new HashMap<>());
            player.calculateDimensions();
        }
    }
}
