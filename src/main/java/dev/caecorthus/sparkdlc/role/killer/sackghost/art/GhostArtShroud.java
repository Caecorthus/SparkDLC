/*
 * Derived from StarRailExpress MaChenXuRoleData (castShroud, breakShroud) and SackGhostActions (offensive) at commit
 * 0b90bbf (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost.art;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The Shroud art (隐身, spec 4.3): 15 s unseen. The holder gets vanilla Invisibility and the form flag
 * {@code SHROUD}, which makes every client stop drawing the holder altogether; the time left is the holder's
 * {@code SHROUD_REMAINING} counter. It ends when the time runs out, when the item is used again, or when it is broken
 * ({@link SackGhostForms#breakShroud}: the holder's own attacks and offensive items, the realm melee, the soul devour
 * and the substitute death); whatever ends it starts the Shroud item's 30 s cooldown. Reads no role.
 * 隐身诡物（规格 4.3）：15 秒不可见。持有者获得原版隐身与形态标记 {@code SHROUD}，后者让每个客户端完全不绘制持有者；剩余时间是持有者的
 * {@code SHROUD_REMAINING} 计数。时间走完、再次使用物品或被打破（{@link SackGhostForms#breakShroud}：持有者自己的攻击与攻击性物品、
 * 里世界近战、魂噬与替死）时结束；无论因何结束，都开始隐身物品的 30 秒冷却。不读取任何职业。
 */
public final class GhostArtShroud {
    /**
     * Holders whose Invisibility is the Shroud's own: a longer Invisibility the holder already had is left alone at
     * both ends. / 其隐身效果由本诡物施加的持有者：持有者原有的更长隐身在开始与结束时都不动。
     */
    private static final Set<UUID> OWN_EFFECT = new HashSet<>();

    private GhostArtShroud() {
    }

    static void start(ServerPlayerEntity holder) {
        int ticks = SackGhostRules.SHROUD_DURATION_TICKS;
        SackGhostComponent.KEY.get(holder).setShroudRemaining(ticks);
        SackGhostForms.set(holder, SackGhostFormComponent.SHROUD);
        StatusEffectInstance prior = holder.getStatusEffect(StatusEffects.INVISIBILITY);
        if (prior == null || !prior.isInfinite() && prior.getDuration() < ticks) {
            OWN_EFFECT.add(holder.getUuid());
            hide(holder, ticks);
        }
        holder.sendMessage(Text.translatable(GhostArtCasting.SHROUD_STARTED_KEY, ticks / 20)
                .formatted(Formatting.DARK_PURPLE), true);
    }

    private static void hide(ServerPlayerEntity holder, int ticks) {
        holder.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, ticks, 0, false, false, true));
    }

    /**
     * One unpaused tick of a shrouded holder: the time left goes down and the Shroud ends at 0.
     * 隐身持有者的一个未暂停刻：剩余时间减一，归零时隐身结束。
     */
    static void tick(ServerPlayerEntity holder, SackGhostComponent state) {
        if (state.shroudRemaining() > 0 && state.tickDown(SackGhostComponent.Counter.SHROUD_REMAINING)) {
            SackGhostForms.breakShroud(holder);
        }
    }

    /**
     * Keeps the Shroud's own Invisibility as long as the time left, also while the holder's clock stands still
     * (vanilla effects never pause). / 让本诡物施加的隐身效果与剩余时间一样长，持有者的时钟停走时也如此（原版效果从不暂停）。
     */
    static void keepHidden(ServerPlayerEntity holder, SackGhostComponent state) {
        int remaining = state.shroudRemaining();
        if (remaining <= 0 || !OWN_EFFECT.contains(holder.getUuid())) {
            return;
        }
        StatusEffectInstance current = holder.getStatusEffect(StatusEffects.INVISIBILITY);
        if (current == null || !current.isInfinite() && current.getDuration() < remaining) {
            hide(holder, remaining);
        }
    }

    /**
     * The body of {@link SackGhostForms#breakShroud}, after the form flag and the time left were dropped: the
     * Shroud's own Invisibility is removed, the Shroud item starts its 30 s cooldown, and the holder is told.
     * {@link SackGhostForms#breakShroud} 的主体，在形态标记与剩余时间清除之后执行：移除本诡物施加的隐身、开始隐身物品的 30 秒冷却，
     * 并提示持有者。
     */
    public static void onEnded(ServerPlayerEntity holder) {
        if (OWN_EFFECT.remove(holder.getUuid())) {
            holder.removeStatusEffect(StatusEffects.INVISIBILITY);
        }
        holder.getItemCooldownManager().set(SparkDlcItems.ghostArt(GhostArt.SHROUD),
                SackGhostRules.SHROUD_COOLDOWN_TICKS);
        holder.sendMessage(Text.translatable(GhostArtCasting.SHROUD_ENDED_KEY).formatted(Formatting.GRAY), true);
    }

    static void forget(UUID holder) {
        OWN_EFFECT.remove(holder);
    }

    static void clearAll() {
        OWN_EFFECT.clear();
    }
}
