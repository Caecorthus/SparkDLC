package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.client.render.entity.EmfVanillaModel;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Client half of the Handcuffs (手铐, owner 2026-12-16): the wearer's hand lock, the arms tied behind the back, the
 * worn cuffs and the lock-picking screen. Reads only the synced {@code sparkdlc:handcuffed} state, never a role.
 * 手铐（所有者 2026-12-16）的客户端部分：佩戴者的双手锁、反绑在背后的双臂、戴着的手铐以及开锁界面。只读取同步的
 * {@code sparkdlc:handcuffed} 状态，从不读取职业。
 */
public final class HandcuffsClient {
    private HandcuffsClient() {
    }

    public static void register() {
        HandcuffLockpickClient.register();
        HandcuffsInputClient.register();
        // The worn model is no item's model, so the item atlas would not bake it. / 佩戴模型不是任何物品的模型，物品图集不会自行烘焙它。
        ModelLoadingPlugin.register(context -> context.addModels(HandcuffsWornFeature.MODEL_ID));
        // Fired once per player renderer (default and slim), so a Morphling skin swap keeps the cuffs.
        // 每个玩家渲染器（默认与纤细）各触发一次，因此化形者切换皮肤后手铐仍在。
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer playerRenderer) {
                helper.register(new HandcuffsWornFeature(playerRenderer));
            }
        });
        // Entity Model Features draws a cuffed player with the vanilla model and pose: an animation pack would
        // otherwise swing the arms again and leave the cuffs, which hang from the body, behind an empty back.
        // Entity Model Features 以原版模型与姿势绘制被铐玩家：否则动画包会让手臂重新摆动，而挂在身体上的手铐留在空荡荡的背后。
        EmfVanillaModel.when(entity -> entity instanceof PlayerEntity player && Handcuffs.isCuffed(player));
    }
}
