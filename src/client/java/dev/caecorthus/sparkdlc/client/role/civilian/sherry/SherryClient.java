package dev.caecorthus.sparkdlc.client.role.civilian.sherry;

import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityHandler;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityRegistry;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.sherry.SherryRules;
import dev.caecorthus.sparkdlc.role.civilian.sherry.net.OpenSherryDeductionS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.sherry.net.RequestSherryDeductionC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.sherry.net.UseSherryMightyForceC2SPacket;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 橘雪莉's client hub (PR #206): the server's candidate packet opens the 推演 panel, the Role Skill 2 key sends the
 * empty 巨力魔法 request, the private outlines answer Wathe's instinct event and the corner HUD draws the two skill
 * rows. The shared ability key is dispatched by {@code SparkDLCClient} to {@link #onAbilityKey}. Everything here is
 * presentation or a request: the server owns every check. Never touches the {@code gui.sparkdlc.skills} panel.
 * 橘雪莉客户端注册中心（PR #206）：服务端的候选数据包打开推演面板，职业技能 2 键发送空的巨力魔法请求，私有描边应答 Wathe
 * 的本能事件，右下角 HUD 绘制两条技能行。共享技能键由 {@code SparkDLCClient} 分发到 {@link #onAbilityKey}。这里只有展示
 * 与请求：所有校验都在服务端。从不触及 {@code gui.sparkdlc.skills} 面板。
 */
public final class SherryClient {
    private static boolean registered;

    private SherryClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(OpenSherryDeductionS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> {
                    MinecraftClient client = context.client();
                    if (mayOpenPanel(client)) {
                        client.setScreen(new SherryDeductionScreen(
                                payload.targets(), payload.names(), payload.price()));
                    }
                }));
        SecondaryAbilityRegistry.register(SherryRules.ROLE_ID, new SecondaryAbilityHandler() {
            @Override
            public void onPressed(MinecraftClient client) {
                if (client.player == null
                        || client.currentScreen != null
                        || !ClientPlayNetworking.canSend(UseSherryMightyForceC2SPacket.ID)) {
                    return;
                }
                ClientPlayNetworking.send(new UseSherryMightyForceC2SPacket());
            }
        });
        SherryInstinctHooks.register();
        SherryHud.register();
    }

    /**
     * Shared ability key press, dispatched by {@code SparkDLCClient} for the exact raw role only: the empty 推演
     * request. Opening is free; the server checks the corpse, cooldown and coins and answers with the candidates.
     * 共享技能键按下，由 {@code SparkDLCClient} 仅按真实职业分发：空的推演请求。打开面板不收费；服务端检查尸体、冷却与金币后
     * 以候选名单应答。
     */
    public static void onAbilityKey(MinecraftClient client) {
        if (client.player == null || !ClientPlayNetworking.canSend(RequestSherryDeductionC2SPacket.ID)) {
            return;
        }
        ClientPlayNetworking.send(new RequestSherryDeductionC2SPacket());
    }

    /**
     * The local player is 橘雪莉 (raw synced role, never an acting overlay) on a confirmed SparkDLC server in an
     * ACTIVE round, playing and alive, not an alive spectator (Rift occupant), not creative and not Taotie-swallowed:
     * the client-visible part of the server's {@code SherryDeductionService.mayUse}. Role check first, so every other
     * client leaves at once.
     * 本地玩家在已确认的 SparkDLC 服务器上是橘雪莉（真实同步身份，绝非扮演覆盖层），回合为 ACTIVE、在局存活，不是存活
     * 旁观者（裂隙门内）、创造模式或被饕餮吞下：即服务端 {@code SherryDeductionService.mayUse} 中客户端可见的部分。
     * 先查职业，其他客户端立即返回。
     */
    public static boolean isActiveSherry(@Nullable PlayerEntity player) {
        return player != null
                && SherryRules.isSherry(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))
                && isActiveParticipant(player);
    }

    /**
     * {@link #isActiveSherry} without the role: the viewer gate of the Detective Badge's outlines. The badge is an item
     * and works for whoever handed it over (owner 2026-12-01), so its gold outline and the reveal of a dead holder's
     * killer are drawn for any such viewer, from that viewer's own owner-synced component.
     * 不含职业的 {@link #isActiveSherry}：侦探徽章描边的观察者门槛。徽章是物品，谁赠出谁生效（所有者 2026-12-01），因此它的
     * 金色描边与对杀死持有者的凶手的揭示会为任何这样的观察者绘制，数据来自该观察者自己、仅同步给本人的组件。
     */
    public static boolean isActiveParticipant(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return SparkDlcServerConnection.isConfirmedServer()
                && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player)
                && !NoellesTaotieSeekerBridge.isSwallowed(player);
    }

    /**
     * The candidate packet opens its panel only for an active local 橘雪莉 and never over a screen that is already
     * open (chat, the inventory, another role's menu).
     * 候选数据包只为活动中的本地橘雪莉打开面板，且绝不覆盖已经打开的界面（聊天、背包、其他职业的菜单）。
     */
    private static boolean mayOpenPanel(MinecraftClient client) {
        return client.currentScreen == null && isActiveSherry(client.player);
    }
}
