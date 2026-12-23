package dev.caecorthus.sparkdlc.client.role.killer.hiro;

import dev.caecorthus.sparkdlc.client.hud.HiroHudRenderer;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnComponent;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.UseHiroSkillC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;

/**
 * 二阶堂希罗's client hub: registers the role-owned HUD renderer and requests 死亡回归 when
 * {@code PrimaryAbilityController} dispatches the shared ability key. The server owns every rule.
 * Later work (HUD rows, the witch-factor network colour, Rope presentation) registers here.
 * 二阶堂希罗的客户端注册中心：注册职业自有的 HUD 渲染器，在 {@code PrimaryAbilityController} 分发共享技能键时请求死亡回归。
 * 全部规则由服务端负责。后续工作（HUD 行、魔女因子网络颜色、绳索表现）在此注册。
 */
public final class HiroClientModule {
    private static boolean registered;

    private HiroClientModule() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Role-owned HUD from a HudRenderCallback, like the Specter and Dominator lines; never the witch skill panel.
        // 职业自有 HUD，与幽魂、支配者一样经 HudRenderCallback 绘制；绝不使用魔女技能面板。
        HudRenderCallback.EVENT.register((context, tickCounter) -> HiroHudRenderer.render(context));
    }

    public static void onAbilityKey(MinecraftClient client) {
        // 二阶堂希罗 死亡回归, real role only: an empty request. The server owns the full validation (mana,
        // window, gates); the synced cooldown only trims obviously dead presses, as for the Specter.
        // 二阶堂希罗的死亡回归，仅限真实职业：空请求。完整校验（魔力、窗口、门槛）在服务端；与幽魂一样，本地同步的冷却
        // 只用来过滤明显无效的按键。
        if (!HiroReturnComponent.KEY.get(client.player).isOnCooldown()
                && ClientPlayNetworking.canSend(UseHiroSkillC2SPacket.ID)) {
            ClientPlayNetworking.send(new UseHiroSkillC2SPacket());
        }
    }
}
