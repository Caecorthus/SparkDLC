package dev.caecorthus.sparkdlc.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEscape;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Sack Ghost's substitute death (替死), a death-saver in both damage modes: on the alive branch's
 * {@code changeGameMode(SPECTATOR)} call itself (no shift), {@code order = 1300}. Callbacks at one instruction run in
 * ascending order, so it runs after Tofana (one instruction earlier), the Last Escape trait (default order), the
 * Saint (1050), Schrödinger's Cat (1100), Hiro's feign (1200) and the Dancer's commit (1250), and after every
 * {@code @WrapMethod} pre-call, HEAD veto, {@code KillPlayer.BEFORE} listener and shield: protections are spent first,
 * the substitute death answers only a death that would really commit. Cancelling there skips the death mark, kill
 * reward, corpse, drops and {@code KillPlayer.AFTER}. A forced kill reaches this point too; the service refuses it.
 * Every victim who is no Sack Ghost returns at once. Server only.
 * 布袋鬼的替死，两种伤害模式下都是保命效果：位于存活分支的 {@code changeGameMode(SPECTATOR)} 调用本身（不偏移），
 * {@code order = 1300}。同一指令处的回调按 order 升序执行，因此它在托法娜（前一条指令）、绝境逃生词条（默认顺序）、圣徒（1050）、
 * 薛定谔之猫（1100）、希罗的假死（1200）与怜人的落定（1250）之后，也在所有 {@code @WrapMethod} 调用前逻辑、HEAD 否决、
 * {@code KillPlayer.BEFORE} 监听与护盾之后执行：先消耗保护，替死只对真正会落定的死亡作答。在此取消会跳过死亡标记、击杀奖励、尸体、
 * 掉落与 {@code KillPlayer.AFTER}。强制击杀同样会到达此处，由服务拒绝。不是布袋鬼的受害者立即返回。仅服务端。
 */
@Mixin(GameFunctions.class)
public abstract class GameFunctionsSackGhostEscapeMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayerEntity;changeGameMode(Lnet/minecraft/world/GameMode;)Z"
            ),
            cancellable = true,
            require = 1,
            allow = 1,
            order = 1300
    )
    private static void sparkdlc$substituteDeathAtCommit(
            ServerPlayerEntity victim,
            boolean spawnBody,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force,
            CallbackInfo ci
    ) {
        if (SackGhostEscape.onDeathCommit(victim, killer, deathReason, force)) {
            ci.cancel();
        }
    }
}
