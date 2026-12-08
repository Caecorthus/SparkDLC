package dev.caecorthus.sparkdlc.item.rivallongblade;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeCombat;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The longblade's server listeners, registered once at the end of start-up: the attack routing and the deletion of a
 * dead holder's longblades and of every longblade at round end (the item's rules, never the holder's role).
 *
 * <p><b>Attack routing.</b> Fabric's {@code AttackEntityCallback} runs before {@code PlayerEntity.attack}. On the
 * server a main-hand longblade's attack on a player is always answered {@code FAIL}, so vanilla damage never lands with
 * it (and Wathe's punching rule is never asked); the awakened blade hands the blow to {@link RivalBladeCombat}, the
 * blank blade to {@link RivalLongbladeBlankStrike}. The client answers {@code PASS}, so the attack packet is sent and
 * Wathe refuses the local punch; the safe-time guard of the anti-fast-round feature answers before this listener.</p>
 *
 * 长刀的服务端监听器，在启动末尾注册一次：攻击分派，以及删除死亡持有者的长刀和对局结束时的所有长刀（只看物品规则，从不读持有者职业）。
 *
 * <p><b>攻击分派。</b>Fabric 的 {@code AttackEntityCallback} 在 {@code PlayerEntity.attack} 之前执行。服务端上主手长刀对玩家的攻击
 * 一律答复 {@code FAIL}，因此它从不造成原版伤害（也从不询问 Wathe 的徒手攻击规则）；觉醒长刀把这一击交给 {@link RivalBladeCombat}，
 * 白板长刀交给 {@link RivalLongbladeBlankStrike}。客户端答复 {@code PASS}，因此攻击包照常发送，Wathe 拒绝本地的徒手攻击；防速通
 * 功能的安全时间门槛先于本监听作答。</p>
 */
public final class RivalLongbladeService {
    private static boolean registered;

    private RivalLongbladeService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        AttackEntityCallback.EVENT.register(RivalLongbladeService::onAttack);
        KillPlayer.AFTER.register((victim, killer, reason) -> removeLongblades(victim));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                serverWorld.getPlayers().forEach(RivalLongbladeService::removeLongblades);
            }
        });
    }

    private static ActionResult onAttack(PlayerEntity player, World world, Hand hand, Entity target,
                                         @Nullable EntityHitResult hitResult) {
        ItemStack stack = player.getStackInHand(hand);
        if (world.isClient || hand != Hand.MAIN_HAND || !RivalLongbladeItem.isLongblade(stack)
                || !(player instanceof ServerPlayerEntity attacker) || attacker.isSpectator()
                || !(target instanceof ServerPlayerEntity victim)) {
            return ActionResult.PASS;
        }
        if (RivalLongbladeItem.isAwakened(stack)) {
            RivalBladeCombat.onAwakenedAttack(attacker, victim);
        } else {
            RivalLongbladeBlankStrike.strike(attacker, victim, stack);
        }
        return ActionResult.FAIL;
    }

    /** Deletes every longblade the player carries. / 删除玩家身上的所有长刀。 */
    static void removeLongblades(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        boolean changed = false;
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (RivalLongbladeItem.isLongblade(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (RivalLongbladeItem.isLongblade(player.currentScreenHandler.getCursorStack())) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            inventory.markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }
}
