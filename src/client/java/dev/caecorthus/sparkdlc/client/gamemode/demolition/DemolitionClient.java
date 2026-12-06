package dev.caecorthus.sparkdlc.client.gamemode.demolition;

import dev.caecorthus.sparkdlc.client.compat.tacz.TaczSharedKeys;
import dev.caecorthus.sparkdlc.entity.PlantedBombEntity;
import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionRules;
import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionService;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightService;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.api.event.ShouldAllowSuppressedKey;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Client half of the demolition mode (owner 2026-12-06). The planted bomb's renderer is registered with the other
 * entity renderers in {@code SparkDLCClient}, and everything else of the mode reaches the client through synced
 * components; what is left are two inputs and one view:
 *
 * <ul>
 * <li><b>The drop key on the held bomb.</b> Wathe suppresses the drop key of a living player while the train HUD is
 * on and asks {@code ShouldAllowSuppressedKey} first; the listener lets the key through for a player whose selected
 * stack is the bomb ({@link DemolitionService#mayDropSelectedBomb}), with no screen open: inside an inventory screen
 * the key would throw the hovered slot, which Wathe refuses on the server only. The vanilla key handler then predicts
 * the drop and sends the vanilla player action, which the server half performs
 * ({@code mixin.gamemode.demolition.ServerPlayNetworkHandlerBombDropMixin}). The same seam as the Saint's gun drop
 * ({@code SaintGunDropClient}). Any listener answering true allows a key, so the registration order does not
 * matter.</li>
 * <li><b>Defusing with TACZ's interact key.</b> A defusal is the use button held on the planted bomb: vanilla sends
 * one entity interaction every 4 ticks and the server counts them ({@link DemolitionService#defuseClick}); bare
 * handed that is all there is to it. With one of its guns in the main hand TACZ Refabricated swallows the vanilla use
 * key (it aims instead), and its interact key (O by default) is the gun-in-hand way to use things. TACZ's own
 * handling of that key runs the vanilla use once per press, and for an entity only when its config whitelist names
 * the entity, so by itself it neither reaches the bomb nor repeats for the length of a defusal. Hence the repeat
 * here (owner 2026-12-06): while the interact key is held on the planted bomb, a client tick sends the same vanilla
 * interaction in the vanilla rhythm ({@code ClientPlayerInteractionManager.interactEntity}), at once on the first
 * tick and then every {@value #DEFUSE_CLICK_INTERVAL}th. No gun is asked for, the key works bare handed too;
 * without TACZ the key does not exist and the tick does nothing. A click sent twice (the bomb on TACZ's whitelist)
 * only keeps the same defusal going.</li>
 * <li><b>The fallen see only their team.</b> Who died in a demolition round and watches it
 * ({@link DemolitionService#watchesOnlyTeam}) gets no outline for anybody but the living of the own team (owner
 * 2026-12-06): a {@code GetInstinctHighlight} listener answers "skip" above every other answer for each other target,
 * and says nothing for a teammate, whom {@code TeamFightClient} outlines in the teammate green. The forced view on a
 * teammate itself is the server's ({@code DemolitionService.tickSpectators}) and vanilla's camera packet.</li>
 * </ul>
 *
 * <p>No payload of the mod is involved in either. Client thread.</p>
 *
 * 爆破模式的客户端部分（所有者 2026-12-06）。已安放炸弹的渲染器与其他实体渲染器一起在 {@code SparkDLCClient} 中注册，模式的其余
 * 内容通过同步组件到达客户端；剩下的是两处输入与一处视野：
 *
 * <ul>
 * <li><b>对手持炸弹的丢弃键。</b>列车 HUD 开启时 Wathe 会压制存活玩家的丢弃键，但会先询问 {@code ShouldAllowSuppressedKey}；
 * 监听器在没有打开任何界面时，为选中物品堆是炸弹的玩家放行该键（{@link DemolitionService#mayDropSelectedBomb}）：在物品栏界面里
 * 该键会丢出鼠标悬停的栏位，而 Wathe 只在服务端拒绝它。随后原版按键处理预测丢弃并发送原版的玩家动作，由服务端部分执行
 * （{@code mixin.gamemode.demolition.ServerPlayNetworkHandlerBombDropMixin}）。与圣徒丢枪（{@code SaintGunDropClient}）是同一处
 * 接缝。任一监听器返回 true 即放行按键，因此注册顺序无关紧要。</li>
 * <li><b>用 TACZ 的交互键拆除。</b>拆除就是对已安放的炸弹按住使用键：原版每 4 刻发送一次实体交互，由服务端计数
 * （{@link DemolitionService#defuseClick}）；空手时仅此而已。主手持有 TACZ Refabricated 的枪械时，它会吞掉原版使用键（改为
 * 瞄准），而它的交互键（默认 O）才是持枪时使用物体的方式。TACZ 自己对该键的处理每次按下只执行一次原版使用，并且对实体只在其配置
 * 白名单点名该实体时才执行，因此单靠它既够不到炸弹，也无法在整段拆除时间内重复。所以由这里来重复（所有者 2026-12-06）：对着已安放
 * 的炸弹按住交互键期间，客户端刻按原版节奏发送同一个原版交互（{@code ClientPlayerInteractionManager.interactEntity}），第一刻立即
 * 发送，此后每 {@value #DEFUSE_CLICK_INTERVAL} 刻一次。不要求持枪，空手按该键同样有效；没有 TACZ 时该键不存在，客户端刻什么都
 * 不做。重复发送的点击（炸弹在 TACZ 的白名单里）只是延续同一次拆除。</li>
 * <li><b>阵亡者只看到己方。</b>在爆破对局中死亡并观战的人（{@link DemolitionService#watchesOnlyTeam}）除己方存活的队友外，不会
 * 看到任何人的轮廓（所有者 2026-12-06）：一个 {@code GetInstinctHighlight} 监听器对其他每个目标以高于一切回答的优先级回答“跳过”，
 * 对队友则不作答，由 {@code TeamFightClient} 以队友绿色勾勒。固定在队友身上的视角本身由服务端
 * （{@code DemolitionService.tickSpectators}）与原版的视角数据包完成。</li>
 * </ul>
 *
 * <p>两者都不涉及本模组的任何负载。客户端线程。</p>
 */
public final class DemolitionClient {
    /** The rhythm of a held vanilla use key ({@code MinecraftClient.itemUseCooldown}). / 按住原版使用键时的节奏。 */
    private static final int DEFUSE_CLICK_INTERVAL = 4;

    // Ticks since the last click sent here; 0 = send on this tick. Reset whenever the conditions stop holding.
    // 距这里上一次发送点击的刻数；0 = 本刻发送。条件不再成立时即重置。
    private static int defuseClickTicks;

    // "Skip" above every other answer. Shared: the listener runs several times per visible entity per frame.
    // 高于其他一切回答的“跳过”。共用同一个实例：监听器每帧对每个可见实体运行数次。
    private static final GetInstinctHighlight.HighlightResult HIDDEN =
            new GetInstinctHighlight.HighlightResult(-1, false, DemolitionRules.SPECTATOR_HIDE_PRIORITY);

    private DemolitionClient() {
    }

    /**
     * The drop key listener, the client tick and the instinct listener; called once from {@code SparkDLCClient}.
     * 注册丢弃键监听器、客户端刻与本能监听器；由 {@code SparkDLCClient} 调用一次。
     */
    public static void register() {
        ShouldAllowSuppressedKey.EVENT.register(keyBinding -> {
            MinecraftClient client = MinecraftClient.getInstance();
            return SparkDlcServerConnection.isConfirmedServer()
                    && client.player != null
                    && keyBinding == client.options.dropKey
                    && client.currentScreen == null
                    && DemolitionService.mayDropSelectedBomb(client.player);
        });
        ClientTickEvents.END_CLIENT_TICK.register(DemolitionClient::tickInteractKeyDefusal);
        GetInstinctHighlight.EVENT.register(target -> {
            PlayerEntity viewer = MinecraftClient.getInstance().player;
            return viewer != null && DemolitionService.watchesOnlyTeam(viewer)
                    && !TeamFightService.watchesTeammate(viewer, target) ? HIDDEN : null;
        });
    }

    private static void tickInteractKeyDefusal(MinecraftClient client) {
        PlantedBombEntity bomb = bombUnderHeldInteractKey(client);
        if (bomb == null) {
            defuseClickTicks = 0;
            return;
        }
        if (defuseClickTicks == 0) {
            // The vanilla interaction: PlayerInteractEntityC2SPacket.interact, then the entity's client-side interact.
            // 原版交互：发送 PlayerInteractEntityC2SPacket.interact，随后执行实体的客户端 interact。
            client.interactionManager.interactEntity(client.player, bomb, Hand.MAIN_HAND);
        }
        defuseClickTicks = (defuseClickTicks + 1) % DEFUSE_CLICK_INTERVAL;
    }

    /**
     * The planted bomb under the crosshair while the local player, alive and with no screen open, holds TACZ's
     * interact key; null in every other case. The key is asked last: it is the only question that costs a search.
     * 本地玩家存活、未打开任何界面并按住 TACZ 的交互键时，返回准星下已安放的炸弹；其余情况一律为 null。按键放在最后询问：只有它
     * 可能需要一次查找。
     */
    private static @Nullable PlantedBombEntity bombUnderHeldInteractKey(MinecraftClient client) {
        if (!SparkDlcServerConnection.isConfirmedServer()
                || client.player == null
                || client.interactionManager == null
                || client.player.isSpectator()
                || client.currentScreen != null
                || !(client.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof PlantedBombEntity bomb)) {
            return null;
        }
        return TaczSharedKeys.interactKeyHeld() ? bomb : null;
    }
}
