package dev.caecorthus.sparkdlc.client.lonewalker;

import dev.caecorthus.sparkdlc.role.neutral.lonewalker.OutlawGunItem;
import dev.doctor4t.wathe.item.DerringerItem;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The client half of {@link OutlawGunItem}: the recoil and the hand particle. The shot itself is resolved on the
 * server, so the client must never send a shoot payload of its own.
 * <p>
 * {@link OutlawGunItem} 的客户端那一半：后坐与手部粒子。射击本身由服务端解析，客户端不能自己发开枪包。
 */
public final class OutlawGunClient {

    private OutlawGunClient() {
    }

    public static void register() {
        OutlawGunItem.installClientFire(OutlawGunClient::fire);
    }

    private static void fire(PlayerEntity player) {
        // The server resolves the shot; the client only shows the recoil.
        // 射击由服务端解析；客户端只表现后坐。
        player.setPitch(player.getPitch() - 4.0F);
        DerringerItem.spawnHandParticle();
    }
}
