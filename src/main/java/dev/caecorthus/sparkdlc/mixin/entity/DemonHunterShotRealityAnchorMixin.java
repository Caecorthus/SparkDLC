package dev.caecorthus.sparkdlc.mixin.entity;

import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import org.agmas.noellesroles.demonhunter.DemonHunterShootC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NoellesRoles Demon Hunter pistol shots destroy a placed reality anchor on their line (owner 2026-12-04), the same
 * rule as {@link GunShootPayloadRealityAnchorMixin} for Wathe's revolvers. Hooked at the receiver's
 * {@code recordItemUse} anchor, which only an accepted shot reaches (spectator, held-pistol, cooldown and bullet checks
 * passed), hit or miss, before any kill; it never cancels, so the shot resolves exactly as without an anchor. The line
 * runs from the shooter's eyes along the server rotation for the pistol's 5-block client pick range and ends at the
 * first block or at the entity the client targeted. NoellesRoles/Fabric members: class-level {@code remap = false}.
 * NoellesRoles 猎魔枪的射击会摧毁弹道上已放置的现实稳定锚（所有者 2026-12-04），规则与 Wathe 左轮的
 * {@link GunShootPayloadRealityAnchorMixin} 相同。挂在接收器的 {@code recordItemUse} 锚点：只有已接受的射击（通过旁观、手持
 * 猎魔枪、冷却与子弹检查）才会到达，无论命中与否，且位于任何击杀之前；从不取消，因此这一枪的结算与没有锚时完全相同。弹道
 * 从射手眼睛沿服务端朝向延伸猎魔枪 5 格的客户端选靶距离，在第一个方块或客户端选中的实体处结束。NoellesRoles/Fabric 成员：
 * 类级 {@code remap = false}。
 */
@Mixin(value = DemonHunterShootC2SPacket.Receiver.class, remap = false)
public abstract class DemonHunterShotRealityAnchorMixin {
    @Inject(method = "receive(Lorg/agmas/noellesroles/demonhunter/DemonHunterShootC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/record/GameRecordManager;recordItemUse(Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/nbt/NbtCompound;)V"),
            require = 1, allow = 1)
    private void sparkdlc$destroyRealityAnchor(DemonHunterShootC2SPacket payload, ServerPlayNetworking.Context context,
                                               CallbackInfo ci) {
        ServerPlayerEntity shooter = context.player();
        RealityAnchorHits.gunShot(shooter, shooter.getServerWorld().getEntityById(payload.target()),
                RealityAnchorHits.DEMON_HUNTER_RANGE);
    }
}
