package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeCastC2SPayload;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeImpactS2CPayload;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageComponent;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules;
import dev.caecorthus.sparkdlc.role.killer.phantom.PhantomInvisibilityRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

/**
 * Client side of the Decree Mage (2026-12-09). For the mage: the shared ability key, dispatched here by
 * {@code SparkDLCClient}, opens the word list ({@link DecreeScreen}), and the owner-only corner line shows the
 * cooldown ({@link DecreeMageHud}). For everyone a domain reaches: the top-centre banners ({@link DecreeBannerHud}),
 * the moment of the cast ({@link DecreeImpactFx}, the receiver of {@code sparkdlc:decree_impact}) and the outlines
 * ({@link DecreeOutline}, behind its mixin and the invisible Phantom's reveal hook). Server authority: the client only
 * sends {@code sparkdlc:decree_cast} with a decree's id and reads the synced components for display.
 * 律令法师（2026-12-09）的客户端部分。对法师：由 {@code SparkDLCClient} 分发到这里的共享技能键打开词库（{@link DecreeScreen}），仅本人
 * 可见的角落行显示冷却（{@link DecreeMageHud}）。对领域覆盖到的每个人：顶部正中的横幅（{@link DecreeBannerHud}）、施放的瞬间
 * （{@link DecreeImpactFx}，{@code sparkdlc:decree_impact} 的接收器）与描边（{@link DecreeOutline}，位于其 mixin 与隐身幽灵的揭示钩子
 * 之后）。服务端权威：客户端只发送带律令 id 的 {@code sparkdlc:decree_cast}，并读取同步的组件用于展示。
 */
public final class DecreeMageClientModule {
    private static boolean initialized;

    private DecreeMageClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            // The wash follows a packet only a SparkDLC server sends, and shows with F1 too.
            // 曝光只跟随 SparkDLC 服务器才会发送的数据包，按 F1 时同样显示。
            DecreeImpactFx.renderFlash(context);
            if (SparkDlcServerConnection.isConfirmedServer()) {
                DecreeBannerHud.render(context, tickCounter.getTickDelta(false));
                DecreeMageHud.render(context);
            }
        });
        // Play payload handlers already run on the client thread. / 播放阶段的数据包处理器已在客户端线程运行。
        ClientPlayNetworking.registerGlobalReceiver(DecreeImpactS2CPayload.ID,
                (payload, context) -> DecreeImpactFx.accept(context.client(), payload));
        ClientTickEvents.END_CLIENT_TICK.register(DecreeBannerHud::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            DecreeBannerHud.clear();
            DecreeImpactFx.clear();
        });
        DecreeImpactFx.initialize();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> DecreeImpactFx.destroy());
        // 禁止隐身 shows an invisible Phantom like any other invisible player. The Phantom's rule is common code and
        // cannot know the local viewer, so the client hands it the answer.
        // “禁止隐身”让隐身幽灵与其他隐身玩家一样显形。幽灵的规则是通用代码，无法知道本地观察者，因此由客户端把答案交给它。
        PhantomInvisibilityRules.registerReveal(DecreeOutline::revealsInvisible);
    }

    /**
     * Called by the shared ability-key dispatcher in {@code SparkDLCClient} when the local player's real role is the
     * Decree Mage. Opens the word list and sends nothing; while the decree cools down it says how long is left on the
     * action bar instead, in the words the server uses for a refused cast.
     * 当本地玩家的真实职业为律令法师时，由 {@code SparkDLCClient} 的共享技能键分发调用。打开词库，不发送任何东西；律令冷却期间改为在
     * 动作栏提示剩余时间，措辞与服务端拒绝施放时相同。
     */
    public static void onAbilityKey(MinecraftClient client) {
        if (client == null) {
            return;
        }
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        if (!DecreeScreenRules.mayOpen(DecreeMageRules.isDecreeMage(game.getRole(player)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !GameFunctions.isPlayerSpectatingOrCreative(player),
                client.currentScreen != null, ClientPlayNetworking.canSend(DecreeCastC2SPayload.ID))) {
            return;
        }
        int cooldown = DecreeMageComponent.KEY.get(player).cooldownRemaining(client.world.getTime());
        if (cooldown > 0) {
            player.sendMessage(Text.translatable(DecreeScreenRules.COOLDOWN_KEY, TickTime.ceilSeconds(cooldown))
                    .formatted(Formatting.RED), true);
            return;
        }
        client.setScreen(new DecreeScreen());
    }

    /** A living, playing Decree Mage (real role) of an ACTIVE round. / ACTIVE 对局中存活且参与的律令法师（真实职业）。 */
    static boolean isLivingMage(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && DecreeMageRules.isDecreeMage(game.getRole(player))
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player);
    }

    /**
     * Whether the list may confirm anything right now, as far as this client can tell: a living mage, off cooldown,
     * with role skills not blocked (which a 禁止释放技能 domain around the mage does).
     * 就本客户端所知，词库此刻能否确认：存活的法师、不在冷却中、且职业技能未被封锁（法师身处“禁止释放技能”领域时即被封锁）。
     */
    static boolean mayCast(@Nullable PlayerEntity player) {
        return isLivingMage(player)
                && DecreeMageComponent.KEY.get(player).cooldownRemaining(player.getWorld().getTime()) <= 0
                && !SparkTraitsApi.isRoleSkillBlocked(player);
    }
}
