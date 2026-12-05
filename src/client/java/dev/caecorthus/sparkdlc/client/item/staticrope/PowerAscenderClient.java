package dev.caecorthus.sparkdlc.client.item.staticrope;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.compat.tacz.TaczLocalCrawl;
import dev.caecorthus.sparkdlc.entity.StaticRopeEntity;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeAscenderS2CPayload;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeReleaseC2SPayload;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeRules;
import dev.doctor4t.wathe.api.event.ShouldAllowSuppressedKey;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Client half of the power ascender (动力爬绳器). The server decides when the owner clips onto a static rope and when it
 * lets go, and tells only the owner ({@link StaticRopeAscenderS2CPayload}); while clipped, the owner's client steers
 * its own player before each player tick, like the Ninja grappling pull: jump climbs, sneak descends, neither hangs
 * still, and the player is pulled to its hanging spot beside the rope's axis. Client physics, so walls, floors and
 * ceilings stop the player and latency never overshoots. Letting go while jump is held gives a small boost up and
 * toward the core's anchor (not the look), to climb onto the ledge the rope hangs from. The client also lets go by
 * itself ({@link StaticRopeReleaseC2SPayload}): jump still held at the top pushes the player up and toward the anchor,
 * sneak still held at the bottom just lets go. While clipped, the
 * ascender shows a full cooldown overlay in the hotbar.
 * 动力爬绳器的客户端部分。服务端决定持有者何时扣上静力绳、何时松开，并只通知持有者（{@link StaticRopeAscenderS2CPayload}）；
 * 扣绳期间，持有者客户端在每次玩家 tick 之前驱动自己的玩家，与忍者钩爪拉拽相同：跳跃上升、潜行下降、都不按则悬停，
 * 并把玩家拉到绳轴旁的悬挂位置。使用客户端物理，因此墙、地面与天花板会挡住玩家，延迟也不会造成越位。按住跳跃时松开会获得一个
 * 向上并朝钢芯锚点方向（而非视线方向）的小助推，便于翻上绳索所挂的平台。客户端也会自行松开（{@link StaticRopeReleaseC2SPayload}）：爬到顶端仍按住跳跃时
 * 把玩家向上并朝钢芯锚点推离绳索，滑到底部仍按住潜行时直接松开。扣绳期间，快捷栏中的爬绳器显示满格的冷却遮罩。
 *
 * <p>Why setting the velocity at the start of the client tick is enough to hang still: vanilla
 * {@code LivingEntity#travel} first moves the player by its current velocity ({@code applyMovementInput}, which adds
 * the small air input and calls {@code move}) and only afterwards subtracts gravity and drag from the stored velocity,
 * for the next tick; this handler overwrites that stored velocity again before the next move, so gravity never
 * reaches a clipped player. A vanilla jump on the ground ({@code LivingEntity#tickMovement}, before {@code travel})
 * replaces the vertical speed with the jump speed for that tick, which points the same way as climbing.</p>
 * <p>为何在客户端 tick 开始时设置速度就足以悬停：原版 {@code LivingEntity#travel} 先按当前速度移动玩家
 * （{@code applyMovementInput}，加上很小的空中输入并调用 {@code move}），之后才从保存的速度中减去重力与阻力，留给下一刻；
 * 本处理器在下一次移动之前再次覆盖该速度，因此重力永远作用不到扣绳玩家。地面上的原版跳跃（{@code LivingEntity#tickMovement}，
 * 先于 {@code travel}）只会在该刻把竖直速度换成跳跃速度，方向与攀爬一致。</p>
 */
public final class PowerAscenderClient {
    /**
     * Length of the client-only cooldown written every tick while clipped, so the overlay stays full. Client only on
     * purpose: a server cooldown would refuse the right click that lets go.
     * 扣绳期间每刻写入的仅客户端冷却时长，使遮罩保持满格。有意只在客户端写入：服务端冷却会拒绝用于松开的右键。
     */
    private static final int CLIPPED_OVERLAY_TICKS = 100;
    private static int clippedRopeId = StaticRopeAscenderS2CPayload.NONE;
    private static boolean registered;

    private PowerAscenderClient() {
    }

    /**
     * Registers the receiver, the connection edges, the tick and the jump-key exemption. Called once from the client
     * entry point.
     * 注册接收器、连接节点、tick 与跳跃键豁免。由客户端入口调用一次。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(StaticRopeAscenderS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> onPayload(context.client(), payload)));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                clippedRopeId = StaticRopeAscenderS2CPayload.NONE);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                SparkDLCClient.runSessionCleanup(client, handler,
                        () -> clippedRopeId = StaticRopeAscenderS2CPayload.NONE));
        // Start of the client tick, so the velocity is in place before the player's own movement this tick.
        // 在客户端 tick 开始时执行，使速度在本刻玩家自身移动之前就位。
        ClientTickEvents.START_CLIENT_TICK.register(PowerAscenderClient::tick);
        // Wathe suppresses the jump key on maps that forbid jumping or while stamina is short; a clipped player climbs
        // with it, so it is let through while clipped. Wathe still cancels the vanilla jump itself on such maps.
        // Wathe 在禁跳地图上或体力不足时压制跳跃键；扣绳玩家用它攀爬，因此扣绳期间放行该键。在这类地图上 Wathe 仍会
        // 取消原版跳跃本身。
        ShouldAllowSuppressedKey.EVENT.register(keyBinding -> {
            MinecraftClient client = MinecraftClient.getInstance();
            return isClipped() && client.player != null && keyBinding == client.options.jumpKey;
        });
    }

    /** Whether the local player's power ascender is clipped onto a rope. / 本地玩家的动力爬绳器是否扣在绳索上。 */
    public static boolean isClipped() {
        return clippedRopeId != StaticRopeAscenderS2CPayload.NONE;
    }

    /**
     * Unclips locally and clears the overlay cooldown; the server's toggle cooldown, if any, arrives after the release.
     * 在本地解除扣绳并清除遮罩冷却；服务端的切换冷却（若有）在松开之后到达。
     */
    private static void reset(ClientPlayerEntity player) {
        clippedRopeId = StaticRopeAscenderS2CPayload.NONE;
        if (player != null) {
            player.getItemCooldownManager().remove(SparkDlcItems.powerAscender());
        }
    }

    /**
     * Client thread. A release while jump is held boosts the player up and toward the core's anchor; the jump key is
     * read before the state changes, while the key is still let through.
     * 客户端线程。按住跳跃时被松开，会把玩家向上并朝钢芯锚点方向助推；跳跃键在状态改变之前读取，此时该键仍被放行。
     */
    private static void onPayload(MinecraftClient client, StaticRopeAscenderS2CPayload payload) {
        boolean wasClipped = isClipped();
        int ropeId = payload.ropeEntityId();
        if (ropeId != StaticRopeAscenderS2CPayload.NONE) {
            clippedRopeId = ropeId;
            return;
        }
        ClientPlayerEntity player = client.player;
        boolean boost = wasClipped && player != null && isSteerable(player) && client.options.jumpKey.isPressed();
        StaticRopeEntity rope = boost && client.world != null
                && client.world.getEntityById(clippedRopeId) instanceof StaticRopeEntity clipped ? clipped : null;
        if (wasClipped) {
            reset(player);
        }
        if (boost) {
            push(player, rope, StaticRopeRules.RELEASE_JUMP_VELOCITY);
        }
    }

    /**
     * Steers a clipped player. A rope the world does not have (yet) leaves the player alone; the server lets go of a
     * player whose rope is gone.
     * 驱动扣绳玩家。世界中（尚）没有该绳索时不处理玩家；绳索消失后由服务端松开玩家。
     */
    private static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (!isClipped() || player == null || client.world == null || !isSteerable(player)) {
            return;
        }
        // No TACZ prone position on the rope (owner 2026-12-05): a crawl that was on when the player clipped on ends
        // here; a new one is refused at the key (TaczLocalPlayerCrawlMixin). Before the rope lookup, so it holds even
        // while the rope entity has not arrived. / 绳上不能使用 TACZ 的趴下（所有者 2026-12-05）：扣绳时已有的趴下在此结束，
        // 新的趴下在按键处被拒绝（TaczLocalPlayerCrawlMixin）。放在查找绳索之前，绳索实体尚未到达时同样生效。
        TaczLocalCrawl.stop(player);
        if (!(client.world.getEntityById(clippedRopeId) instanceof StaticRopeEntity rope) || !rope.isDeployed()) {
            return;
        }
        boolean jump = client.options.jumpKey.isPressed();
        boolean sneak = client.options.sneakKey.isPressed();
        if (StaticRopeRules.releasesAtTop(jump, player.getY(), rope.getY())) {
            letGo(player);
            push(player, rope, StaticRopeRules.TOP_RELEASE_UP_VELOCITY);
            return;
        }
        if (StaticRopeRules.releasesAtBottom(jump, sneak, player.isOnGround(), player.getY(), rope.getRopeBottomY())) {
            letGo(player);
            return;
        }
        player.getItemCooldownManager().set(SparkDlcItems.powerAscender(), CLIPPED_OVERLAY_TICKS);
        double[] pull = StaticRopeRules.axisPull(player.getX(), player.getZ(), rope.getX(), rope.getZ());
        double vertical = StaticRopeRules.verticalSpeed(jump, sneak, player.getY(), rope.getY());
        player.setVelocity(pull[0], vertical, pull[1]);
        player.fallDistance = 0.0F;
    }

    /**
     * Lets go on the client's own decision and tells the server, which answers with the release and the toggle
     * cooldown; the answer finds the client already unclipped, so it adds no second boost.
     * 由客户端自行决定松开并通知服务端；服务端回以松开消息与切换冷却，此时客户端已解除扣绳，不会再叠加一次助推。
     */
    private static void letGo(ClientPlayerEntity player) {
        reset(player);
        if (ClientPlayNetworking.canSend(StaticRopeReleaseC2SPayload.ID)) {
            ClientPlayNetworking.send(StaticRopeReleaseC2SPayload.INSTANCE);
        }
    }

    /**
     * Pushes a player that lets go up by {@code up} and toward the core's anchor, onto the ledge the rope hangs from,
     * whatever way the player looks; with no rope at hand, straight up.
     * 把松开的玩家向上推 {@code up}，并朝钢芯锚点（绳索所挂的平台）推出，与玩家视线方向无关；拿不到绳索时只向上推。
     */
    private static void push(ClientPlayerEntity player, StaticRopeEntity rope, double up) {
        double[] toLedge = rope == null ? new double[]{0.0, 0.0}
                : StaticRopeRules.ledgeDirection(rope.getRopeTop(), rope.getAnchor());
        player.setVelocity(toLedge[0] * StaticRopeRules.RELEASE_FORWARD_VELOCITY, up,
                toLedge[1] * StaticRopeRules.RELEASE_FORWARD_VELOCITY);
        player.fallDistance = 0.0F;
    }

    private static boolean isSteerable(ClientPlayerEntity player) {
        return player.isAlive() && !player.isSpectator();
    }
}
