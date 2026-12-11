/*
 * Derived from StarRailExpress ModPacketsReciever (the TryThrowItemPacket receiver) at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.throwingknife;

import dev.caecorthus.sparkdlc.entity.ThrowingKnifeEntity;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCarry;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/**
 * Server half of a Throwing Knife throw, whose one trigger is the drop key with a knife in the main hand
 * ({@link #throwOnDropKey}, from {@code ServerPlayNetworkHandlerThrowingKnifeDropMixin}; owner 2026-12-11: the
 * charged release is the Wathe knife's stab now, {@code ThrowingKnifeItem}). The knife leaves from the
 * thrower's eyes at 1.3 with a divergence of 1.0, the hand loses it, and everyone near hears the trident throw.
 * 飞刀投掷的服务端部分，唯一的触发方式是主手持刀时按丢弃键（{@link #throwOnDropKey}，来自
 * {@code ServerPlayNetworkHandlerThrowingKnifeDropMixin}；所有者 2026-12-11：蓄力松手现在是 Wathe 小刀的刺击，
 * {@code ThrowingKnifeItem}）。飞刀从投掷者眼睛处以 1.3 的速度、
 * 1.0 的散布飞出，手中失去这把刀，附近所有人都能听到三叉戟投掷声。
 */
public final class ThrowingKnifeThrows {
    private ThrowingKnifeThrows() {
    }

    /**
     * Throws {@code stack} from {@code hand} when {@link ThrowingKnifeRules#mayThrow} allows it; true when a knife
     * flew. / 在 {@link ThrowingKnifeRules#mayThrow} 允许时从 {@code hand} 投出 {@code stack}；飞刀飞出时返回 true。
     */
    public static boolean throwKnife(ServerPlayerEntity thrower, ItemStack stack, Hand hand) {
        if (!ThrowingKnifeRules.mayThrow(thrower, stack)) {
            return false;
        }
        ServerWorld world = thrower.getServerWorld();
        ThrowingKnifeEntity knife = new ThrowingKnifeEntity(world, thrower, stack);
        knife.setPosition(thrower.getEyePos());
        knife.setVelocity(thrower, thrower.getPitch(), thrower.getYaw(), 0.0F, ThrowingKnifeRules.SPEED,
                ThrowingKnifeRules.DIVERGENCE);
        if (!world.spawnEntity(knife)) {
            return false;
        }
        stack.decrement(1);
        thrower.swingHand(hand, true);
        world.playSound(null, knife.getX(), knife.getY(), knife.getZ(), SoundEvents.ITEM_TRIDENT_THROW.value(),
                SoundCategory.PLAYERS, 1.0F, 1.0F);
        return true;
    }

    /**
     * Server thread, for a drop action ({@code DROP_ITEM} or {@code DROP_ALL_ITEMS}) of {@code player}: throws the
     * knife in the main hand instead of dropping it, and answers whether it did. The drop action reaches no use
     * callback of its own, so the item-use gate every hand use passes through is asked here: Fabric's
     * {@link UseItemCallback} (the stun, daze and capture locks, Raven Form's frozen body, hypnosis, the Kidnapper's
     * control, the Rift and Seeker sessions, the Knight's duel seal, safe time ...) must answer PASS, except the
     * blade stance's refusal of a second charge ({@code BladeStance.askUseGateWithoutTheStance}): a knife raised in
     * the stance is thrown as well (owner 2026-12-11: the drop key throws it), and a player
     * carried by a Partygoer, whose drops and uses the network handler refuses inside the vanilla handler this throw
     * runs before, never throws.
     * 服务端线程，处理 {@code player} 的一次丢弃动作（{@code DROP_ITEM} 或 {@code DROP_ALL_ITEMS}）：把主手的飞刀投出而非丢下，
     * 并返回是否投出。丢弃动作本身不经过任何使用回调，因此这里询问每次手部使用都会经过的物品使用门槛：Fabric 的
     * {@link UseItemCallback}（眩晕、晕眩与捕捉锁、化鸦冻结的本体、催眠、绑架者的控制、裂隙与搜寻者会话、骑士的决斗封印、安全时间……）
     * 必须返回 PASS，刀刃架势对再次蓄力的拒绝除外（{@code BladeStance.askUseGateWithoutTheStance}）：架势中举起的飞刀同样投出
     * （所有者 2026-12-11：丢弃键投出飞刀）；被派对客扛着的玩家，其丢弃与使用由网络处理器在原版处理内部拒绝，而本次投掷在那之前执行，因此永远不投出。
     */
    public static boolean throwOnDropKey(ServerPlayerEntity player) {
        if (!ThrowingKnifeRules.mayThrow(player, player.getMainHandStack()) || PartygoerCarry.isCarried(player)) {
            return false;
        }
        player.updateLastActionTime();
        // The blade stance's own "no second charge" refusal sits this out: a knife raised for a stab is thrown too.
        // 刀刃架势自身“不再次蓄力”的拒绝不参与此询问：为刺击而举起的飞刀同样可以投出。
        ActionResult gate = BladeStance.askUseGateWithoutTheStance(player, Hand.MAIN_HAND);
        // A listener may have changed the hand; read it again. / 监听器可能改变了手中物品；重新读取。
        return gate == ActionResult.PASS && throwKnife(player, player.getMainHandStack(), Hand.MAIN_HAND);
    }
}
