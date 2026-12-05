package dev.caecorthus.sparkdlc.mixin.role.civilian.usec;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.compat.wathe.WathePsychoArmourCompat;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRules;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecShieldPierce;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wathe seam, a native layer's classic pierce: a classic attack with pierce left gets through Wathe's psycho armour,
 * Jester-moment armour included (owner), one layer per pierce of the attack's one budget
 * ({@code WathePsychoArmourCompat.pierceInClassicKill}, {@code ClassicProtection.pierceNativeLayer}). Named after the
 * AXMC, whose round (O3) was the first attack to pierce it.
 *
 * <p>Pinned Wathe 1.5.6 reads the armour once, at the first {@code PlayerPsychoComponent.getArmour()} of the 5-argument
 * {@code killPlayer}, to decide whether it absorbs: only for a non-forced, non-piercing kill in psycho mode
 * ({@code ShouldPiercePsychoArmour}, the Ceremonial Sword's hook included), after every {@code KillPlayer.BEFORE}
 * listener and every layer hooked at the step's first {@code getPsychoTicks()} (the Otherworld shield, the curtain,
 * the Bell Ringer's layer). Here the pierced layers are stripped, each recorded as {@code shield_blocked} from what
 * pierced it (the AXMC's rifle, the Dream's brew, else Wathe's own source), and the armour left is returned, so Wathe
 * absorbs with the next layer or, at zero, stops psycho mode and lets the death through. Until 2026-12-03 this hook
 * sat on the {@code ShouldPiercePsychoArmour} answer, before those layers, and pierced only inside the AXMC's and the
 * Dream's {@code UsecShieldPierce} scopes; reading the armour itself puts it last, as the protections' registry asks
 * it on the pool, and records a hold of the attack ({@code ClassicProtection.nativeLayerHeld}).</p>
 * Wathe 接缝，原生护盾层在原模式下的穿透：带剩余穿透的原模式攻击按其唯一额度的每次穿透击穿 Wathe 的一层疯魔护甲，含小丑时刻
 * 护甲（所有者）（{@code WathePsychoArmourCompat.pierceInClassicKill}、{@code ClassicProtection.pierceNativeLayer}）。以 AXMC 命名，
 * 其子弹（O3）是第一个击穿它的攻击。
 *
 * <p>固定版本 Wathe 1.5.6 在五参 {@code killPlayer} 的第一次 {@code PlayerPsychoComponent.getArmour()} 处读取一次护甲以决定是否吸收：
 * 仅对疯魔模式中非强制、非穿甲的击杀（{@code ShouldPiercePsychoArmour}，含仪礼剑的钩子），位于所有 {@code KillPlayer.BEFORE} 监听
 * 以及挂在该结算点第一次 {@code getPsychoTicks()} 的各护盾层（里世界护盾、谢幕护盾、敲钟人护盾层）之后。这里剥去被击穿的各层，
 * 每层以击穿它的东西记为 {@code shield_blocked}（AXMC 步枪、巨幕的药水，否则为 Wathe 自身的来源），并返回剩余护甲，于是由 Wathe
 * 用下一层吸收，或在为零时结束疯魔并放行死亡。2026-12-03 之前本钩子挂在 {@code ShouldPiercePsychoArmour} 的答复上、位于那些护盾层
 * 之前，且只在 AXMC 与巨幕的 {@code UsecShieldPierce} 作用域内穿透；改为读取护甲本身后它排在最后，与各项保护的登记表在血量池上
 * 询问它的顺序一致，并记录这次攻击被接下（{@code ClassicProtection.nativeLayerHeld}）。</p>
 */
@Mixin(GameFunctions.class)
public abstract class GameFunctionsUsecPsychoArmourMixin {
    @ModifyExpressionValue(
            method = "killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;Z)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/PlayerPsychoComponent;getArmour()I", ordinal = 0),
            require = 1,
            allow = 1
    )
    private static int sparkdlc$pierceNativePsychoArmour(int armour, ServerPlayerEntity victim,
            boolean spawnBody, @Nullable ServerPlayerEntity killer, Identifier deathReason, boolean force) {
        return WathePsychoArmourCompat.pierceInClassicKill(victim, killer, deathReason, armour,
                pierceSource(victim, killer, deathReason));
    }

    /**
     * What a pierced layer is recorded from: the AXMC's rifle inside its round's scope, the Dream's brew while his
     * strength is up, else Wathe's own source. / 被击穿的一层记录的来源：在其子弹作用域内为
     * AXMC 步枪，在巨幕的力量生效时为巨幕的药水，否则为 Wathe 自身的来源。
     */
    private static String pierceSource(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                       Identifier deathReason) {
        if (UsecShieldPierce.scopedAmmo(victim, killer, deathReason) != null) {
            return UsecRules.RIFLE_ITEM_ID.toString();
        }
        // The Dream's strength is a pierce floor of his attacks since 2026-12-03 (no scope any more).
        // 巨幕的药水力量自 2026-12-03 起是他攻击的穿透下限（不再是作用域）。
        return killer != null && DreamRole.strengthActive(killer) ? DreamRole.BREW.toString()
                : WathePsychoArmourCompat.SOURCE;
    }
}
