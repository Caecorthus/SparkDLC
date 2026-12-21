package dev.caecorthus.sparkdlc.sabotage;

import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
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
 * The permission checks of the sabotage system: the tablet page, its notices and outlines, the tablet hack of a pried
 * junction box and triggering ask the identity ({@link #canUse}, {@link #canHack}, {@link #canTrigger}); the
 * junction-box tools, which are items of their own, ask only who holds them ({@link #mayPry}, {@link #mayRepairBox}).
 * 破坏系统的权限判定：平板页面、通知与描边、用平板入侵已撬开的接线箱以及触发只问身份（canUse、canHack、canTrigger）；
 * 接线箱工具本身是独立物品，只问谁拿着它（mayPry、mayRepairBox）。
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
 * <p>The reworked Undercover (2026-10-19) keeps the page in both stages, but only hacks in stage 1 and only triggers
 * in stage 2, on its own track; prying is the pry tool's and open to it in both stages (owner 2026-12-02).
 * 重做后的卧底（2026-10-19）两个阶段都有破坏页，但只在第一阶段入侵、只在第二阶段用自己的轨道触发；撬箱属于撬锁工具，两个阶段
 * 都可以（负责人 2026-12-02）。</p>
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
     * actually do on it is {@link #canHack} / {@link #canTrigger}.
     * 服务端：身份，且在进行中的对局里存活。这决定破坏页与通知；具体能做什么看 canHack / canTrigger。
     */
    public static boolean canUse(ServerPlayerEntity player) {
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && hasSabotageIdentity(player);
    }

    /**
     * What the sabotage identity alone does around junction boxes: hacking a pried box with the tablet
     * ({@code JunctionBoxService.onHack}; every player carries a tablet, so the hack is the page's ability and not an
     * item's, owner 2026-12-02), the instinct outline of the boxes ({@code SabotageStatusS2CPacket#canSabotage}) and a
     * weapon hit that counts as prying ({@code JunctionBoxService.damageByWeapon}). Everyone with the page, except a
     * stage-2 Undercover, whose own track needs no box. Prying by hand asks {@link #mayPry} instead.
     * 只有破坏身份才能在接线箱上做的事：用平板入侵已撬开的箱子（JunctionBoxService.onHack；人人都带着平板，所以入侵是破坏页的
     * 能力而不是物品的能力，负责人 2026-12-02）、本能键下的接线箱描边（SabotageStatusS2CPacket#canSabotage），以及算作撬箱的
     * 武器命中（JunctionBoxService.damageByWeapon）。有破坏页的人都可以，二阶段卧底除外（它自己的轨道不需要箱子）。亲手撬箱改问
     * mayPry。
     */
    public static boolean canHack(ServerPlayerEntity player) {
        return canUse(player) && UndercoverRules.mayHack(UndercoverRoles.isUndercover(player),
                UndercoverRoles.isStage2(player));
    }

    /**
     * The pry tool and Wathe's lockpick on a junction box (owner 2026-12-01: a standalone item is never bound to a
     * role): whoever is alive in an ACTIVE round and holds one may pry; the caller checks the held item. The holder's
     * role is not read, and neither is the Undercover's stage (owner 2026-12-02). What a pried box then offers stays
     * with the page's holders ({@link #canHack}, {@link #canTrigger}).
     * 撬锁工具与 Wathe 开锁器用在接线箱上（所有者 2026-12-01：单独作为物品的东西永远不绑定角色）：在 ACTIVE 对局中存活且拿着
     * 其中之一的人都能撬箱；手持物品由调用方检查。不读取持有者的职业，也不读取卧底的阶段（所有者 2026-12-02）。撬开之后的箱子能
     * 做什么仍只属于拥有破坏页的人（canHack、canTrigger）。
     */
    public static boolean mayPry(ServerPlayerEntity player) {
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        return GameWorldComponent.KEY.get(player.getServerWorld()).getGameStatus()
                == GameWorldComponent.GameStatus.ACTIVE;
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

    /**
     * Anyone alive in a running round may repair a circuit breaker or the engine, killers included, with free hands: a
     * panel left open when the cuffs go on closes on the next tick and finishes nothing.
     * 进行中的对局里任何存活玩家都能修电闸或动力，杀手也可以，但双手须自由：戴上手铐时仍开着的面板在下一刻关闭，什么也完成不了。
     */
    public static boolean canRepairBreaker(ServerPlayerEntity player) {
        if (player == null || !GameFunctions.isPlayerPlayingAndAlive(player) || Handcuffs.isCuffed(player)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }
}
