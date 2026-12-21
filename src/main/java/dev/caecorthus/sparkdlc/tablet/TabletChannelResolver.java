package dev.caecorthus.sparkdlc.tablet;

import dev.caecorthus.sparkdlc.faction.witch.WitchFactionRoles;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRoundComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.role.civilian.attendant.AttendantRules;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerRules;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerSharedCameras;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoleRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.sabotage.PowerMonitorTabletSnapshots;
import dev.caecorthus.sparkdlc.sabotage.SabotageAccess;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Gathers identity facts for tablet channels from role flags, owner-synced traits, the role-only base faction and the
 * world's team fight round (whether the player has a team there).
 * 从身份标记、同步给本人的天赋、仅由身份决定的基础阵营以及所在世界的团队战对局（玩家在其中是否有队伍）收集平板频道事实。
 *
 * <p>{@link #identityChannels(PlayerEntity)} is side-agnostic (only owner-synced data); the tablet grant
 * ({@code TabletShopService}), links and the server-only live/frozen access all build on it.
 * identityChannels 与端无关（只读取同步给本人的数据）；平板发放、互认与服务端的存活/冻结访问都建立在其之上。</p>
 */
public final class TabletChannelResolver {
    private TabletChannelResolver() {
    }

    public static TabletChannelRules.Facts facts(PlayerEntity player) {
        if (player == null) {
            return new TabletChannelRules.Facts(false, false, false, false, false, false, false, false);
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        boolean hasRole = role != null && role != WatheRoles.NO_ROLE;
        // The team fight round is synced to every client of the world, so this stays side-agnostic like the rest.
        // 团队战对局会同步给该世界的所有客户端，因此这里与其余事实一样与端无关。
        TeamFightRoundComponent teamFight = TeamFightRoundComponent.KEY.get(player.getWorld());
        return new TabletChannelRules.Facts(
                hasRole,
                hasRole && TabletShopRules.isPoliceNetworkRole(role),
                hasRole && role.canUseKiller(),
                hasRole && SparkTraitsApi.hasActiveTrait(player, TraitIds.IMPOSTOR),
                hasRole && SparkTraitsApi.hasActiveTrait(player, TraitIds.CONSCIENCE),
                hasRole && WitchFactionRoles.isWitchFactionRole(role),
                // Real round role only: a disguise (e.g. a Coroner shown as Undercover) never joins the network.
                // 仅看真实局内身份：伪装（如显示为卧底的验尸官）不会加入该网络。
                hasRole && UndercoverRoleRules.isUndercover(role),
                // A team number in a running team fight round; the round is cleared when it is over.
                // 在进行中的团队战对局里拥有队伍编号；对局结束时会被清空。
                hasRole && teamFight.active() && teamFight.teamOf(player) != 0
        );
    }

    public static EnumSet<TabletChannel> identityChannels(PlayerEntity player) {
        return TabletChannelRules.allowed(facts(player));
    }

    /**
     * {@link #identityChannels} without the police channel while the player's tasks are not done
     * ({@link TabletChannelRules#joined}). Server only: the task count is not synced.
     * identityChannels 在玩家任务未做完时去掉义警频道（见 TabletChannelRules.joined）。仅服务端：任务数不会同步。
     */
    private static EnumSet<TabletChannel> joinedChannels(PlayerEntity player) {
        return TabletChannelRules.joined(identityChannels(player),
                TabletWorldComponent.KEY.get(player.getWorld()).completedTasks(player.getUuid()));
    }

    /**
     * Whether the player has joined the police channel (a police-network role or an Impostor, with the tasks done),
     * whatever channel is being viewed and with or without a tablet. Server only; for a living holder it is
     * {@code access(player).isMember(TabletChannel.POLICE)} without that call's bookkeeping.
     * The Seeker's shared cameras ask it ({@code SeekerTargeting.canWatchCameras}).
     * 玩家是否已进入义警频道（义警网络身份或内鬼，且已做完任务），与当前查看的频道及是否持有平板无关。仅服务端；对存活的持有者它
     * 等同于 access(player).isMember(TabletChannel.POLICE)，但不做该调用的记录写入。
     * 搜寻者的共享摄像头据此判断（SeekerTargeting.canWatchCameras）。
     */
    public static boolean isPoliceChannelMember(PlayerEntity player) {
        return joinedChannels(player).contains(TabletChannel.POLICE);
    }

    /**
     * Server-authoritative access for one holder. Resolving it records the alive-time allowed set and persists the
     * chosen selection, so every packet handler and sync pass sees the same channel.
     * 服务端权威的单个持有者访问状态。解析时会记录存活时的允许集合并回写所选频道，保证所有处理器与同步轮次一致。
     *
     * <p>Alive holders use live identity and task count; dead holders are read-only and keep the set frozen at their
     * last alive
     * resolution because traits are cleared at death (a dead Impostor must keep both networks).
     * 存活者使用实时身份与任务数；死亡者只读，并沿用最后一次存活时冻结的集合，因为天赋会在死亡时被清除。</p>
     *
     * <p>{@link #features} are resolved live for alive and dead holders alike; see there for the dead-holder rule.
     * 功能对存活与死亡持有者都实时解析；死亡持有者的规则见 features。</p>
     */
    public static Access access(ServerPlayerEntity player) {
        TabletWorldComponent state = TabletWorldComponent.KEY.get(player.getServerWorld());
        UUID uuid = player.getUuid();
        boolean alive = GameFunctions.isPlayerPlayingAndAlive(player);
        EnumSet<TabletChannel> allowed;
        if (alive) {
            allowed = joinedChannels(player);
            state.freezeAllowedChannels(uuid, allowed);
        } else {
            EnumSet<TabletChannel> frozen = state.frozenAllowedChannels(uuid);
            allowed = frozen != null ? frozen : joinedChannels(player);
        }
        TabletChannel selected = TabletChannelRules.choose(allowed, state.selectedChannel(uuid));
        state.setSelectedChannel(uuid, selected);
        return new Access(allowed, selected, alive, TabletChannelRules.canSend(selected, alive), features(player));
    }

    /**
     * Server-only role-granted sections, independent of channels (a no-signal holder keeps them) and never part of
     * {@link TabletChannelRules.Facts}, so channel membership, links and the police electorate are unaffected.
     * 服务端的身份授予分区，与频道无关（无信号的持有者仍保留），且从不进入 Facts，因此不影响频道成员资格、互认与义警选民。
     *
     * <p>Door log: the REAL round role is Attendant (Wathe keeps the role after death, so a dead Attendant keeps read
     * access like a frozen channel), or a live Coroner disguise as Attendant ({@code CoronerService.afterKill} clears
     * the disguise at death, so it ends there).
     * 房门监控：真实局内身份为乘务员（Wathe 死亡后保留身份，因此死亡的乘务员与冻结频道一样保留只读权限），
     * 或当前伪装成乘务员的验尸官（死亡时 CoronerService.afterKill 会清除伪装，权限随之结束）。</p>
     *
     * <p>Drones: an ALIVE player whose REAL round role is Bomber (a Coroner's Bomber disguise never counts), or any
     * alive player who has a drone of their own ({@code DroneService.holdsDrones}: a carried drone item, a placed drone
     * or a queued return; owner 2026-12-01, a drone works for whoever holds it, and the page is how it is piloted). The
     * page lists only the viewer's own drones. A dead owner's drones are cleaned up, so the section ends with the life.
     * 无人机：真实局内身份为炸弹客且仍存活（验尸官的炸弹客伪装不算），或任何拥有自己的无人机的存活玩家（DroneService.holdsDrones：
     * 随身的无人机物品、已放置的无人机或排队中的归还；所有者 2026-12-01，无人机谁持有谁能用，而驾驶它靠的就是这一页）。页面只列出
     * 查看者自己的无人机。主人死亡后其无人机会被清理，该分区随之结束。</p>
     *
     * <p>Sabotage: an alive player who may sabotage ({@code SabotageAccess}: the killer network by identity, which
     * keeps it independent of the selected channel, so an Impostor viewing the police channel keeps it).
     * 破坏：可以破坏的存活玩家（SabotageAccess：按身份属于杀手网络，因此与所选频道无关，内鬼查看义警频道时仍保留）。</p>
     *
     * <p>Cameras: an alive player who has joined the police channel ({@link #isPoliceChannelMember}, the predicate of
     * {@code SeekerTargeting.canWatchCameras}), while at least one camera this
     * player may view stands in the player's world ({@code SeekerSharedCameras.hasAny}: a camera of an owner on the
     * police channel; one placed by a holder outside the channel never counts). Without a camera there is no section, so a
     * round without a Seeker shows no empty tab and keeps the tab count (and with it the layout mode) it had before.
     * Opening a camera is validated again by the Seeker's session service.
     * 摄像头：已进入义警频道的存活玩家（isPoliceChannelMember，即 SeekerTargeting.canWatchCameras 的谓词），且其所在世界至少立着一台该玩家可以观看的摄像头（SeekerSharedCameras.hasAny：身处义警频道的拥有者的摄像头；
     * 频道之外的持有者放置的摄像头从不计入）。没有摄像头就没有该分区，因此没有搜寻者的
     * 对局不会出现空标签，标签数量（以及随之而定的布局模式）与此前相同。打开摄像头时由搜寻者的会话服务再次校验。</p>
     *
     * <p>Live: an ALIVE player whose REAL round role is 泽渡可可 Koko (a disguise never counts); the page only sends the
     * stream request, which the server validates like her ability key's.
     * 直播：真实局内身份为泽渡可可且仍存活（伪装不算）；该页只发送开播请求，服务端按与她的技能键相同的方式校验。</p>
     *
     * <p>Medical: any player playing and alive in the round while health mode is on, whatever their role, faction or
     * disguise ({@link TabletMedicalShopRules#isOpen}); a purchase is validated again by
     * {@code TabletMedicalShopService.buy}. Health mode off, or the player dead or a spectator (a swallowed player is alive
     * but cannot buy), and the section is gone.
     * 医疗：血量模式开启时局内存活的任何玩家，与职业、阵营或伪装无关（TabletMedicalShopRules.isOpen）；每次购买由
     * TabletMedicalShopService.buy 再次校验。血量模式关闭、玩家死亡或处于旁观（被吞下的玩家仍存活但不能购买）时，该分区随之消失。</p>
     *
     * <p>Power monitor: an ALIVE player whose REAL round role is the Conductor, or a Coroner currently disguised as
     * the Conductor ({@code PowerMonitorTabletSnapshots.hasPowerMonitor}, the door monitor's disguise rule; a Black
     * Raven's disguise gets nothing). The page is read-only.
     * 配电监控：真实局内身份为列车长且仍存活，或当前伪装成列车长的验尸官（PowerMonitorTabletSnapshots.hasPowerMonitor，
     * 与房门监控相同的伪装规则；黑鸦的伪装什么都得不到）。该页只读。</p>
     */
    public static EnumSet<TabletFeature> features(ServerPlayerEntity player) {
        EnumSet<TabletFeature> features = EnumSet.noneOf(TabletFeature.class);
        Role realRole = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (AttendantRules.hasDoorLog(realRole, CoronerService.hasAttendantDisguise(player))) {
            features.add(TabletFeature.DOOR_LOG);
        }
        if (GameFunctions.isPlayerPlayingAndAlive(player)
                && (CoronerRules.isBomber(realRole) || DroneService.holdsDrones(player))) {
            features.add(TabletFeature.DRONE);
        }
        if (SabotageAccess.canUse(player)) {
            features.add(TabletFeature.SABOTAGE);
        }
        if (GameFunctions.isPlayerPlayingAndAlive(player) && isPoliceChannelMember(player)
                && SeekerSharedCameras.hasAny(player)) {
            features.add(TabletFeature.CAMERAS);
        }
        if (KokoRules.isKoko(realRole) && GameFunctions.isPlayerPlayingAndAlive(player)) {
            features.add(TabletFeature.LIVE);
        }
        if (TabletMedicalShopRules.isOpen(HealthModeComponent.isEnabled(player.getWorld()),
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator())) {
            features.add(TabletFeature.MEDICAL);
        }
        if (PowerMonitorTabletSnapshots.hasPowerMonitor(realRole, CoronerService.hasConductorDisguise(player),
                GameFunctions.isPlayerPlayingAndAlive(player))) {
            features.add(TabletFeature.POWER_MONITOR);
        }
        return features;
    }

    /**
     * Resolves each holder once per sync pass so identity lookups scale with holders, not viewers x holders.
     * 每轮同步只解析每个持有者一次，使身份查询随持有者数量线性增长，而非观看者 x 持有者。
     */
    public static Map<UUID, Access> roster(Collection<ServerPlayerEntity> holders) {
        LinkedHashMap<UUID, Access> roster = new LinkedHashMap<>();
        for (ServerPlayerEntity holder : holders) {
            roster.put(holder.getUuid(), access(holder));
        }
        return roster;
    }

    public static Map<UUID, Access> roster(ServerWorld world) {
        return roster(TabletAccess.tabletHolders(world));
    }

    /**
     * @param allowed  networks the holder has joined (push fan-out, member lists, police electorate; the killer member
     *                 list is filtered per viewer by links, and no channel draws member outlines) / 持有者已加入的网络（杀手成员列表还会按查看者的互认状态过滤，且任何频道都不描边成员）
     * @param selected channel currently viewed and posted to; null means no signal / 当前查看与发言的频道，null 表示无信号
     * @param alive    {@code GameFunctions.isPlayerPlayingAndAlive} / 是否局内存活
     * @param canSend  {@link TabletChannelRules#canSend} / 是否可发送聊天
     * @param features {@link TabletChannelResolver#features} granted to the holder, independent of {@code allowed} / 持有者获得的功能，与 allowed 无关
     */
    public record Access(
            EnumSet<TabletChannel> allowed,
            @Nullable TabletChannel selected,
            boolean alive,
            boolean canSend,
            EnumSet<TabletFeature> features
    ) {
        public Access {
            allowed = allowed == null ? EnumSet.noneOf(TabletChannel.class) : EnumSet.copyOf(allowed);
            features = features == null ? EnumSet.noneOf(TabletFeature.class) : EnumSet.copyOf(features);
        }

        @Override
        public EnumSet<TabletChannel> allowed() {
            return EnumSet.copyOf(allowed);
        }

        @Override
        public EnumSet<TabletFeature> features() {
            return EnumSet.copyOf(features);
        }

        public boolean hasFeature(@Nullable TabletFeature feature) {
            return feature != null && features.contains(feature);
        }

        public int featureMask() {
            return TabletFeature.mask(features);
        }

        public boolean isMember(@Nullable TabletChannel channel) {
            return channel != null && allowed.contains(channel);
        }

        public int allowedMask() {
            return TabletChannel.mask(allowed);
        }

        public boolean canSwitchChannels() {
            return allowed.size() > 1;
        }

        /** Meeting and suspect features follow the viewed channel only. / 会议与嫌疑人功能只跟随当前查看的频道。 */
        public boolean viewsMeetingFeatures() {
            return selected != null && selected.hasMeetingFeatures();
        }

        /**
         * Every living member of the police channel is an elector, independent of the viewed channel.
         * 义警频道的每名存活成员都是选民，与当前查看的频道无关。
         */
        public boolean isPoliceElector() {
            return alive && allowed.contains(TabletChannel.POLICE);
        }
    }
}
