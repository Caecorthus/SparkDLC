package dev.caecorthus.sparkdlc.sabotage;

import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoles;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRules;
import dev.caecorthus.sparkdlc.tablet.TabletChannel;
import dev.caecorthus.sparkdlc.tablet.TabletChannelResolver;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The permission checks of the sabotage system: the tablet page, its notices and outlines and triggering ask the
 * identity ({@link #canUse}, {@link #canPryOrHack}, {@link #canTrigger}); the junction-box tools ask only who holds
 * them ({@link #mayUseBoxTool}, {@link #mayRepairBox}).
 * 破坏系统的权限判定：平板页面、通知与描边以及触发只问身份（canUse、canPryOrHack、canTrigger）；接线箱工具只问谁拿着它
 * （mayUseBoxTool、mayRepairBox）。
 *
 * <p>"May sabotage" is exactly "belongs to the killer tablet network by identity": real killers, the Impostor trait
 * and the NoellesRoles Undercover (who must not be exposed by a page teammates have), while the witch faction (checked
 * first, so a recruited Accomplice that kept Impostor stays out), police and Conscience killers are excluded. See
 * {@code TabletChannelRules#allowed}. The identity facts are owner-synced, so the client can ask the same question
 * about itself.
 * 「可以破坏」正好等于「按身份属于杀手平板网络」：真杀手、内鬼词条，以及 NoellesRoles 卧底（不能因为队友有这一页而他没有
 * 就露馅）；魔女阵营（最先判断，保留内鬼词条的被招募共犯也排除在外）、警察与良心杀手不行。见 TabletChannelRules#allowed。
 * 这些身份事实会同步给本人，所以客户端也能对自己问同样的问题。</p>
 *
 * <p>The reworked Undercover (2026-10-19) keeps the page in both stages, but only pries and hacks in stage 1 and only
 * triggers in stage 2, on its own track. / 重做后的卧底（2026-10-19）两个阶段都有破坏页，但只在第一阶段撬箱入侵、只在第二阶段
 * 用自己的轨道触发。</p>
 */
public final class SabotageAccess {
    private SabotageAccess() {
    }

    /** Identity only, side-agnostic. / 只看身份，与端无关。 */
    public static boolean hasSabotageIdentity(PlayerEntity player) {
        return player != null && TabletChannelResolver.identityChannels(player).contains(TabletChannel.KILLER);
    }

    /**
     * Server: identity plus alive in a running round. This is the sabotage page and the notices; what the player may
     * actually do on it is {@link #canPryOrHack} / {@link #canTrigger}.
     * 服务端：身份，且在进行中的对局里存活。这决定破坏页与通知；具体能做什么看 canPryOrHack / canTrigger。
     */
    public static boolean canUse(ServerPlayerEntity player) {
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && hasSabotageIdentity(player);
    }

    /**
     * What the sabotage identity gets around junction boxes without a tool: the instinct outline of the boxes
     * ({@code SabotageStatusS2CPacket#canSabotage}) and a weapon hit that counts as prying
     * ({@code JunctionBoxService.damageByWeapon}). Everyone with the page, except a stage-2 Undercover, whose own track
     * needs no box. Prying and hacking by hand ask {@link #mayUseBoxTool} instead.
     * 破坏身份在接线箱上不靠工具就有的东西：本能键下的接线箱描边（SabotageStatusS2CPacket#canSabotage），以及算作撬箱的武器命中
     * （JunctionBoxService.damageByWeapon）。有破坏页的人都可以，二阶段卧底除外（它自己的轨道不需要箱子）。亲手撬开与入侵改问
     * mayUseBoxTool。
     */
    public static boolean canPryOrHack(ServerPlayerEntity player) {
        return canUse(player) && UndercoverRules.mayPryOrHack(UndercoverRoles.isUndercover(player),
                UndercoverRoles.isStage2(player));
    }

    /**
     * The junction-box tools (owner 2026-12-01: a standalone item is never bound to a role): whoever is alive in an
     * ACTIVE round and holds a pry tool may pry a box, and whoever holds the tablet may hack a pried one; the caller
     * checks the held item. The holder's role is not read. The one exception is the Undercover's own stage rule: a
     * stage-2 Undercover neither pries nor hacks, because its own track needs no box (the same shape as its mask and
     * tomahawk, {@code UndercoverRules.gearWorks}). What the unlocked sabotage then offers stays with the page's
     * holders ({@link #canTrigger}).
     * 接线箱工具（所有者 2026-12-01：单独作为物品的东西永远不绑定角色）：在 ACTIVE 对局中存活且拿着撬锁工具的人都能撬箱，拿着平板
     * 的人都能入侵已撬开的箱子；手持物品由调用方检查。不读取持有者的职业。唯一的例外是卧底自己的阶段规则：二阶段卧底既不撬也不
     * 入侵，因为它自己的轨道不需要箱子（与它的面具和战斧同形，见 UndercoverRules.gearWorks）。解锁后的破坏能做什么仍只属于
     * 拥有破坏页的人（canTrigger）。
     */
    public static boolean mayUseBoxTool(ServerPlayerEntity player) {
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && UndercoverRules.mayPryOrHack(UndercoverRoles.isUndercover(player), UndercoverRoles.isStage2(player));
    }

    /** Triggering: an Undercover only once it has put the CQCM mask on (stage 2). / 触发：卧底只有戴过 CQCM 面具（第二阶段）后才行。 */
    public static boolean canTrigger(ServerPlayerEntity player) {
        return canUse(player) && UndercoverRules.mayTrigger(UndercoverRoles.isUndercover(player),
                UndercoverRoles.isStage2(player));
    }

    /**
     * Which sabotage track {@code player} triggers on: its own uuid for a stage-2 Undercover, null for the killer team
     * (stage-1 Undercovers included, who watch the team's track).
     * player 触发时使用的轨道：二阶段卧底是自己的 uuid，杀手团队为 null（第一阶段卧底也看团队轨道）。
     */
    public static @Nullable UUID trackOf(PlayerEntity player) {
        return UndercoverRoles.isStage2(player) ? player.getUuid() : null;
    }

    /**
     * Whoever is alive in the round and holds the repair tool may repair a junction box (owner 2026-12-01; it used to
     * be the Engineer, or a Coroner in that disguise). The caller checks the held tool and its cooldown.
     * 在对局中存活且拿着维修工具的人都能修复接线箱（所有者 2026-12-01；此前仅限工程师或伪装成工程师的验尸官）。手持的工具及其
     * 冷却由调用方检查。
     */
    public static boolean mayRepairBox(ServerPlayerEntity player) {
        return player != null && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    /** Anyone alive in a running round may repair a circuit breaker, killers included. / 进行中的对局里任何存活玩家都能修电闸，杀手也可以。 */
    public static boolean canRepairBreaker(ServerPlayerEntity player) {
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }
}
