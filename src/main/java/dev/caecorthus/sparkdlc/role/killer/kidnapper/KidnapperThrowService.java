package dev.caecorthus.sparkdlc.role.killer.kidnapper;

import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/** Server-authoritative validation and release impulse for corpse throws. / 尸体投掷的服务端权威校验与释放冲量。 */
public final class KidnapperThrowService {
    private KidnapperThrowService() {
    }

    public static void throwCarriedBody(ServerPlayerEntity player) {
        // The throw is a click (sneak + right-click); the key-bound drag and release stay free under the cuffs.
        // 投掷是一次点击（潜行 + 右键）；按键拖拽与放下在被铐时仍然可用。
        if (SparkTraitsApi.isKillerInteractionBlocked(player) || HandcuffsService.refusesHands(player)) {
            return;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        PlayerBodyEntity body = KidnapperCarryState.findCarriedBody(player);
        if (!KidnapperRules.isKidnapper(role)
                || !GameFunctions.isPlayerPlayingAndAlive(player)
                || !player.isSneaking()
                || body == null
                || body.isRemoved()
                || body.getVehicle() != player) {
            return;
        }

        Vec3d velocity = throwVelocity(player.getRotationVec(1.0F));
        KidnapperDragService.release(player);
        float throwYaw = player.getYaw();
        body.setYaw(throwYaw);
        body.setBodyYaw(throwYaw);
        body.setHeadYaw(throwYaw);
        body.prevYaw = throwYaw;
        body.prevBodyYaw = throwYaw;
        body.prevHeadYaw = throwYaw;
        body.setVelocity(velocity);
        body.velocityModified = true;
    }

    static Vec3d throwVelocity(Vec3d viewVector) {
        Vec3d scaled = viewVector.multiply(KidnapperRules.THROW_SPEED);
        return new Vec3d(
                scaled.x,
                Math.max(scaled.y, KidnapperRules.THROW_MIN_UPWARD_VELOCITY),
                scaled.z
        );
    }
}
