package dev.caecorthus.sparkdlc.client.item.barbarianknife;

import dev.caecorthus.sparkdlc.item.barbarianknife.BarbarianKnifeItem;
import dev.caecorthus.sparkdlc.item.barbarianknife.UseBarbarianKnifeC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.item.KnifeItem;
import dev.doctor4t.wathe.item.RevolverItem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * The Barbarian Blade's client half: target selection at the release, for any holder (it reads the item, the charge
 * and the trait weapon blocks; never a role or the berserk form). The server owns the charge check, the cooldown and
 * every target rule ({@code BarbarianKnifeService#use}). The common item class calls it through
 * {@link BarbarianKnifeItem#setClientRelease}, so there is no mixin into the mod's own item.
 * 野人利刃的客户端部分：松手时选靶，对任何持有者都一样（只读取物品、蓄力与词条对武器的封锁；从不读取职业或魔了形态）。蓄力校验、
 * 冷却与所有目标规则由服务端负责（{@code BarbarianKnifeService#use}）。公共物品类经 {@link BarbarianKnifeItem#setClientRelease}
 * 调用它，因此无需 mixin 进本模组自己的物品。
 */
public final class BarbarianKnifeClientUse {
    private static boolean registered;

    private BarbarianKnifeClientUse() {
    }

    /** Registered once from {@code SparkDLCClient}. / 由 {@code SparkDLCClient} 注册一次。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BarbarianKnifeItem.setClientRelease(BarbarianKnifeClientUse::released);
    }

    private static void released(ItemStack stack, PlayerEntity holder, int heldTicks) {
        // Only the local player's own release; other players' releases are theirs to send.
        // 只处理本地玩家自己的松手；其他玩家的松手由他们自己发送。
        if (holder != MinecraftClient.getInstance().player || holder.isSpectator()
                || heldTicks < BarbarianRules.KNIFE_CHARGE_TICKS
                || holder.getItemCooldownManager().isCoolingDown(stack.getItem())
                || SparkTraitsApi.blocksWeaponAction(holder, stack)) {
            return;
        }
        // Wathe's knife targeting, with every filter the mod hangs on it (Wraith, drones, Raven Form crows).
        // Wathe 的小刀选靶，带有本模组挂在其上的所有过滤（冤魂、无人机、化鸦乌鸦）。
        HitResult hit = KnifeItem.getKnifeTarget(holder);
        if (hit instanceof EntityHitResult entityHit) {
            ClientPlayNetworking.send(new UseBarbarianKnifeC2SPacket(entityHit.getEntity().getId()));
        } else if (hit instanceof BlockHitResult blockHit) {
            RevolverItem.findSleepingPlayerOnBed(holder.getWorld(), blockHit).ifPresent(sleeper ->
                    ClientPlayNetworking.send(new UseBarbarianKnifeC2SPacket(sleeper.getId())));
        }
    }
}
