package dev.caecorthus.sparkdlc.mixin.role.killer.blackraven;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.mixin.role.civilian.judge.JudgeProjectileOwnerAccessor;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.doctor4t.wathe.entity.GrenadeEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Set;
import java.util.UUID;

/**
 * Wathe grenade on a Raven Form crow (plan v2 §2.5), a crow pass of its own AFTER the grenade's collision: Wathe's kill
 * loop (and {@code GrenadeBlastMixin}'s {@code @ModifyExpressionValue} that refilters its victims by each player's
 * own box, sphere and ray) only ever sees players, so the crow is never routed through it. Once the original collision
 * really exploded on the server (the grenade was live before and Wathe's server branch discarded it; a cancelled
 * collision does nothing), {@link BlackRavenCrowHits#onGrenadeBlast} kills the owner of every crow in the 3.5-block
 * sphere around the grenade box centre that the shared blast cover reaches from it (a straight ray to some sample
 * point, its reach shortened by the hardness of the blocks it crosses; the Magician puppet / Seeker device / M67
 * measure), credited to the thrower inside its Judge attribution; owners the loop already tried to kill (their body was
 * hit) and dead owners are skipped. Never the thrower's own crow. NoellesRoles' Bomber and the Bomb Maniac trait throw this same
 * entity. Chains with {@code GrenadeBlastMixin}'s own {@code @WrapMethod} on this method (order irrelevant).
 * 化鸦乌鸦上的 Wathe 手雷（计划 v2 §2.5），在手雷碰撞之后单独扫描乌鸦：Wathe 的击杀循环（以及 {@code GrenadeBlastMixin} 按每名玩家自身
 * 箱体、球体与射线重新筛选受害者的 {@code @ModifyExpressionValue}）只处理玩家，因此乌鸦从不经过它。原始碰撞确实在服务端爆炸后
 * （手雷此前存活，且 Wathe 的服务端分支将其移除；被取消的碰撞不做任何事），{@link BlackRavenCrowHits#onGrenadeBlast} 处死手雷
 * 箱体中心 3.5 格球内、且共用爆炸遮挡判定能从该处波及（到任一采样点的直线射线，射程随途经方块的硬度缩短）的每只乌鸦的主人
 * （与魔术师皮套 / 搜寻者设备 / M67 的量法相同），在投掷者的审判官归因内记在
 * 其名下；跳过循环已尝试击杀的主人（其本体已被命中）与已死亡的主人。从不包括投掷者自己的乌鸦。NoellesRoles 炸弹客与
 * 炸弹狂人天赋投掷的也是同一实体。与 {@code GrenadeBlastMixin} 在该方法上的 {@code @WrapMethod} 串联（顺序无关）。
 */
@Mixin(GrenadeEntity.class)
public abstract class BlackRavenCrowGrenadeMixin extends ThrownItemEntity {
    protected BlackRavenCrowGrenadeMixin(EntityType<? extends ThrownItemEntity> type, World world) {
        super(type, world);
    }

    @WrapMethod(method = "onCollision")
    private void sparkdlc$crowPassAfterBlast(HitResult hitResult, Operation<Void> original) {
        // A crow's owner is outside the pair even if Wathe's loop just ended the duel.
        // 即使 Wathe 的击杀循环刚刚结束决斗，乌鸦的主人也不是决斗双方。
        if (isRemoved() || !(getWorld() instanceof ServerWorld world)
                || RivalDuelWorldComponent.grenadeDuel(this) != null) {
            original.call(hitResult);
            return;
        }
        Set<UUID> attempted = BlackRavenCrowTargets.recordBlastAttempts(() -> original.call(hitResult));
        if (isRemoved()) {
            BlackRavenCrowHits.onGrenadeBlast(world, getBoundingBox().getCenter(),
                    getOwner() instanceof ServerPlayerEntity thrower ? thrower : null,
                    ((JudgeProjectileOwnerAccessor) this).sparkdlc$judgeOwnerUuid(), attempted);
        }
    }
}
