package dev.caecorthus.sparkdlc.client.role.civilian.knight;

import dev.caecorthus.sparkdlc.client.item.blade.BladeClientStabs;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.role.civilian.knight.CrossSwordStabService;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.net.CrossSwordStabC2SPayload;
import dev.caecorthus.sparkdlc.role.civilian.knight.CrossSwordItem;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Client target pick for the cross sword, which works only between the two duelists of a duel, whoever of them holds
 * it (owner 2026-12-02; the duel is read, no role and no seat of it). {@link #aimedDuelOpponent} is the one selector:
 * the release sender and the stance stab use it, and the Wathe crosshair gates on it, so the knife reticle appears
 * whenever the other duelist is within knife reach (the release additionally requires the 11-tick hold) and never
 * for a holder outside the duel or at a third player. The duel state is read only from the auto-synced
 * {@link KnightDuelWorldComponent}; the server revalidates every stab.
 * 十字剑的客户端选靶。十字剑只在决斗双方之间有效，两人中谁持有都一样（所有者 2026-12-02；读取的是决斗，不读取职业，也不读取
 * 决斗中的席位）。{@link #aimedDuelOpponent} 是唯一的选靶方法：松手发送与架势刺击使用它，Wathe 准星也以它为准，因此另一名决斗者
 * 进入刀距时刀准星就会出现（松手还须举满 11 tick），而决斗之外的持有者、或瞄向第三人时永远不会出现。决斗状态只读取自动同步的
 * {@link KnightDuelWorldComponent}；服务端会重新校验每次刺击。
 */
public final class CrossSwordClientStab {
    private static boolean registered;

    private CrossSwordClientStab() {
    }

    /**
     * Registered once from {@code SparkDLCClient}: in body-health mode the raised sword stabs with the attack key
     * ({@code BladeClientStabs}), at the same target and with the same packet as the release does with health mode
     * off. A holder outside the duel may raise the sword too, but its press finds no target: the pure miss of a blade
     * with nobody in reach. / 由 {@code SparkDLCClient} 注册一次：部位血量模式下举起的十字剑用攻击键刺出
     * （{@code BladeClientStabs}），目标与数据包都与血量模式关闭时的松手相同。决斗之外的持有者同样可以举剑，但这次按下找不到目标：
     * 即刀刃在距离内没有人时的纯粹挥空。
     */
    public static synchronized void registerBlade() {
        if (registered) {
            return;
        }
        registered = true;
        BladeClientStabs.register(CrossSwordStabService.PROFILE, (holder, stack) -> {
            PlayerEntity target = aimedDuelOpponent(holder);
            if (target == null) {
                return false;
            }
            ClientPlayNetworking.send(new CrossSwordStabC2SPayload(target.getId()));
            return true;
        });
    }

    /**
     * The one player {@code holder}'s cross sword would hit from the client's own view: the other duelist of the
     * active duel the holder is in, on a {@link CrossSwordItem#STAB_RANGE}-block ray that only considers that player
     * (blocks still stop it). Other players never shield a duelist, since duelists pass through everyone (owner,
     * 2026-10-30). Null for a holder who is no duelist, and so always outside a duel.
     * {@code holder} 的十字剑按客户端自身视角唯一会刺中的玩家：持有者所在的当前决斗中的另一名决斗者，
     * {@link CrossSwordItem#STAB_RANGE} 格射线只考虑该玩家（方块仍会阻挡）。决斗者与所有人互相穿透（所有者，2026-10-30），因此
     * 其他玩家无法替决斗者挡剑。持有者不是决斗者时为 null，决斗之外因而始终为 null。
     */
    public static @Nullable PlayerEntity aimedDuelOpponent(PlayerEntity holder) {
        KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(holder.getWorld());
        if (!duel.isDuelist(holder.getUuid())) {
            return null;
        }
        UUID opponentId = duel.isKnight(holder.getUuid()) ? duel.target() : duel.knight();
        HitResult hit = ProjectileUtil.getCollision(holder,
                entity -> entity instanceof PlayerEntity candidate && candidate != holder
                        && candidate.getUuid().equals(opponentId) && GameFunctions.isPlayerAliveAndSurvival(candidate),
                CrossSwordItem.STAB_RANGE);
        return hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof PlayerEntity target
                ? target : null;
    }

    /**
     * The crosshair hint only: {@link #aimedDuelOpponent} narrowed to the server's own measure. The ray hits the
     * opponent's box on its near face while the server accepts by feet-to-feet distance
     * ({@link CrossSwordStabService#STAB_TOLERANCE}), so without this the hint lit up about 0.3 blocks beyond the stab
     * that lands. The stab itself is still sent from the unfiltered selector and the server decides, so a client
     * whose view of the opponent lags a little behind never withholds a stab the server would accept.
     * 仅用于准星提示：按服务端自己的尺度收窄的 {@link #aimedDuelOpponent}。射线命中对手碰撞箱的入射面，而服务端按脚到脚的
     * 中心距接受（{@link CrossSwordStabService#STAB_TOLERANCE}），没有这一步时提示会在能刺中的距离之外约 0.3 格亮起。
     * 刺击本身仍按未收窄的选靶发送、由服务端判定，因此客户端对对手位置的视角稍有滞后时，也不会扣下服务端本会接受的刺击。
     */
    public static @Nullable PlayerEntity hintedDuelOpponent(PlayerEntity holder) {
        PlayerEntity target = aimedDuelOpponent(holder);
        return target != null && target.distanceTo(holder) <= CrossSwordStabService.STAB_TOLERANCE ? target : null;
    }

    /**
     * Installed as {@link CrossSwordItem.ClientRelease}: runs inside the client's {@code onStoppedUsing}, after vanilla
     * has already sent the release action, and sends {@code sparkdlc:cross_sword_stab} for the aimed target.
     * 作为 {@link CrossSwordItem.ClientRelease} 安装：在客户端 {@code onStoppedUsing} 中运行，此时原版已发送松手动作，
     * 随后为瞄准的目标发送 {@code sparkdlc:cross_sword_stab}。
     */
    static void onRelease(PlayerEntity player, ItemStack stack, int heldTicks) {
        if (player != MinecraftClient.getInstance().player || player.isSpectator()
                || player.getActiveHand() != Hand.MAIN_HAND || player.getMainHandStack() != stack
                || !CrossSwordItem.qualifiedHold(heldTicks)) {
            return;
        }
        // Body-health mode: where the holder may raise a stance, the release only sharpens the sword and sends
        // nothing; the stance stabs with the attack key (registerBlade). / 部位血量模式：持有者能举起架势时，松手只是磨剑，
        // 不发送任何东西；由架势中的攻击键刺出（registerBlade）。
        if (BladeStance.maySharpen(player, CrossSwordStabService.PROFILE)) {
            return;
        }
        PlayerEntity target = aimedDuelOpponent(player);
        if (target != null) {
            ClientPlayNetworking.send(new CrossSwordStabC2SPayload(target.getId()));
        }
    }
}
