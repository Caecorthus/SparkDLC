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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * movement, jump or inventory key). The server also ends an item use and a ride, closes an open container and stops
 * the player where it stands (falling goes on).</p>
 *
 * <p><b>While it runs</b> (end of every server tick): a living participant whose box meets the tomato's box grown by
 * (0.15, 0.25, 0.15) trips for 3 s ({@link TomatoEffects#trip}), and the same tomato cannot trip the same player again
 * for 3 s.</p>
 *
 * <p><b>End.</b> At its end tick, with the action-bar line; without a word on the player's death, any role assignment,
 * a Wathe reset, the round's end, and as soon as the player is no living Tomato Head of an ACTIVE round. A form
 * survives a relog in the component and is picked up again at the join.</p>
 * 特码头的变身（变成西红柿，所有者 2026-12-09）与西红柿形态的完整生命周期，沿用野人烟雾吐息的写法：空的
 * {@code sparkdlc:use_tomato_head_transform} 数据包（在通用初始化器中注册，两端都知道该类型；只有服务端接收器会执行）、回放文案与
 * 冷却。
 *
 * <p><b>开始。</b>通过 {@link TomatoHeadRules#verdict} 的请求扣除 100 金币、开始 90 秒冷却（自施放起算），并在
 * {@link TomatoHeadComponent} 中设置形态结束刻（所有客户端都会收到）。自该刻起 {@link TomatoForm#isInForm} 成立，形态的一切随之
 * 生效：0.25 的碰撞箱、不参与实体推挤、缩小的部位判定箱、不能拾取，以及输入定身（{@code ControlExpertStun.isStunned}：不能使用物品、
 * 攻击、与方块或实体交互，不能发送武器或技能数据包，不能丢弃或投掷，本人客户端上移动、跳跃与背包按键全部失效）。服务端还会结束正在
 * 进行的物品使用与骑乘、关闭打开的容器，并让玩家原地停下（下落照常）。</p>
 *
 * <p><b>进行中</b>（每个服务端刻末）：碰撞箱与西红柿放大 (0.15, 0.25, 0.15) 后的箱体相交的存活参与者摔倒 3 秒
 * （{@link TomatoEffects#trip}），同一颗西红柿 3 秒内不会再次绊倒同一名玩家。</p>
 *
 * <p><b>结束。</b>到达结束刻时结束并显示动作栏提示；玩家死亡、任何身份分配、Wathe 重置、回合结束，以及玩家不再是 ACTIVE 回合中存活的
 * 特码头时静默结束。形态通过组件在重新登录后保留，并在加入时重新接管。</p>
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
        // A real death ends the form first; the hub's own AFTER listener then drops the tomato.
        // 真实死亡先结束形态；注册中心自己的 AFTER 监听随后掉落西红柿。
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
            case USE -> transform(player, shop, state, now);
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
        TomatoHeadComponent.KEY.get(player).setFormEndTick(endTick);
        RUNNING.put(player.getUuid(), new HashMap<>());
        player.calculateDimensions();
        // Stops the owner's client where it stands; gravity goes on. / 让本人客户端原地停下；重力照常。
        Vec3d velocity = player.getVelocity();
        player.setVelocity(0.0, Math.min(velocity.y, 0.0), 0.0);
        player.velocityModified = true;
    }

    /**
     * Server only: ends the form of {@code player}; nothing when none runs. {@code announce} adds the action-bar line
     * of a form that ran its time.
     * 仅服务端：结束 {@code player} 的形态；没有形态时什么也不做。{@code announce} 为到时结束的形态附加动作栏提示。
     */
    public static void end(ServerPlayerEntity player, boolean announce) {
        TomatoHeadComponent state = TomatoHeadComponent.KEY.get(player);
        RUNNING.remove(player.getUuid());
        if (state.formEndTick() == 0L) {
            return;
        }
        state.setFormEndTick(0L);
        player.calculateDimensions();
        if (announce) {
            player.sendMessage(Text.translatable(FORM_END_KEY).formatted(Formatting.YELLOW), true);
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

    private static void resume(ServerPlayerEntity player) {
        if (TomatoHeadComponent.KEY.get(player).formEndTick() != 0L) {
            RUNNING.putIfAbsent(player.getUuid(), new HashMap<>());
            player.calculateDimensions();
        }
    }
}
