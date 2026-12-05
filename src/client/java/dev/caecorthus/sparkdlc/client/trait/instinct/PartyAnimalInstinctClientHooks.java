package dev.caecorthus.sparkdlc.client.trait.instinct;

import dev.caecorthus.sparkdlc.client.role.killer.partyanimal.PartyBalloonClientHooks;
import dev.caecorthus.sparkdlc.trait.compat.noellesroles.PartyAnimalInstinctRules;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveInstinctService;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;
import org.jetbrains.annotations.Nullable;

/** Adapts synced client state to the Party Animal's keyless outline rules in {@link PartyAnimalInstinctRules}.
 *  将客户端同步状态适配到 PartyAnimalInstinctRules 中派对狂免按键描边的规则。 */
public final class PartyAnimalInstinctClientHooks {
    private PartyAnimalInstinctClientHooks() {
    }

    /**
     * The helium or balloon outline Wathe's event would draw on {@code target} for a Party Animal viewer, or
     * {@code null} when there is none or something outranks it. The event is only asked when the target carries one,
     * and its verdict keeps every listener filter and higher-priority skip in force. The balloon half also answers
     * for a viewer who is no Party Animal but gave that balloon (owner 2026-11-30: whoever holds a balloon can use
     * it): the mark only reaches the clients that may see it. The helium half stays the Party Animal's own.
     * 对派对狂观察者，返回 Wathe 事件会在目标上画出的氦气或气球描边；没有该描边、或被更高优先级结果压过时返回 null。
     * 仅在目标带有其中之一时才询问事件，事件裁决保留所有监听器过滤与更高优先级的 skip。气球部分同样适用于不是派对狂、
     * 但塞出了这个气球的观察者（所有者 2026-11-30：谁持有气球谁就能用）：标记只会到达可以看到它的客户端。氦气部分仍只属于派对狂。
     */
    public static @Nullable Integer ownKeylessHighlight(InstinctViewerContext context, PlayerEntity target) {
        Integer balloonColor = PartyBalloonClientHooks.highlightColor(target);
        Integer heliumColor = null;
        if (context.isPartyAnimal()) {
            HeliumBuzzPlayerComponent buzz = HeliumBuzzPlayerComponent.KEY.get(target);
            heliumColor = buzz.isActive() ? PartyAnimalInstinctRules.heliumColor(buzz.getAmplifier()) : null;
        }
        if (balloonColor == null && heliumColor == null) {
            return null;
        }
        GetInstinctHighlight.HighlightResult verdict = GetInstinctHighlight.EVENT.invoker().getHighlight(target);
        boolean own = PartyAnimalInstinctRules.isOwnKeylessVerdict(
                verdict != null,
                verdict != null && verdict.requiresKeybind(),
                verdict != null ? verdict.color() : -1,
                balloonColor,
                heliumColor
        );
        return own ? verdict.color() : null;
    }

    /**
     * Wathe's default killer-instinct colour for {@code target}, which the helium and balloon listeners would otherwise
     * repaint while the key is held.
     * 目标在 Wathe 默认杀手本能下的颜色；按住本能键时，氦气与气球监听器原本会改写这一颜色。
     */
    public static int nativeKillerInstinctColor(InstinctViewerContext context, PlayerEntity target) {
        if (GameFunctions.isPlayerSpectatingOrCreative(target)) {
            return -1;
        }
        return EffectiveInstinctService.effectiveKillerInstinctColor(
                context.game().canUseKillerFeatures(target),
                false,
                false
        );
    }
}
