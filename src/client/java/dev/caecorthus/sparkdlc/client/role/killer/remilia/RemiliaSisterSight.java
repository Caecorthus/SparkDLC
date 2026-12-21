/*
 * Derived from StarRailExpress RoleInstinctRegister (the Patchouli / Remilia views of the Devil's Sister) at commit
 * eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.remilia;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Client seam: Remilia's one Wathe {@link GetInstinctHighlight} listener (owner text: "当恶魔之妹在你身旁5格内时，你将看到
 * 她的高亮的颜色"). A living Remilia sees a living Devil's Sister within {@link RemiliaRules#SISTER_SIGHT_RANGE} blocks
 * outlined in the sister's role colour, through walls, whether or not she holds the instinct key: the answer is
 * {@code always}, never a keybind result. That is also why it survives the sister's own cloak
 * ({@code client.role.neutral.furandoru.FurandoruInstinctCloak}, which only closes the keyed gates for the killers'
 * view of her): within 5 blocks Remilia sees her while the round clock still hides her from every keyed killer
 * instinct. Priority {@link #PRIORITY} (the other role outlines' level), so every {@code skip()} (100) or higher answer
 * and every veto wrapper on Wathe's highlight (the Grand Witch's Fear, a Phantom's invisibility, ...) still hides her;
 * a blackout only releases the key, so it does not. Only Remilia's own client answers; nothing is sent.
 * 客户端接缝：蕾米莉亚唯一的 Wathe {@link GetInstinctHighlight} 监听器（所有者原文：“当恶魔之妹在你身旁5格内时，你将看到她的
 * 高亮的颜色”）。存活的蕾米莉亚能隔墙看到 {@link RemiliaRules#SISTER_SIGHT_RANGE} 格内存活的恶魔之妹，以恶魔之妹的身份色描边，
 * 无论是否按住本能键：答复是 {@code always}，从不是按键型结果。这也是它不受恶魔之妹自身隐蔽
 * （{@code client.role.neutral.furandoru.FurandoruInstinctCloak}，只对杀手看她时关闭按键入口）影响的原因：倒计时仍让她对所有
 * 按键杀手本能隐藏时，蕾米莉亚在 5 格内照样看得到她。优先级 {@link #PRIORITY}（与其他职业描边相同），因此任何 {@code skip()}
 * （100）及更高优先级的答复，以及 Wathe 高亮上的所有否决包装（大魔女的恐惧、幻影的隐身……）仍会隐藏她；停电只是松开按键，因此
 * 不会。只有蕾米莉亚自己的客户端作答；不发送任何数据。
 */
public final class RemiliaSisterSight {
    /** Koko's, the Lone Walker's and the Rival Blades' role-outline level, below {@code skip()} (100). / 与可可、孤行者、对立双刃的职业描边同级，低于 skip()（100）。 */
    public static final int PRIORITY = 90;
    private static final double RANGE_SQUARED = RemiliaRules.SISTER_SIGHT_RANGE * RemiliaRules.SISTER_SIGHT_RANGE;

    private static boolean registered;

    private RemiliaSisterSight() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(RemiliaSisterSight::highlight);
    }

    /**
     * Pure: within range, feet to feet, the edge included; a NaN distance never shows.
     * 纯函数：是否在范围内，脚到脚、含边界；距离为 NaN 时从不显示。
     */
    public static boolean inRange(double distanceSquared) {
        return distanceSquared <= RANGE_SQUARED;
    }

    /**
     * The outline's colour for {@code target}, or null: for the Conscience branch of the trait instinct hook, which
     * answers before Wathe dispatches {@link GetInstinctHighlight} and would otherwise hide this keyless outline.
     * 该目标的描边颜色，或 null：供词条本能钩子的善良分支使用；该分支在 Wathe 派发 {@link GetInstinctHighlight} 之前就给出结果，
     * 否则会把这道免按键描边一并隐藏。
     */
    public static @Nullable Integer keylessColor(Entity target) {
        return highlight(target) == null ? null : FurandoruRules.ROLE_COLOR;
    }

    /**
     * Wathe listener; {@code null} means "no opinion". The target's role comes first: it is the Devil's Sister for
     * almost no entity, so this per-entity, per-frame path leaves at once in every other round and for every other
     * target.
     * Wathe 监听器；{@code null} 表示不作答。先看目标的职业：几乎没有实体是恶魔之妹，因此这条逐实体、逐帧的路径在其他对局、
     * 对其他目标都立即返回。
     */
    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity target) {
        if (!(target instanceof PlayerEntity sister)) {
            return null;
        }
        ClientPlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || sister == viewer) {
            return null;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(viewer.getWorld());
        if (!FurandoruRules.isFurandoru(game.getRole(sister))
                || !RemiliaRules.isRemilia(game.getRole(viewer))
                || !SparkDlcServerConnection.isConfirmedServer()
                || !GameFunctions.isPlayerPlayingAndAlive(viewer)
                || NoellesTaotieSeekerBridge.isSwallowed(viewer)
                || !isShownTo(viewer, sister)
                || !inRange(viewer.squaredDistanceTo(sister))) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.always(FurandoruRules.ROLE_COLOR, PRIORITY);
    }

    /**
     * The target gates of the other role outlines (Koko's): a living participant who is not an alive spectator or
     * creative, not invisible or invisible to the viewer, not swallowed by a Taotie and not hidden from the viewer's
     * instinct by a trait. A failing target gets no answer, so Wathe's own rules decide it.
     * 与其他职业描边（可可）相同的目标门槛：存活的参与者，不是存活旁观者或创造模式，未隐身且对观察者不隐身，未被饕餮吞下，
     * 未被特质从观察者本能中隐藏。不满足的目标不作答，由 Wathe 自身规则判定。
     */
    private static boolean isShownTo(ClientPlayerEntity viewer, PlayerEntity target) {
        return GameFunctions.isPlayerPlayingAndAlive(target)
                && !GameFunctions.isPlayerSpectatingOrCreative(target)
                && !target.isInvisible()
                && !target.isInvisibleTo(viewer)
                && !NoellesTaotieSeekerBridge.isSwallowed(target)
                && !SparkTraitsApi.isInstinctHidden(viewer, target);
    }
}
