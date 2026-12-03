package dev.caecorthus.sparkdlc.item.roundbow;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCombat;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.function.Predicate;

/**
 * The two round bows of PR #21, the Detective's ({@code sparkdlc:detective_bow}) and the Dream's
 * ({@code sparkdlc:dream_bow}), which shoot only the poison arrow ({@code sparkdlc:poison_arrow}); what an arrow does to
 * the player it strikes is each bow's ({@code mixin.item.PersistentProjectilePoisonArrowMixin}). Items are never bound to
 * a role (AGENTS.md): either bow shoots for any holder who is playing and alive; the Dream bow's cooldown is lifted for a
 * wearer of the Dream mask.
 * PR #21 的两张圆弓：侦探之弓（{@code sparkdlc:detective_bow}）与巨幕之弓（{@code sparkdlc:dream_bow}），只能射出毒箭
 * （{@code sparkdlc:poison_arrow}）；箭对其命中的玩家造成什么由各自的弓决定（{@code mixin.item.PersistentProjectilePoisonArrowMixin}）。
 * 物品永不绑定职业（AGENTS.md）：任一张弓都可由任何在局存活的持有者射出；戴着巨幕面具者的巨幕之弓不受冷却限制。
 */
public final class RoundBowItem extends BowItem {
    /**
     * What a poison arrow from either bow deals on the body-health pool, vanilla points (owner ruling 2, 2026-12-03,
     * "给一个伤害吧": 8.5, as the revolver), on the part its flight enters; the tooltip names it on the arrow, the round the
     * bows load. With health mode off the arrow kills outright, as always.
     * 任一张弓射出的毒箭在部位血量池上造成的伤害，原版点数（所有者裁决 2，2026-12-03，「给一个伤害吧」：8.5，与左轮相同），落在其
     * 飞行轨迹进入的部位；提示写在弓所装填的这种箭上。血量模式关闭时箭仍一如既往直接击杀。
     */
    public static final float ARROW_DAMAGE = 8.5F;

    private final boolean detective;

    public RoundBowItem(Settings settings, boolean detective) {
        super(settings);
        this.detective = detective;
    }

    @Override
    public Predicate<ItemStack> getProjectiles() {
        return stack -> stack.isOf(SparkDlcItems.poisonArrow());
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        if (!allowed(player) || coolingDown(player)) return TypedActionResult.fail(player.getStackInHand(hand));
        return super.use(world, player, hand);
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (user instanceof PlayerEntity player && allowed(player) && !coolingDown(player)
                && !player.getProjectileType(stack).isEmpty()) {
            super.onStoppedUsing(stack, world, user, remainingUseTicks);
        }
    }

    @Override
    protected void shoot(LivingEntity user, ProjectileEntity projectile, int index, float speed,
                         float divergence, float yaw, LivingEntity target) {
        super.shoot(user, projectile, index, speed, divergence, yaw, target);
        if (projectile instanceof PersistentProjectileEntity arrow) {
            arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
        }
        if (detective && user instanceof ServerPlayerEntity player) DetectiveCombat.fired(player);
    }

    /** Any holder playing and alive; no role is read (AGENTS.md). / 任何在局存活的持有者；不读取职业（AGENTS.md）。 */
    private boolean allowed(PlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player);
    }

    private boolean coolingDown(PlayerEntity player) {
        return player.getItemCooldownManager().isCoolingDown(this)
                && (detective || !DreamRole.masked(player));
    }
}
