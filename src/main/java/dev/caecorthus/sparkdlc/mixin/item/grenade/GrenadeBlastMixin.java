package dev.caecorthus.sparkdlc.mixin.item.grenade;

import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastRules;
import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastService;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.AttackOriginScope;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneCombatService;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponHits;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.doctor4t.wathe.entity.GrenadeEntity;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(GrenadeEntity.class)
public abstract class GrenadeBlastMixin {
    // Wathe picks its blast candidates as the players whose feet are in the grenade box grown by 3; grow it by our
    // blast radius instead (owner 2026-12-14: 3.5 blocks), so the sphere filter below sees every player it can reach.
    // The only Box.expand in Wathe's getPlayers predicate (javac lambda $0 of onCollision, pinned jar).
    // Wathe 以手雷箱体外扩 3 格、脚部位于其中的玩家作为爆炸候选；改为外扩我们的爆炸半径（所有者 2026-12-14：3.5 格），
    // 使下方的球形筛选能看到其可及的每名玩家。即 Wathe getPlayers 谓词（固定 jar 中 onCollision 的 javac lambda $0）中唯一
    // 的 Box.expand。
    @ModifyArg(
            method = "lambda$onCollision$0(Lnet/minecraft/server/network/ServerPlayerEntity;)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/util/math/Box;expand(D)Lnet/minecraft/util/math/Box;"),
            require = 1,
            allow = 1
    )
    private double sparkdlc$widenBlastCandidates(double value) {
        return GrenadeBlastRules.WATHE_BLAST_RADIUS;
    }

    // Filter before Wathe's original kill call; preserve the Bomb Maniac trait's redirect.
    // 在 Wathe 原始击杀调用前筛选候选，保留 BombManiac 天赋的重定向。
    // Health mode: a player the body-health pool covers is not filtered but struck by the blast's rays, right here,
    // as one hit of body damage; only one the hit leaves lethal is handed on to Wathe's loop, which kills through
    // its own call with the thrower and GameConstants.DeathReasons.GRENADE (the objects passed below), so the
    // weapon-hint redirect and the Judge wrapper on that call see exactly the players who die. With no such player
    // in the world the list is the 27-sample filter of Wathe's own, as before
    // (GrenadeBlastService.victimsForForeignLoop). The hits land with BodyDamageService.KILL_LATER: the whole
    // collision runs inside BodyDamageService.runWithDeferredKills (the wrapper below), so while Wathe's loop kills,
    // the shields that already answered a hit are not asked again, and a kill that loop's protections take back
    // rolls the hit back when the collision is done.
    // 血量模式：部位血量池覆盖的玩家不经筛选，而是就在此处被爆炸的射线击中，作为一击部位伤害结算；只有这一击之后处于致死状态
    // 的玩家才交给 Wathe 的循环，由它以自己的调用击杀，凶手为投掷者、死因为 GameConstants.DeathReasons.GRENADE（即下方传入
    // 的对象），因此该调用上的武器提示重定向与审判官包装看到的恰好是会死亡的玩家。世界中没有这样的玩家时，列表与以往一样是对
    // Wathe 自身列表的 27 采样点筛选（GrenadeBlastService.victimsForForeignLoop）。这些受击以 BodyDamageService.KILL_LATER
    // 落下：整个碰撞流程在 BodyDamageService.runWithDeferredKills 之内执行（见下方包装），因此 Wathe 的循环击杀期间，已就受击
    // 作答的护盾不会被再次询问，而被该循环中的保护取消的击杀，会在碰撞流程结束时让这一击回滚。
    @ModifyExpressionValue(
            method = "onCollision(Lnet/minecraft/util/hit/HitResult;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/world/ServerWorld;getPlayers(Ljava/util/function/Predicate;)Ljava/util/List;"),
            require = 1,
            allow = 1
    )
    private List<ServerPlayerEntity> sparkdlc$filterBlastTargets(List<ServerPlayerEntity> original) {
        GrenadeEntity grenade = (GrenadeEntity) (Object) this;
        return GrenadeBlastService.victimsForForeignLoop((ServerWorld) grenade.getWorld(), grenade, original,
                GrenadeBlastRules.WATHE_BLAST_RADIUS, GrenadeBlastRules.WATHE_RAY_DAMAGE,
                grenade.getOwner() instanceof ServerPlayerEntity thrower ? thrower : null,
                GameConstants.DeathReasons.GRENADE);
    }

    // Server only: the whole collision (every mod's injections included) runs as one of our own blasts, so the Seeker's
    // HEAD SeekerDeviceHits.onBlast call does not break drones before Wathe's kills; our TAIL hook below does it after.
    // 仅服务端：整个碰撞流程（含所有模组的注入）作为我们的自有爆炸执行，使搜寻者在 HEAD 调用的 SeekerDeviceHits.onBlast
    // 不会在 Wathe 击杀之前击毁无人机；改由下方 TAIL 钩子在之后处理。
    @WrapMethod(method = "onCollision(Lnet/minecraft/util/hit/HitResult;)V")
    private void sparkdlc$guardOwnBlast(HitResult hitResult, Operation<Void> original) {
        GrenadeEntity grenade = (GrenadeEntity) (Object) this;
        if (grenade.getWorld() instanceof ServerWorld) {
            // The blast scope lets a Bodyguard's shield face the blast itself. / 爆炸作用域让保镖的盾按爆炸点判定方向。
            DroneCombatService.runOwnBlast(() -> AttackOriginScope.runBlast(grenade.getPos(),
                    () -> BodyDamageService.runWithDeferredKills(() -> original.call(hitResult))));
        } else {
            original.call(hitResult);
        }
    }

    // After Wathe's own kills and discard (TAIL, server only): Bomber drones in the blast break, attributed to the
    // thrower; bomb drones chain-detonate. A grenade that hits a drone directly explodes on it.
    // 在 Wathe 自身击杀与移除之后（TAIL，仅服务端）：爆炸范围内的炸弹客无人机被击毁并归属投掷者，炸弹无人机连锁引爆。
    // 直接命中无人机的手雷就地爆炸。
    // Partygoers in the blast die too (wathe:grenade); a grenade that hits one explodes on it.
    // 爆炸范围内的派对客同样死亡（wathe:grenade）；直接命中派对客的手雷就地爆炸。
    // Placed reality anchors in the blast break as well (owner 2026-11-27): an area effect like the two above, with
    // the same sphere and line of sight; the thrown grenade itself flies through an anchor.
    // 爆炸范围内已放置的现实稳定锚同样被炸掉（所有者 2026-11-27）：与上面两者一样是范围效果，使用相同的球形范围与视线判定；
    // 投出的手雷本身会穿过锚。
    @Inject(method = "onCollision(Lnet/minecraft/util/hit/HitResult;)V", at = @At("TAIL"))
    private void sparkdlc$breakDronesInBlast(HitResult hitResult, CallbackInfo ci) {
        GrenadeEntity grenade = (GrenadeEntity) (Object) this;
        if (grenade.getWorld() instanceof ServerWorld world) {
            ServerPlayerEntity thrower = grenade.getOwner() instanceof ServerPlayerEntity player ? player : null;
            DroneCombatService.breakDronesInBlast(world, grenade, GrenadeBlastRules.WATHE_BLAST_RADIUS, thrower);
            PartygoerWeaponHits.onGrenadeBlast(world, grenade, GrenadeBlastRules.WATHE_BLAST_RADIUS, thrower);
            RealityAnchorHits.onBlast(world, grenade.getBoundingBox().getCenter(),
                    GrenadeBlastRules.WATHE_BLAST_RADIUS, grenade);
        }
    }
}
