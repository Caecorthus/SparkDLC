/*
 * Derived from StarRailExpress TomatoItem and TomatoHeadRoleData (giveTomato) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.tomato;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.entity.TomatoProjectileEntity;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCarry;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Server half of the Tomato: the throw on the drop key, the hit that hands it over, the landing as a ground item and
 * the walk-over. Every step reads the item and the round, never a role (owner 2026-12-01).
 * 西红柿的服务端部分：丢弃键投掷、砸中后交给对方、落地成为掉落物，以及走过触发。每一步只读物品与回合，从不读职业（所有者 2026-12-01）。
 */
public final class TomatoThrows {
    private TomatoThrows() {
    }

    /**
     * Server thread, for a drop action of {@code player} whose main hand holds a tomato: throws it instead of dropping
     * it, and answers whether it did. As for the Throwing Knife, the drop action reaches no use callback of its own,
     * so Fabric's {@link UseItemCallback} (the stun, daze and capture locks, hypnosis, sessions, the duel seal, safe
     * time ...) must answer PASS, and a player a Partygoer carries never throws.
     * 服务端线程，处理主手持西红柿的 {@code player} 的一次丢弃动作：把它投出而非丢下，并返回是否投出。与飞刀相同，丢弃动作本身不经过
     * 任何使用回调，因此 Fabric 的 {@link UseItemCallback}（眩晕、晕眩与捕捉锁、催眠、各类会话、决斗封印、安全时间……）必须返回
     * PASS；被派对客扛着的玩家永远不投出。
     */
    public static boolean throwOnDropKey(ServerPlayerEntity player) {
        if (!TomatoRules.mayThrow(player, player.getMainHandStack()) || PartygoerCarry.isCarried(player)) {
            return false;
        }
        player.updateLastActionTime();
        ActionResult gate = UseItemCallback.EVENT.invoker()
                .interact(player, player.getServerWorld(), Hand.MAIN_HAND).getResult();
        // A listener may have changed the hand; read it again. / 监听器可能改变了手中物品；重新读取。
        return gate == ActionResult.PASS && throwTomato(player, player.getMainHandStack(), Hand.MAIN_HAND);
    }

    /**
     * Throws {@code stack} from {@code hand} when {@link TomatoRules#mayThrow} allows it: from the eyes at 2.35 with a
     * divergence of 0.4, the hand loses it, the thrower's tomatoes cool down for 20 s; true when a tomato flew.
     * 在 {@link TomatoRules#mayThrow} 允许时从 {@code hand} 投出 {@code stack}：自眼部以 2.35 的速度、0.4 的散布飞出，手中失去它，
     * 投掷者的西红柿进入 20 秒冷却；西红柿飞出时返回 true。
     */
    public static boolean throwTomato(ServerPlayerEntity thrower, ItemStack stack, Hand hand) {
        if (!TomatoRules.mayThrow(thrower, stack)) {
            return false;
        }
        ServerWorld world = thrower.getServerWorld();
        TomatoProjectileEntity tomato = new TomatoProjectileEntity(world, thrower);
        tomato.setItem(stack.copyWithCount(1));
        tomato.setPosition(thrower.getEyePos());
        tomato.setVelocity(thrower, thrower.getPitch(), thrower.getYaw(), 0.0F, TomatoRules.THROW_SPEED,
                TomatoRules.THROW_DIVERGENCE);
        if (!world.spawnEntity(tomato)) {
            return false;
        }
        stack.decrement(1);
        coolDown(thrower);
        thrower.swingHand(hand, true);
        world.playSound(null, thrower.getX(), thrower.getY(), thrower.getZ(), SoundEvents.ENTITY_SNOWBALL_THROW,
                SoundCategory.PLAYERS, 0.6F, 0.7F);
        return true;
    }

    /** The 20 s cooldown on the Tomato item of {@code player}. / {@code player} 的西红柿物品 20 秒冷却。 */
    public static void coolDown(ServerPlayerEntity player) {
        player.getItemCooldownManager().set(SparkDlcItems.tomato(), TomatoRules.COOLDOWN_TICKS);
    }

    /**
     * Server side, for a tomato {@code dropper} laid down by hand with ownership retained (a drop through the
     * inventory screen where Wathe lets it through, i.e. with the train HUD off; vanilla {@code PlayerEntity#dropItem}, {@code PlayerEntityTomatoDropMixin}): when the dropper
     * is a participant it counts as their throw. The ground tomato remembers them (vanilla set the thrower; set again
     * here so the rule does not lean on it), so the walk-over gives them the thrower's longer grace and the shared
     * cooldown, and their own 20 s cooldown starts, as after a throw. Outside the participant profile a tomato is an
     * ordinary item and nothing happens. No role is read.
     * 服务端，处理 {@code dropper} 亲手放下且保留归属的西红柿（在 Wathe 放行之处，即列车 HUD 关闭时，经背包界面丢出；原版 {@code PlayerEntity#dropItem}，见
     * {@code PlayerEntityTomatoDropMixin}）：丢弃者是参与者时，这算作其一次投掷。地上的西红柿记住该玩家（原版已设置投掷者；此处再设
     * 一次，使规则不依赖于它），因此走过判定会给予其投掷者的更长宽限与共同冷却，并且与投掷后一样开始其自身的 20 秒冷却。不满足参与者
     * 档案时西红柿只是普通物品，什么也不发生。不读取任何职业。
     */
    public static void laidDown(PlayerEntity dropper, @Nullable ItemEntity drop) {
        if (drop == null || !(dropper instanceof ServerPlayerEntity player) || !TomatoRules.isTomato(drop.getStack())
                || !TomatoRules.PARTICIPANT.test(player)) {
            return;
        }
        drop.setThrower(player);
        coolDown(player);
    }

    /**
     * Puts one tomato into a slot {@code target} can see (the hotbar, then the shown second row); false when none is
     * free. / 把一颗西红柿放进 {@code target} 看得见的槽位（快捷栏，其次是显示的第二行）；没有空位时返回 false。
     */
    public static boolean give(ServerPlayerEntity target) {
        return LimitedInventoryDelivery.insertInShownSlot(target, new ItemStack(SparkDlcItems.tomato()));
    }

    /**
     * A tomato on the ground at the given point, moving with {@code motion} and remembering {@code thrower} (vanilla's
     * item-entity thrower: the walk-over reads it for the longer grace and the shared cooldown).
     * 在给定位置生成一颗地上的西红柿，以 {@code motion} 运动并记住 {@code thrower}（原版掉落物的投掷者：走过判定据此给予更长的宽限
     * 与共同冷却）。
     */
    public static @Nullable ItemEntity spawnGroundDrop(ServerWorld world, Vec3d at, Vec3d motion,
                                                       @Nullable Entity thrower) {
        ItemEntity drop = new ItemEntity(world, at.x, at.y, at.z, new ItemStack(SparkDlcItems.tomato()));
        if (thrower != null) {
            drop.setThrower(thrower);
        }
        drop.setVelocity(motion);
        drop.setPickupDelay(TomatoRules.LAND_GRACE_TICKS);
        return world.spawnEntity(drop) ? drop : null;
    }

    /**
     * A flying tomato hit {@code target}, a participant: they receive it (dropped at their feet when no shown slot is
     * free), their screen is covered in sauce, and target and thrower both get the 20 s cooldown. No damage: this is
     * not an attack.
     * 飞行中的西红柿砸中了参与者 {@code target}：对方获得它（没有可见空槽时掉在其脚下），屏幕被番茄酱糊住，目标与投掷者的西红柿都进入
     * 20 秒冷却。不造成伤害：这不是攻击。
     */
    public static void hit(ServerPlayerEntity target, @Nullable Entity thrower) {
        if (!give(target)) {
            spawnGroundDrop(target.getServerWorld(), target.getPos(), Vec3d.ZERO, thrower);
        }
        TomatoEffects.sauce(target);
        coolDown(target);
        if (thrower instanceof ServerPlayerEntity throwerPlayer) {
            coolDown(throwerPlayer);
        }
    }

    /**
     * {@code walker} touches the ground tomato {@code item}, server side. Answers whether the tomato rule took the
     * touch (vanilla's pickup must then not run). Outside the participant profile (no ACTIVE round, a creative
     * player) the tomato is an ordinary item and vanilla picks it up. For a participant it is never a plain pickup:
     * after the landing grace (longer for its thrower) the walker trips for 2 s and receives it, and walker and
     * thrower (if online) get the 20 s cooldown; a held walker (a stun, a tomato form) and one with no shown slot
     * free leave it where it lies.
     * {@code walker} 在服务端碰到地上的西红柿 {@code item}。返回西红柿规则是否接管了这次接触（此时原版拾取不得执行）。不满足参与者
     * 档案时（没有 ACTIVE 对局、创造模式玩家）西红柿只是普通物品，由原版拾取。对参与者而言它从不是普通拾取：过了落地宽限（投掷者本人
     * 更长）后，行人摔倒 2 秒并获得它，行人与投掷者（若在线）的西红柿都进入 20 秒冷却；被定身的行人（眩晕、西红柿形态）与没有可见空槽
     * 的行人会把它留在原地。
     */
    public static boolean walkOver(ServerPlayerEntity walker, ItemEntity item) {
        if (item.isRemoved() || !TomatoRules.isTomato(item.getStack()) || !TomatoRules.PARTICIPANT.test(walker)) {
            return false;
        }
        Entity thrower = item.getOwner();
        if (!TomatoRules.walkOverTrips(item.getItemAge(), thrower == walker, ControlExpertStun.isStunned(walker),
                LimitedInventoryDelivery.hasFreeShownSlot(walker))) {
            return true;
        }
        TomatoEffects.trip(walker, TomatoRules.GROUND_TRIP_TICKS);
        give(walker);
        item.discard();
        coolDown(walker);
        if (thrower instanceof ServerPlayerEntity throwerPlayer && throwerPlayer != walker) {
            coolDown(throwerPlayer);
        }
        return true;
    }
}
