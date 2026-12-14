package dev.caecorthus.sparkdlc.client.codex.roles;

import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * The local player's current role, read from the synced {@code GameWorldComponent}. A role locked with
 * {@code /wathe:forceRole} is not shown: Wathe never sends the lock list ({@code ScoreboardRoleSelectorComponent}) to
 * clients.
 * 本地玩家的当前身份，读取已同步的 {@code GameWorldComponent}。{@code /wathe:forceRole} 锁定的身份不显示：Wathe 从不把锁定名单
 * （{@code ScoreboardRoleSelectorComponent}）下发给客户端。
 */
public final class SelfStatus {

    public record Info(String roleName, String roleId) {
    }

    private SelfStatus() {
    }

    public static Info read() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            return new Info("", "");
        }
        Role role = GameWorldComponent.KEY.get(world).getRole(player);
        if (role == null) {
            return new Info("", "");
        }
        Identifier id = role.identifier();
        return new Info(nameOf(id), id.getPath());
    }

    private static String nameOf(Identifier id) {
        String nsKey = "announcement.role." + id.getNamespace() + "." + id.getPath();
        String translated = Text.translatable(nsKey).getString();
        if (!translated.equals(nsKey)) {
            return translated;
        }
        String key = "announcement.role." + id.getPath();
        translated = Text.translatable(key).getString();
        return translated.equals(key) ? id.getPath() : translated;
    }
}
