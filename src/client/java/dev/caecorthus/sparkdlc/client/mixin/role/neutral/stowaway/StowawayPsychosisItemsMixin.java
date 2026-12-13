package dev.caecorthus.sparkdlc.client.mixin.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawayCamouflageTextures;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A low-sanity viewer never sees a hallucinated item in a camouflaged Stowaway's hand (owner 2026-12-12). Wathe's
 * {@code clientTick} fills the viewer's {@code psychosisItems} (player UUID to the item shown in that player's main
 * hand) while the viewer's sanity is low; every reader (Wathe's held-item, arm-pose and gun-pose hooks, and this mod's
 * own gun arm poses) asks {@code containsKey} or null first and shows the real item otherwise. So at every RETURN of
 * {@code clientTick} (it has an early one) the entries of camouflaged Stowaways are dropped: they are added in this
 * same method only, so no frame ever draws one. Bare method name, {@code remap = false}: a Wathe class.
 * 低理智观察者永远不会在已变色偷渡客手中看到幻觉物品（所有者 2026-12-12）。观察者理智低时，Wathe 的 {@code clientTick} 填充其
 * {@code psychosisItems}（玩家 UUID 到该玩家主手显示的物品）；所有读取方（Wathe 的手持物、手臂姿势与持枪姿势钩子，以及本模组
 * 自己的持枪手臂姿势）都先检查 {@code containsKey} 或 null，否则显示真实物品。因此在 {@code clientTick} 的每个 RETURN 处（它有一个
 * 提前返回）删除已变色偷渡客的条目：条目只在这同一个方法中加入，所以任何一帧都不会画出它。裸方法名，{@code remap = false}：
 * Wathe 的类。
 */
@Mixin(value = PlayerMoodComponent.class, remap = false)
public abstract class StowawayPsychosisItemsMixin {
    @Shadow @Final private PlayerEntity player;

    @Inject(method = "clientTick", at = @At("RETURN"))
    private void sparkdlc$spareCamouflagedStowaways(CallbackInfo ci) {
        var items = ((PlayerMoodComponent) (Object) this).getPsychosisItems();
        if (items.isEmpty()) return;
        items.keySet().removeIf(uuid -> player.getWorld().getPlayerByUuid(uuid) instanceof AbstractClientPlayerEntity target
                && StowawayCamouflageTextures.disguised(target));
    }
}
