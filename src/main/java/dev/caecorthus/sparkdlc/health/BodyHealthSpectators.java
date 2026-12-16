package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionComponent;
import dev.caecorthus.sparkdlc.health.vitality.VitalityComponent;
import dev.caecorthus.sparkdlc.health.ward.WardComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.ladysnake.cca.api.v3.component.ComponentProvider;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Who besides its owner receives a player's {@link BodyHealthComponent}: a spectator of a running round (owner
 * 2026-12-03, "已出局的旁观者允许查看存活玩家的 HP"), that is a player in vanilla spectator mode who is not playing and
 * alive by Wathe ({@code GameFunctions.isPlayerPlayingAndAlive}): one eliminated this round, or one who has no role in
 * it. An active Wraith still plays (adventure mode) and is no spectator, so it never learns anyone's health; nor does a
 * player whose Last Stand is pending (spectator mode for its few seconds, then back in the round,
 * {@code SparkTraitsApi.isLastStandPending}), nor a member of a Rain-Prayer Village round, whose dead all come back
 * ({@code RainVillageRevivalService}), nor anyone outside a round. What reaches a spectator is the owner's own
 * sync packet, unchanged; the spectator HUD ({@code client.health.spectator}) draws it. The same rule gives a spectator
 * the fractures of {@link BodyConditionComponent} (everyone gets the bleeding tiers).
 * <p>The server sends only to a player who watched at the end of the last server tick and still watches
 * ({@link #receives}): a death whose victim the same tick turns into a Wraith (or brings back) never reaches them.
 * CCA sends the components of a player to whoever starts tracking them, asking {@link BodyHealthComponent#shouldSyncWith}
 * then; a player who BECOMES a spectator (a death, a Wraith's end, a join) is sent every other living participant's
 * pool and conditions once at the end of the tick that settles them ({@link #endTick}); after that, every change and
 * every newly tracked player reaches them as usual. Server only. Reads round state, changes nothing in it.
 * 除拥有者外还有谁会收到某玩家的 {@link BodyHealthComponent}：进行中对局的旁观者（所有者 2026-12-03，“已出局的旁观者允许查看存活
 * 玩家的 HP”），即处于原版旁观模式、且按 Wathe 判定并非参与且存活（{@code GameFunctions.isPlayerPlayingAndAlive}）的玩家：本局已
 * 出局者，或本局没有职业者。活动中的冤魂仍在游戏中（冒险模式），不是旁观者，因此不会得知任何人的血量；背水一战待决的玩家
 * （在其几秒内处于旁观模式，之后回到对局，{@code SparkTraitsApi.isLastStandPending}）、死后都会归来的祈雨村对局成员
 * （{@code RainVillageRevivalService}）与对局之外的任何人也不会。旁观者收到的就是
 * 拥有者自己的同步包，格式不变；由旁观者 HUD（{@code client.health.spectator}）绘制。同一规则也让旁观者收到
 * {@link BodyConditionComponent} 的骨折（出血等级所有人都会收到）。
 * <p>服务端只发给上一个服务端刻结束时已在观看、且此刻仍在观看的玩家（{@link #receives}）：同一刻内被转为冤魂（或被带回）的死者
 * 不会收到任何内容。玩家开始追踪某玩家时，CCA 会发送其组件并在那时询问 {@link BodyHealthComponent#shouldSyncWith}；“变成”旁观者
 * 的玩家（死亡、冤魂结束、加入）会在确定其身份的那一刻结束时收到其他每名存活参与者的血量池与伤病状态一次（{@link #endTick}）；
 * 此后每次变化与每个新追踪到的玩家都照常送达。仅服务端。只读取回合状态，不做任何修改。
 */
public final class BodyHealthSpectators {
    /** Players who watched at the end of the last server tick. / 上一个服务端刻结束时正在观看的玩家。 */
    private static final Set<UUID> WATCHING = new HashSet<>();
    private static boolean registered;

    private BodyHealthSpectators() {
    }

    /**
     * Registers the end-of-tick settling and catch-up ({@link #endTick}), and forgets every watcher when a server stops.
     * 注册刻末的确认与补发（{@link #endTick}），并在服务端停止时清空所有观看者。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(BodyHealthSpectators::endTick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> WATCHING.clear());
    }

    /**
     * Whether {@code viewer} may see other players' body health now, on either side: a spectator of a running round
     * who is not about to come back (a pending Last Stand, a member of a Rain-Prayer Village round; {@link #watches(boolean, boolean, boolean, boolean)}).
     * {@code viewer} 此刻能否查看其他玩家的部位血量（两端皆可调用）：进行中对局的旁观者，且不会即将归来
     * （背水一战待决、祈雨村对局的成员；{@link #watches(boolean, boolean, boolean, boolean)}）。
     */
    public static boolean watches(PlayerEntity viewer) {
        if (viewer == null || !viewer.isSpectator()) {
            return false;
        }
        boolean running = GameWorldComponent.KEY.get(viewer.getWorld()).isRunning();
        return watches(running, true, running && GameFunctions.isPlayerPlayingAndAlive(viewer),
                running && (SparkTraitsApi.isLastStandPending(viewer)
                        || RainVillageRoundComponent.KEY.get(viewer.getWorld()).isMember(viewer)));
    }

    /**
     * Pure form of {@link #watches(PlayerEntity)}: a round is running, the viewer is in spectator mode, is not playing
     * and alive in it, and is not about to come back.
     * {@link #watches(PlayerEntity)} 的纯函数形式：对局进行中，观看者处于旁观模式，并非该局中参与且存活的玩家，且不会即将
     * 回到对局。
     */
    public static boolean watches(boolean roundRunning, boolean spectatorMode, boolean playingAndAlive,
                                  boolean comingBack) {
        return roundRunning && spectatorMode && !playingAndAlive && !comingBack;
    }

    /**
     * Server: whether {@code recipient} is sent other players' body health and fractures: settled as a watcher at the
     * end of the last server tick ({@link #endTick}) and still watching ({@link #watches(PlayerEntity)}).
     * 服务端：{@code recipient} 是否会收到其他玩家的部位血量与骨折：已在上一个服务端刻结束时确认为观看者（{@link #endTick}），且此刻
     * 仍在观看（{@link #watches(PlayerEntity)}）。
     */
    public static boolean receives(ServerPlayerEntity recipient) {
        return WATCHING.contains(recipient.getUuid()) && watches(recipient);
    }

    /**
     * End of a server tick: the watchers are settled anew, then a player who watches now but did not at the end of the
     * last tick is sent the pool and conditions of every other player of their world who is playing and alive, once.
     * Everyone else is left to the components' own syncs.
     * 服务端刻结束时：重新确认观看者，然后向此刻在观看、上一刻结束时尚未观看的玩家，发送其所在世界中其他每名参与且存活的玩家的
     * 血量池与伤病状态一次。其余情况交给组件自身的同步。
     */
    private static void endTick(MinecraftServer server) {
        Set<UUID> now = new HashSet<>();
        List<ServerPlayerEntity> newcomers = new ArrayList<>();
        for (ServerWorld world : server.getWorlds()) {
            for (ServerPlayerEntity viewer : world.getPlayers()) {
                if (watches(viewer) && now.add(viewer.getUuid()) && !WATCHING.contains(viewer.getUuid())) {
                    newcomers.add(viewer);
                }
            }
        }
        WATCHING.clear();
        WATCHING.addAll(now);
        for (ServerPlayerEntity viewer : newcomers) {
            for (ServerPlayerEntity living : viewer.getServerWorld().getPlayers()) {
                if (living != viewer && GameFunctions.isPlayerPlayingAndAlive(living)) {
                    BodyHealthComponent.KEY.syncWith(viewer, (ComponentProvider) living);
                    // The fractures too, which only the owner and the spectators are sent.
                    // 骨折同样补发：只有拥有者与旁观者会收到。
                    BodyConditionComponent.KEY.syncWith(viewer, (ComponentProvider) living);
                    // And the ward in front of the pool, sent to the same recipients. / 以及挡在血量池之前的灵障，收件人相同。
                    WardComponent.KEY.syncWith(viewer, (ComponentProvider) living);
                    // And the life that stands in for the pool. / 以及代替血量池的单条生命。
                    VitalityComponent.KEY.syncWith(viewer, (ComponentProvider) living);
                }
            }
        }
    }
}
