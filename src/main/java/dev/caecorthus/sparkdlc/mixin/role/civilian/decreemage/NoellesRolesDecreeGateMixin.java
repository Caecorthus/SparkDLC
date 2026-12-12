package dev.caecorthus.sparkdlc.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.packet.AbilityC2SPacket;
import org.agmas.noellesroles.packet.MorphC2SPacket;
import org.agmas.noellesroles.packet.MorphCorpseToggleC2SPacket;
import org.agmas.noellesroles.packet.SwapperC2SPacket;
import org.agmas.noellesroles.recaller.RecallerPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Decree Mage's 禁止传送 and 禁止变身 on the four NoellesRoles packet receivers that teleport or morph: each is
 * turned away at HEAD, before NoellesRoles takes coins or starts a cooldown, the way
 * {@code UndercoverSwapImmunityMixin} turns a swap away. The receivers are javac-numbered lambdas of
 * {@code registerPackets}, pinned by name and descriptor to the NoellesRoles jar in {@code libs/}
 * ({@code gradle/verify/upstream-selectors.gradle} checks them); {@code require = 1} fails loading on a stale number
 * instead of silently losing the decree. Default priority 1000, so these run with the other HEAD guards and before the
 * Rift occupant crush (1100): a swap a decree forbids never crushes the Swapper. Each handler reads the role only to
 * know that the packet is that role's own skill (the ability and morph packets are shared by several roles); whom a
 * decree binds is decided by position alone.
 * 律令法师的“禁止传送”与“禁止变身”作用于 NoellesRoles 四个会传送或变形的数据包接收器：都在 HEAD 被拦下，早于 NoellesRoles 扣金币或
 * 开始冷却，做法与 {@code UndercoverSwapImmunityMixin} 拦下交换相同。这些接收器是 {@code registerPackets} 中由 javac 编号的
 * lambda，按名称与描述符固定到 {@code libs/} 中的 NoellesRoles jar（由 {@code gradle/verify/upstream-selectors.gradle} 校验）；
 * {@code require = 1} 让过期编号在加载时报错，而不是悄悄失去律令。默认优先级 1000，因此与其他 HEAD 守卫一同执行，并先于门内玩家夹死
 * 逻辑（1100）：被律令禁止的交换不会夹死交换者。各处理函数读取职业只是为了确认该数据包是该职业自己的技能（技能包与变形包由多个职业
 * 共用）；律令约束谁只由位置决定。
 */
@Mixin(value = Noellesroles.class, remap = false)
public abstract class NoellesRolesDecreeGateMixin {
    /**
     * 禁止传送, the Swapper: the whole swap is cancelled when the Swapper or either target is bound; nobody moves and
     * no cooldown starts. / “禁止传送”之于交换者：交换者或任一目标受约束时整次交换取消；无人移动，也不进入冷却。
     */
    @Inject(
            method = "lambda$registerPackets$4(Lorg/agmas/noellesroles/packet/SwapperC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            remap = false
    )
    private static void sparkdlc$decreeForbidsSwap(SwapperC2SPacket payload, ServerPlayNetworking.Context context,
                                                   CallbackInfo ci) {
        ServerPlayerEntity swapper = context.player();
        ServerWorld world = swapper.getServerWorld();
        if (!GameWorldComponent.KEY.get(world).isRole(swapper, Noellesroles.SWAPPER)
                || !GameFunctions.isPlayerPlayingAndAlive(swapper)
                || payload.player() == null || payload.player2() == null) {
            return;
        }
        if (DecreeEntryGates.refuseTeleport(swapper, world.getPlayerByUuid(payload.player()),
                world.getPlayerByUuid(payload.player2()))) {
            ci.cancel();
        }
    }

    /**
     * 禁止传送, the Recaller: only the press that would teleport is refused (a position is recorded), before the coins
     * are taken; recording a position stays allowed. The mark is kept, so the Recaller can return once out of the
     * domain. / “禁止传送”之于回溯者：只拒绝会传送的那次按键（已记录位置），早于扣金币；记录位置仍然允许。标记保留，离开领域后仍可
     * 返回。
     */
    @Inject(
            method = "lambda$registerPackets$5(Lorg/agmas/noellesroles/packet/AbilityC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            remap = false
    )
    private static void sparkdlc$decreeForbidsRecall(AbilityC2SPacket payload, ServerPlayNetworking.Context context,
                                                     CallbackInfo ci) {
        ServerPlayerEntity recaller = context.player();
        if (!GameWorldComponent.KEY.get(recaller.getServerWorld()).isRole(recaller, Noellesroles.RECALLER)
                || !GameFunctions.isPlayerPlayingAndAlive(recaller)
                || AbilityPlayerComponent.KEY.get(recaller).cooldown > 0
                || !RecallerPlayerComponent.KEY.get(recaller).placed) {
            return;
        }
        if (DecreeEntryGates.refuseTeleport(recaller)) {
            ci.cancel();
        }
    }

    /**
     * 禁止变身, the Morphling: this packet can only start a morph (NoellesRoles ignores it while one runs, and a morph
     * ends by itself), so a bound Morphling's request is dropped before the morph and its cooldown. The Voodoo sends
     * the same packet to pick a target and is not touched.
     * “禁止变身”之于变形者：该数据包只能开始一次变形（变形进行中 NoellesRoles 会忽略它，变形自行结束），因此受约束的变形者的请求在变形
     * 与冷却之前被丢弃。巫毒师用同一数据包选择目标，不受影响。
     */
    @Inject(
            method = "lambda$registerPackets$0(Lorg/agmas/noellesroles/packet/MorphC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            remap = false
    )
    private static void sparkdlc$decreeForbidsMorph(MorphC2SPacket payload, ServerPlayNetworking.Context context,
                                                    CallbackInfo ci) {
        ServerPlayerEntity morphling = context.player();
        if (payload.player() == null
                || !GameWorldComponent.KEY.get(morphling.getServerWorld()).isRole(morphling, Noellesroles.MORPHLING)
                || !GameFunctions.isPlayerPlayingAndAlive(morphling)) {
            return;
        }
        if (DecreeEntryGates.refuseMorph(morphling)) {
            ci.cancel();
        }
    }

    /** The corpse toggle is a separate packet. Always let a player exit. / 尸体伪装使用独立数据包，始终允许退出。 */
    @Inject(
            method = "lambda$registerPackets$1(Lorg/agmas/noellesroles/packet/MorphCorpseToggleC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private static void sparkdlc$decreeForbidsCorpseMorph(MorphCorpseToggleC2SPacket payload,
                                                          ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayerEntity player = context.player();
        if (GameWorldComponent.KEY.get(player.getServerWorld()).isRole(player, Noellesroles.MORPHLING)
                && GameFunctions.isPlayerPlayingAndAlive(player) && !MorphlingPlayerComponent.KEY.get(player).corpseMode
                && DecreeEntryGates.refuseMorph(player)) {
            ci.cancel();
        }
    }
}
