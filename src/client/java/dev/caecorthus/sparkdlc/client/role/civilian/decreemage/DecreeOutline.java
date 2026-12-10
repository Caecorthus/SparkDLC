/*
 * Derived from StarRailExpress DecreeClient (shouldGlow) and DecreeMinecraftMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomain;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.List;

/**
 * The outlines a domain gives to the players standing in it, without the instinct key (owner 2026-12-09): the
 * domain's caster in the role's gold, and in a 禁止隐身 domain every invisible player within 15 blocks of its caster in
 * white-gold ({@link DecreeOutlineRules}). The viewer's domains are the local player's synced
 * {@code DecreeBoundComponent} ({@link Decrees#domainsAround}); a dead or spectating viewer is in none. "Invisible" is
 * vanilla's synced flag, so no packet is needed. Only the outline is added: an invisible player's body, armour and
 * held item stay hidden (vanilla draws an outlined invisible entity as its silhouette only).
 *
 * <p><b>Fill absence, from the inside.</b> {@link #resolve} is called by {@code WatheClientDecreeOutlineMixin}, the
 * innermost {@code @WrapMethod} of {@code WatheClient.getInstinctHighlight}, on what the method itself answered, and
 * speaks only when that is -1: a colour any other rule gives is kept. Unlike the Sack Ghost realm's return hook it
 * also sees the -1 of a cancelling HEAD inject (the traits' hook answers that way for an invisible Conscience Phantom
 * and for every viewer who has Conscience), which this rule has to lift. Every other {@code @WrapMethod} of that
 * method encloses it, and so do the {@code MinecraftClient.hasOutline} wraps: Fear, the blackout, Cooling Oil, the
 * Black Raven's vetoes, smoke, the Blind's view and the stage-2 Undercover still hide their target (the instinct
 * cloaks close the keyed instinct only, which this keyless outline never is). The one veto this rule passes is the invisible Phantom's, through
 * {@code PhantomInvisibilityRules.registerReveal} ({@link #revealsInvisible}). An explicit {@code skip()} of the
 * highlight event is honoured.</p>
 *
 * 领域给予身处其中玩家的描边，无需本能键（所有者 2026-12-09）：该领域的施法者为职业金色；在“禁止隐身”领域中，距施法者 15 格内的每名隐身
 * 玩家为白金色（{@link DecreeOutlineRules}）。观察者所处的领域取自本地玩家同步的 {@code DecreeBoundComponent}
 * （{@link Decrees#domainsAround}）；死亡或旁观的观察者不在任何领域内。“隐身”即原版同步的标记，因此无需数据包。只增加描边：隐身玩家的
 * 身体、护甲与手持物品仍然隐藏（原版只把带描边的隐身实体画成轮廓）。
 *
 * <p><b>从内侧填补空缺。</b>{@link #resolve} 由 {@code WatheClientDecreeOutlineMixin}（{@code WatheClient.getInstinctHighlight}
 * 最内层的 {@code @WrapMethod}）在该方法自身作答之后调用，仅当答案为 -1 时作答：其他规则给出的颜色一律保留。与布袋鬼里世界的返回钩子
 * 不同，它也能看到取消式 HEAD 注入返回的 -1（词条钩子对隐身的善良幽灵、以及对每名拥有善良的观察者都这样作答），而本规则必须越过它。
 * 该方法的其他所有 {@code @WrapMethod} 都包在它外面，{@code MinecraftClient.hasOutline} 的包装同样如此：恐惧、熄灯、风油精、黑羽鸦的
 * 否决、烟雾、盲人的视野与二阶段卧底依然隐藏其目标（各类本能遮蔽只关闭按键本能，而这种免按键描边从不属于按键本能）。本规则唯一越过的否决是隐身幽灵的，经由
 * {@code PhantomInvisibilityRules.registerReveal}（{@link #revealsInvisible}）。高亮事件的显式 {@code skip()} 同样被尊重。</p>
 */
public final class DecreeOutline {
    private DecreeOutline() {
    }

    /**
     * {@code originalColor} unless it is -1 and a domain around the local player outlines {@code entity}. The domain
     * list is empty for everyone outside a domain, so this per-entity, per-frame path leaves at once.
     * 返回 {@code originalColor}；仅当其为 -1 且本地玩家周围的某个领域为 {@code entity} 描边时返回描边色。不在领域内的人领域列表为空，
     * 因此这条逐实体、逐帧的路径立即返回。
     */
    public static int resolve(int originalColor, Entity entity) {
        if (originalColor != -1 || !(entity instanceof PlayerEntity target)) {
            return originalColor;
        }
        int color = color(target);
        if (color == DecreeOutlineRules.NONE) {
            return originalColor;
        }
        // A HEAD hook may have skipped the event dispatch; honour an explicit skip (the Judge fallback's rule).
        // 某个 HEAD 钩子可能跳过了事件派发；尊重显式的 skip（与法官后备色的规则相同）。
        GetInstinctHighlight.HighlightResult event = GetInstinctHighlight.EVENT.invoker().getHighlight(target);
        return event != null && event.isSkip() ? originalColor : color;
    }

    /**
     * Whether a 禁止隐身 domain around the local player shows this invisible entity. Registered as the reveal of
     * {@code PhantomInvisibilityRules}: such a Phantom is highlighted like any other invisible player.
     * 本地玩家周围的“禁止隐身”领域是否显示这个隐身实体。注册为 {@code PhantomInvisibilityRules} 的揭示条件：此时幽灵与其他隐身玩家
     * 一样可被高亮。
     */
    public static boolean revealsInvisible(Entity entity) {
        return entity instanceof PlayerEntity target && entity.isInvisible()
                && color(target) != DecreeOutlineRules.NONE;
    }

    /** The first colour a running domain around the local player gives to the target; the caster's gold first. / 本地玩家周围进行中的领域给予目标的第一个颜色；施法者的金色优先。 */
    private static int color(PlayerEntity target) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity viewer = client.player;
        if (viewer == null || viewer == target || client.world == null) {
            return DecreeOutlineRules.NONE;
        }
        List<DecreeDomain> around = Decrees.domainsAround(viewer);
        if (around.isEmpty() || !isShown(target)) {
            return DecreeOutlineRules.NONE;
        }
        long now = client.world.getTime();
        boolean invisible = target.isInvisible();
        boolean spectator = target.isSpectator();
        int found = DecreeOutlineRules.NONE;
        for (DecreeDomain domain : around) {
            if (!domain.runsAt(now)) {
                continue;
            }
            boolean caster = domain.caster().equals(target.getUuid());
            double distanceSquared = Double.NaN;
            if (!caster && invisible && domain.decree() == Decree.INVISIBILITY) {
                // The caster's live position on this client. Not loaded (it cannot be far: the viewer stands within
                // 15 blocks of it): nobody is revealed rather than guessed.
                // 施法者在本客户端上的实时位置。未加载时（它不会太远：观察者就在其 15 格内）不揭示任何人，而不是猜测。
                PlayerEntity casterEntity = client.world.getPlayerByUuid(domain.caster());
                if (casterEntity != null) {
                    distanceSquared = casterEntity.squaredDistanceTo(target);
                }
            }
            int color = DecreeOutlineRules.color(true, caster, domain.decree() == Decree.INVISIBILITY, invisible,
                    spectator, distanceSquared);
            if (color == DecreeOutlineRules.CASTER_COLOR) {
                return color;
            }
            if (color != DecreeOutlineRules.NONE) {
                found = color;
            }
        }
        return found;
    }

    /** A living participant who is not swallowed: nobody else is drawn at all. / 存活且未被吞下的参与者：其他人根本不会被绘制。 */
    private static boolean isShown(PlayerEntity target) {
        return GameFunctions.isPlayerPlayingAndAlive(target)
                && !GameFunctions.isPlayerSpectatingOrCreative(target)
                && !NoellesTaotieSeekerBridge.isSwallowed(target);
    }
}
