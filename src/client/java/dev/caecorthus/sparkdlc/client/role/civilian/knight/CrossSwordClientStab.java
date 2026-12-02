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
 * Client target pick for the cross sword, for whoever holds it (owner 2026-12-01: no role and no duel seat is read).
 * {@link #aimedTarget} is the one selector: the release sender uses it, and
 * the Wathe crosshair gates on it, so the knife reticle appears whenever a target is within knife reach (the
 * release additionally requires the 11-tick hold). The duel state is read only from the auto-synced
 * {@link KnightDuelWorldComponent}; the server revalidates every stab.
 * 十字剑的客户端选靶，谁持有谁就能用（所有者 2026-12-01：不读取职业，也不读取决斗席位）。{@link #aimedTarget} 是唯一的选靶
 * 方法：松手发送使用它，Wathe 准星也以它为准，因此目标
 * 进入刀距时刀准星就会出现（松手还须举满 11 tick）。决斗状态只读取自动同步的 {@link KnightDuelWorldComponent}；服务端
 * 会重新校验每次刺击。
 */
public final class CrossSwordClientStab {
    private static boolean registered;

    private CrossSwordClientStab() {
    }

    /**
     * Registered once from {@code SparkDLCClient}: in body-health mode the raised sword stabs with the attack key
     * ({@code BladeClientStabs}), at the same target and with the same packet as the release does with health mode
     * off. / 由 {@code SparkDLCClient} 注册一次：部位血量模式下举起的十字剑用攻击键刺出（{@code BladeClientStabs}），目标与
     * 数据包都与血量模式关闭时的松手相同。
     */
    public static synchronized void registerBlade() {
        if (registered) {
            return;
        }
        registered = true;
        BladeClientStabs.register(CrossSwordStabService.PROFILE, (holder, stack) -> {
            PlayerEntity target = aimedTarget(holder);
            if (target == null) {
                return false;
            }
            ClientPlayNetworking.send(new CrossSwordStabC2SPayload(target.getId()));
            return true;
        });
    }

    /**
     * The player {@code holder}'s cross sword would hit from the client's own view: the other duelist when the
     * holder is a duelist and that player is on the ray ({@link #aimedDuelOpponent}), otherwise the nearest living
     * player on a {@link CrossSwordItem#STAB_RANGE}-block ray, as Wathe's knife picks.
     * {@code holder} 的十字剑按客户端自身视角会刺中的玩家：持有者是决斗者且另一名决斗者在射线上时为该决斗者
     * （{@link #aimedDuelOpponent}），否则为 {@link CrossSwordItem#STAB_RANGE} 格射线上最近的存活玩家，与 Wathe 小刀的选靶相同。
     */
    public static @Nullable PlayerEntity aimedTarget(PlayerEntity holder) {
        PlayerEntity opponent = aimedDuelOpponent(holder);
        if (opponent != null) {
            return opponent;
        }
        HitResult hit = ProjectileUtil.getCollision(holder,
                entity -> entity instanceof PlayerEntity candidate && candidate != holder
                        && GameFunctions.isPlayerAliveAndSurvival(candidate),
                CrossSwordItem.STAB_RANGE);
        return hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof PlayerEntity target
                ? target : null;
    }

    /**
     * The other duelist a duelist's cross sword would hit from the client's own view: a
     * {@link CrossSwordItem#STAB_RANGE}-block ray that only considers that player (blocks still stop it). Other
     * players never shield a duelist, since duelists pass through everyone (owner, 2026-10-30). Null for a holder
     * who is no duelist.
     * 决斗者的十字剑按客户端自身视角会刺中的另一名决斗者：{@link CrossSwordItem#STAB_RANGE} 格射线只考虑该玩家
     * （方块仍会阻挡）。决斗者与所有人互相穿透（所有者，2026-10-30），因此其他玩家无法替决斗者挡剑。持有者不是决斗者时为 null。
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
        PlayerEntity target = aimedTarget(player);
        if (target != null) {
            ClientPlayNetworking.send(new CrossSwordStabC2SPayload(target.getId()));
        }
    }
}
