package dev.caecorthus.sparkdlc.client.role.killer.remilia;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.doctor4t.wathe.api.event.CanSeeBodyRole;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.client.WatheClient;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Client side of Remilia (2026-12-09): the owner-only conversion line, from one confirmed-server-gated HUD callback
 * (the Cat Necromancer pattern), and her 5-block sight of the Devil's Sister ({@link RemiliaSisterSight}, one Wathe
 * instinct listener). Her two abilities themselves (the corpse's death cause, the servant) are the server's; the
 * client sends nothing of its own. Her psycho skin is {@code client.role.killer.psychoskin.RolePsychoSkin} and adds
 * no listener. Role-owned; never the {@code gui.sparkdlc.skills} panel.
 * 蕾米莉亚（2026-12-09）的客户端部分：仅本人可见的转换行，使用一个仅在已确认服务器上生效的 HUD 回调（猫娘召唤师的写法）；以及她
 * 对恶魔之妹的 5 格视野（{@link RemiliaSisterSight}，一个 Wathe 本能监听器）。她的两项能力本身（尸体的死因、仆从）都由服务端处理；
 * 客户端不发送任何自有请求。她的狂暴皮肤在 {@code client.role.killer.psychoskin.RolePsychoSkin}，不新增监听器。属于职业自有功能，
 * 从不进入 {@code gui.sparkdlc.skills} 面板。
 */
public final class RemiliaClientModule {
    private static boolean initialized;

    private RemiliaClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                RemiliaConvertHud.render(context);
            }
        });
        RemiliaSisterSight.register();
        CanSeeBodyRole.EVENT.register(RemiliaClientModule::canInspectBody);
    }

    // Wathe's body label and the death trait line both ask this event. Match NoellesRoles' Coroner sanity check.
    // 尸体身份和死亡词条都由这个事件控制，理智判定沿用 NoellesRoles 验尸官的规则。
    private static boolean canInspectBody(Entity viewer) {
        if (!(viewer instanceof PlayerEntity player) || !SparkDlcServerConnection.isConfirmedServer()
                || !RemiliaRules.isRemilia(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return false;
        }
        return !PlayerMoodComponent.KEY.get(player).isLowerThanMid()
                || !WatheClient.isPlayerAliveAndInSurvival()
                || NoellesTaotieSeekerBridge.isSwallowed(player);
    }
}
