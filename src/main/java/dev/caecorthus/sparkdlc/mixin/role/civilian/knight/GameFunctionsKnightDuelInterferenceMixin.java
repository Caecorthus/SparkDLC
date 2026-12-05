package dev.caecorthus.sparkdlc.mixin.role.civilian.knight;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelInterference;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Knight duel's interference on Wathe's five-argument {@code killPlayer}. Every classic attack (gun, knife, bat,
 * cross sword, role abilities) funnels through it. At HEAD (default priority 1000, its config entry after the faction
 * veto's and the Jester's fake corpse's) the stolen-target snapshot for the TAIL is taken from the death's cause
 * ({@code KnightDuelInterference.atKill}), then the interference's classic hook asks its rule
 * ({@code KnightDuelInterference.answer}, a protection that never voids) through the classic adapter, which punishes a
 * third-party attacker even when the duelist's own traits or shields then cancel the kill; the victim's kill is never
 * cancelled here. At TAIL the Knight follows a target that really died ({@code KnightDuelInterference.afterKill}).
 * Wathe 五参 {@code killPlayer} 上的骑士决斗干扰。原模式的每次攻击（枪、刀、球棒、十字剑、职业技能）都经过它。在 HEAD（默认优先级
 * 1000，配置条目在阵营否决与小丑假尸体之后），先按死亡的死因为 TAIL 记下“目标被抢”的快照（{@code KnightDuelInterference.atKill}），
 * 再由干扰在原模式下的钩子经原模式适配器询问其规则（{@code KnightDuelInterference.answer}，从不判无效的保护），在决斗者自身词条或
 * 护盾随后取消击杀时仍处死第三人；这里绝不取消受害者的击杀。在 TAIL，目标确实死亡时骑士随之死亡
 * （{@code KnightDuelInterference.afterKill}）。
 */
@Mixin(GameFunctions.class)
public abstract class GameFunctionsKnightDuelInterferenceMixin {
    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("HEAD"), require = 1, allow = 1
    )
    private static void sparkdlc$punishDuelInterference(ServerPlayerEntity victim, boolean spawnBody,
            @Nullable ServerPlayerEntity killer, Identifier deathReason, boolean force, CallbackInfo ci,
            @Share("knightInterference") LocalRef<ServerPlayerEntity> knight) {
        knight.set(KnightDuelInterference.atKill(victim, killer, deathReason));
        ClassicProtection.cancels(KnightDuelInterference.PROTECTION, victim, killer, deathReason);
    }

    @Inject(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At("TAIL"), require = 1, allow = 1
    )
    private static void sparkdlc$settleDuelInterference(ServerPlayerEntity victim, boolean spawnBody,
            @Nullable ServerPlayerEntity killer, Identifier deathReason, boolean force, CallbackInfo ci,
            @Share("knightInterference") LocalRef<ServerPlayerEntity> knight) {
        KnightDuelInterference.afterKill(victim, knight.get());
    }
}
