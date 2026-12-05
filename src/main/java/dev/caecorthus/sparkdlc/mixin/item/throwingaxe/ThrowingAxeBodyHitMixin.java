package dev.caecorthus.sparkdlc.mixin.item.throwingaxe;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.item.throwingaxe.ThrowingAxeBlow;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.agmas.noellesroles.entity.ThrowingAxeEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NoellesRoles' throwing-axe kill on the body-health pool ({@link ThrowingAxeBlow#strike}): the one Wathe
 * {@code killPlayer} call of {@code ThrowingAxeEntity.onEntityHit} becomes the axe's blow, which runs that very call
 * only when the hit leaves the pool lethal, and only it where the pool does not apply. Three other wraps sit on the
 * same call (the Rys-T origin scope, the Judge's attribution scope and the S14 hit record, all default priority);
 * priority 900 applies this one first, and the first-applied wrapper is the innermost, so those scopes enclose the
 * whole hit (its shields are asked inside them) and the record, outside it, sees the hit's outcome.
 * The part is resolved on the flight the sweep tested: NoellesRoles' tick fixes that segment ({@code pos → pos + v})
 * from the velocity at the top of the tick, but every hit of the tick (a crow's owner included) slows the axe by 0.9,
 * so the velocity is recorded at the head of {@code tick} and handed to the blow, and forgotten when the tick returns.
 * 部位血量池上的 NoellesRoles 飞斧击杀（{@link ThrowingAxeBlow#strike}）：{@code ThrowingAxeEntity.onEntityHit} 中唯一的 Wathe
 * {@code killPlayer} 调用变为飞斧的一击，只有受击让血量池致死时才执行这同一个调用，血量池不适用时只执行它。同一调用上还有另外
 * 三个包装（Rys-T 来源作用域、法官归因作用域与 S14 命中记录，均为默认优先级）；优先级 900 使本包装最先应用，而最先应用的
 * 包装位于最内层，因此那些作用域包住整次受击（护盾在其中被询问），位于外层的记录看到的是受击的结局。
 * 部位按扫掠所检测的那段飞行求出：NoellesRoles 的 tick 以 tick 开头时的速度确定该线段（{@code pos → pos + v}），但本刻的每次
 * 命中（含乌鸦的主人）都会让飞斧减速为 0.9 倍，因此在 {@code tick} 开头记下速度并交给这一击，tick 返回时将其忘掉。
 */
@Mixin(value = ThrowingAxeEntity.class, priority = 900)
public abstract class ThrowingAxeBodyHitMixin {
    /**
     * The axe's velocity at the head of the running tick, null outside it. / 正在进行的 tick 开头时飞斧的速度，tick 之外为 null。
     */
    @Unique
    private @Nullable Vec3d sparkdlc$sweptFlight;

    @Inject(method = "tick", at = @At("HEAD"))
    private void sparkdlc$recordSweptFlight(CallbackInfo ci) {
        sparkdlc$sweptFlight = ((Entity) (Object) this).getVelocity();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void sparkdlc$forgetSweptFlight(CallbackInfo ci) {
        sparkdlc$sweptFlight = null;
    }

    @WrapOperation(method = "onEntityHit", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/game/GameFunctions;killPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;ZLnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/util/Identifier;)V"),
            require = 1, allow = 1)
    private void sparkdlc$strikeInsteadOfKill(ServerPlayerEntity victim, boolean spawnBody,
                                              @Nullable ServerPlayerEntity killer, Identifier deathReason,
                                              Operation<Void> original) {
        Entity axe = (Entity) (Object) this;
        // Outside a tick (a direct onEntityHit) the axe has not moved since its velocity was set.
        // 在 tick 之外（直接调用 onEntityHit）飞斧自设定速度以来尚未移动。
        Vec3d flight = sparkdlc$sweptFlight != null ? sparkdlc$sweptFlight : axe.getVelocity();
        ThrowingAxeBlow.strike(axe, flight, victim, killer, deathReason,
                () -> original.call(victim, spawnBody, killer, deathReason));
    }
}
