package dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.adapter;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.mermaid.MermaidPlayerComponent;

/**
 * Disguise parity surface of the Mermaid: good-role money and a native passive. MermaidPlayerComponent.serverTick
 * reads isRole, so the acting overlay drives the water effects and MaxAir; leaving the identity must drop them
 * immediately.
 * 美人鱼的伪装对等面：好人职业金币与原生被动。MermaidPlayerComponent.serverTick 读取 isRole，扮演覆盖层即可驱动水中
 * 效果与 MaxAir；离开该身份时必须立即清除。
 */
public final class MermaidDisguiseAdapter implements BlackRavenDisguiseAdapter {
    public static final Identifier ROLE_ID = Identifier.of("noellesroles", "mermaid");

    @Override
    public Identifier roleId() {
        return ROLE_ID;
    }

    /** The copied role has the shared good-role money (owner 2026-12-16). / 被扮演的职业使用好人职业金币（所有者 2026-12-16）。 */
    @Override
    public boolean moneyVisible() {
        return true;
    }

    @Override
    public DisguiseTaskReward taskReward() {
        return DisguiseTaskReward.ROLE_ECONOMY_GOOD_ROLE;
    }

    /** Resets the NoellesRoles Mermaid state on every exit reason. / 所有退出原因都重置 NoellesRoles 美人鱼状态。 */
    @Override
    public void onExit(ServerPlayerEntity player, DisguiseExitReason reason) {
        MermaidPlayerComponent.KEY.get(player).reset();
    }
}
