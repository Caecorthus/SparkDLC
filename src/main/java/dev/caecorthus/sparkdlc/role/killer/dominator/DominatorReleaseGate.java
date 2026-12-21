package dev.caecorthus.sparkdlc.role.killer.dominator;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponTarget;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStunRules;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightDuelSkillLock;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaTargetingPacketGuard;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowBodyGuards;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowForm;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperControlComponent;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadRules;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.session.RiftSessionRules;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.session.RiftSessionService;
import dev.doctor4t.wathe.util.GunShootPayload;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * Target-side release gate (owner decision: a player whose own {@code wathe:gunshoot} would be refused cannot be
 * forced to shoot, and the refusal costs nothing). The forced shot calls Wathe's gun receiver directly, so it skips
 * every packet-level guard on {@code wathe:gunshoot}; this asks the same rules about the marked player instead, each
 * guard reusing its own payload list and state predicate so a list change carries over here. Server only. Fail
 * closed: a check that throws counts as blocked.
 * 目标侧释放门槛（所有者决定：自己的 {@code wathe:gunshoot} 会被拒绝的玩家不能被强制开枪，且拒绝不消耗任何东西）。强制开枪直接
 * 调用 Wathe 的枪械接收器，因此绕过了 {@code wathe:gunshoot} 上所有数据包层面的拦截；这里改为就被标记者向同样的规则询问，
 * 每项拦截都复用其自身的数据包名单与状态谓词，名单变化会自动带到这里。仅服务端。失败即关闭：抛出异常的检查视为拦截。
 *
 * <p>The Taotie head daze and the Engineer capture stun (with the Jester Moment freeze, which shares its component)
 * are asked since owner 2026-11-20 ("检查一下吧"); both drop the daze list
 * ({@code TaotieHeadRules.DAZE_BLOCKED_PAYLOADS}), which holds {@code wathe:gunshoot}, and were out of reach while
 * this role lived in another jar. Not asked yet (still an open follow-up): the anti-fast-round safe time
 * ({@code AntiFastRoundRules.BLOCKED_PAYLOADS}). Fear never blocks {@code wathe:gunshoot}.
 * 自所有者 2026-11-20（「检查一下吧」）起询问饕餮头颅眩晕与工程师捕捉定身（连同共用其组件的小丑时刻定身）：两者都丢弃包含
 * {@code wathe:gunshoot} 的眩晕名单，本职业曾在另一个 jar 中而无法触及它们。尚未询问（仍是待办后续事项）：开局安全时间。
 * 恐惧从不拦截 {@code wathe:gunshoot}。</p>
 */
public final class DominatorReleaseGate {
    /** The payload every guard below is asked about. / 下列每项拦截被询问的数据包。 */
    static final Identifier GUNSHOOT_ID = GunShootPayload.ID.id();
    private static final AtomicBoolean FAILURE_LOGGED = new AtomicBoolean();

    private DominatorReleaseGate() {
    }

    /**
     * Whether forcing {@code marked} to shoot now must be refused. Cheapest checks first; each one is fail-closed.
     * 此刻是否必须拒绝强制 {@code marked} 开枪。先做开销最小的检查；每项都失败即关闭。
     */
    public static boolean isForcedShotBlocked(ServerPlayerEntity marked) {
        return marked == null
                // Wathe's receiver itself returns for spectators; swallowed players and Rift occupants are living
                // spectators. / Wathe 接收器自身对旁观者直接返回；被吞下的玩家与裂隙门内的玩家都是活体旁观者。
                || blocked(marked::isSpectator)
                || blocked(() -> NoellesTaotieSeekerBridge.isSwallowed(marked))
                // Riftwalker occupant guard (RiftSessionPayloadGuardMixin). / 隙行者门内拦截。
                || blocked(() -> RiftSessionRules.isBlockedWhileInside(GUNSHOOT_ID)
                        && RiftSessionService.isInside(marked))
                // Control Expert stun (ControlExpertStunPayloadGuardMixin). / 控场专家眩晕。
                || blocked(() -> ControlExpertStunRules.isBlockedPayload(GUNSHOOT_ID)
                        && ControlExpertStun.isStunned(marked))
                // Taotie head daze (TaotieHeadDazePayloadGuardMixin). / 饕餮头颅眩晕。
                || blocked(() -> TaotieHeadRules.isDazeBlockedPayload(GUNSHOOT_ID)
                        && TaotieHeadDaze.isDazed(marked))
                // Engineer capture stun and Jester Moment freeze (EngineerStunPayloadGuardMixin, the daze list).
                // 工程师捕捉定身与小丑时刻定身（其拦截使用眩晕名单）。
                || blocked(() -> TaotieHeadRules.isDazeBlockedPayload(GUNSHOOT_ID)
                        && EngineerStunnedPlayerComponent.KEY.get(marked).isStunned())
                // Seeker remote view (SeekerSessionPayloadGuardMixin). / 搜寻者遥控视角。
                || blocked(() -> SeekerRemoteRules.isBlockedWhileViewing(GUNSHOOT_ID)
                        && SeekerRemoteSessionService.isLocked(marked))
                // Black Raven crow body (BlackRavenCrowBodyPayloadGuardMixin). / 黑羽鸦化鸦本体。
                || blocked(() -> BlackRavenCrowBodyGuards.blocksPayloadInCrowForm(GUNSHOOT_ID)
                        && BlackRavenCrowForm.isInCrowForm(marked))
                // The Last Escape trait cancels the receiver at HEAD (LastEscapeGunReceiverMixin), which would
                // otherwise spend the use on a shot that never fires. / 脱险词条会在接收器 HEAD 处取消射击，
                // 否则次数会白白耗在一发不会射出的枪上。
                || blocked(() -> SparkTraitsApi.isLastEscapeActive(marked))
                // Knight duel: both duelists' revolvers are sealed (KnightDuelSeal), and the forced shot always fires a
                // revolver. / 骑士决斗：双方的左轮都被封印，而强制开枪始终使用左轮。
                || blocked(() -> KnightDuelSkillLock.isLocked(marked))
                // Kidnapper knockout control: the victim's attack and use keys are locked on its client, so it can
                // never fire. / 绑架者迷药控制：受害者客户端的攻击与使用键被锁定，因此永远无法开枪。
                || blocked(() -> isKidnapped(marked))
                // Handcuffs: the gun receiver refuses a cuffed shooter at HEAD (the registered weapon-action block),
                // which would spend the use on a shot that never fires. / 手铐：枪械接收器在 HEAD 处拒绝被铐的射手
                // （已登记的武器动作封锁），否则次数会白白耗在一发不会射出的枪上。
                || blocked(() -> Handcuffs.isCuffed(marked))
                // Partygoer carry (PartygoerCarriedPayloadGuardMixin drops the daze list, which holds
                // wathe:gunshoot); a pure entity-type check.
                // 派对客扛人（其拦截丢弃包含 wathe:gunshoot 的眩晕名单）；纯实体类型判断。
                || blocked(() -> PartygoerWeaponTarget.isPartygoer(marked.getVehicle()))
                // Remote viewing through another camera (drone, reporter feed, ...). / 借用其他镜头远程观看。
                || blocked(() -> marked.getCameraEntity() != marked)
                // Vendetta pair isolation (ServerPlayNetworkAddonFearMixin), judged on the player the shot would hit.
                // 仇杀配对隔离，按这一枪将会命中的玩家判定。
                || blocked(() -> VendettaTargetingPacketGuard.shouldBlock(marked,
                        new GunShootPayload(forcedShotTargetId(marked))));
    }

    /**
     * The entity id the forced shot would hit now, from the one shared pick {@link DominatorForcedShotAim#resolve}
     * that {@code DominatorForcedShotService.fireNow} fires on; -1 when nothing is hit.
     * 强制开枪此刻将会命中的实体 id，来自 {@code DominatorForcedShotService.fireNow} 开枪所用的同一选靶
     * {@link DominatorForcedShotAim#resolve}；未命中为 -1。
     */
    static int forcedShotTargetId(ServerPlayerEntity shooter) {
        return DominatorForcedShotAim.resolve(shooter).targetId();
    }

    private static boolean isKidnapped(ServerPlayerEntity player) {
        return KidnapperControlComponent.KEY.get(player).isControlled();
    }

    private static boolean blocked(BooleanSupplier check) {
        try {
            return check.getAsBoolean();
        } catch (RuntimeException | LinkageError failure) {
            // A failing check must never let a guarded player be forced to shoot. / 失败的检查绝不能让受保护的玩家被强制开枪。
            if (FAILURE_LOGGED.compareAndSet(false, true)) {
                SparkDLC.LOGGER.warn("Dominator release check failed; refusing the forced shot", failure);
            }
            return true;
        }
    }
}
