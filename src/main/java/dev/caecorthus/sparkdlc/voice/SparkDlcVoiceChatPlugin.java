package dev.caecorthus.sparkdlc.voice;

import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.LocationalSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PacketEvent;
import de.maxhenkel.voicechat.api.events.SoundPacketEvent;
import de.maxhenkel.voicechat.api.events.StaticSoundPacketEvent;
import de.maxhenkel.voicechat.api.packets.EntitySoundPacket;
import de.maxhenkel.voicechat.api.packets.Packet;
import de.maxhenkel.voicechat.api.packets.SoundPacket;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComms;
import dev.caecorthus.sparkdlc.item.noose.NooseService;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelRules;
import dev.caecorthus.sparkdlc.role.civilian.reporter.ReporterCommunicationComponent;
import dev.caecorthus.sparkdlc.role.civilian.reporter.ReporterCommunicationManager;
import dev.caecorthus.sparkdlc.role.civilian.reporter.ReporterCommunicationService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowForm;
import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperControlComponent;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphMarkPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphlingService;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaConversionService;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurRules;
import dev.caecorthus.sparkdlc.role.neutral.cat.SchrodingersCatService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanFeignService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanMomentService;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendFeignService;
import dev.caecorthus.sparkdlc.role.neutral.jester.JesterMomentService;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithCommunicationPolicy;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.caecorthus.sparkdlc.role.witch.curser.CurserFeatureService;
import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.session.RiftSessionService;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionTraitService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.compat.TrainVoicePlugin;
import dev.doctor4t.wathe.game.GameFunctions;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The one Simple Voice Chat plugin of the mod ({@code voicechat} in {@code fabric.mod.json}). It replaces three
 * plugins, and {@link #registerEvents} registers their handlers in the order and with the priorities they had:
 * Simple Voice Chat sorts the handlers of an event by priority with a stable sort, so handlers of equal priority run
 * in registration order, which used to be plugin order (role kits, traits, the mod's own roles) and is now the order
 * of the calls below. The plugin id is only printed in Simple Voice Chat's log; nothing is saved under it.
 *
 * <p>Role kits: the Morphling serum voice disguise, the Reporter's relays, and the mute of the Jester's moment
 * (a T-Virus-revived Pathogen has spoken again since 2026-12-13). Traits: the two-way mute of a Depression psycho.
 * The mod's own roles: the Wraith life-cycle voice rules, the mutes of players who play dead or are hidden, the
 * Saboteur's faction voice, the Blind's lowest-priority voice perception, and on a physical client the Holy Flash and
 * BEAR hearing filters ({@link ClientVoiceReceivers}). Appended since: the time stop's mute, the silence and
 * private relay of a self-select opening ({@link #registerSelfSelectVoiceRules}), and the dead channel a player
 * Remilia marked does not hear ({@link #registerRemiliaHoldVoiceRules}).</p>
 *
 * 本模组唯一的 Simple Voice Chat 插件（{@code fabric.mod.json} 的 {@code voicechat}）。它取代了三个插件，
 * {@link #registerEvents} 按它们原有的顺序与优先级注册各处理器：Simple Voice Chat 用稳定排序按优先级排列同一事件的处理器，
 * 因此同优先级的处理器按注册顺序执行；该顺序原先是插件顺序（职业套件、词条、本模组自有职业），现在就是下面调用的顺序。
 * 插件 id 只出现在 Simple Voice Chat 的日志里，没有任何数据以它为名保存。
 *
 * <p>职业套件：变形试剂的语音伪装、记者的转发，以及小丑时刻的静音（被 T病毒复活的病原体自 2026-12-13 起可以说话）。词条：抑郁疯魔期间的双向静音。
 * 本模组自有职业：冤魂生命周期各阶段的语音规则、装死或隐藏玩家的静音、破坏者的阵营语音、盲人最低优先级的语音感知，
 * 以及物理客户端上的圣光弹与 BEAR 听力滤波（{@link ClientVoiceReceivers}）。此后追加：时停的静音，自选局开局阶段的沉默与
 * 私密转发（{@link #registerSelfSelectVoiceRules}），以及被蕾米莉亚标记的玩家听不到的死亡频道
 * （{@link #registerRemiliaHoldVoiceRules}）。</p>
 *
 * <p>变形试剂的语音伪装规则分两段：
 * 1. 正在试剂变形成别人的玩家，自己的麦克风包直接取消，避免“外观像 B、声音却从 A 本体发出”。
 * 2. 被采样目标 B 说话时，复制一份同样的语音数据，但把声源实体改成所有正在变成 B 的玩家 A。
 * 这样 B 的原始语音仍然保留，同时 A 附近的玩家也会听见“从 A 身上传来的 B 声音”。</p>
 *
 * <p>小丑时刻：被触发时刻的小丑从中枪起到时刻结束既不能说话也听不到（见 {@link JesterMomentService#isVoiceBlocked}）。</p>
 */
public final class SparkDlcVoiceChatPlugin implements VoicechatPlugin {
    /** Server API, kept so gameplay code can drop a revived player out of its group. / 服务端 API，供玩法代码把复活的玩家移出语音分组。 */
    private static volatile de.maxhenkel.voicechat.api.VoicechatApi api;

    @Override
    public void initialize(de.maxhenkel.voicechat.api.VoicechatApi api) {
        SparkDlcVoiceChatPlugin.api = api;
        FerrymanMomentService.installVoiceGroupReset(SparkDlcVoiceChatPlugin::leaveAllGroups);
        VoicechatPlugin.super.initialize(api);
    }

    /**
     * Removes the player from every voice group (a revived Lost Soul must not keep the dead channel). Fails soft: an
     * absent connection or an older API just leaves the group state alone.
     * 把玩家移出所有语音分组（复活的迷失灵魂不能继续待在死者频道）。失败即降级：连接不存在或旧版 API 时不改动分组状态。
     */
    private static void leaveAllGroups(net.minecraft.server.network.ServerPlayerEntity player) {
        if (!(api instanceof de.maxhenkel.voicechat.api.VoicechatServerApi serverApi)) {
            return;
        }
        de.maxhenkel.voicechat.api.VoicechatConnection connection = serverApi.getConnectionOf(player.getUuid());
        if (connection == null || !connection.isInGroup()) {
            return;
        }
        connection.setGroup(null);
    }

    @Override
    public String getPluginId() {
        return SparkDLC.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registerRoleKitVoiceRules(registration);
        registerTraitVoiceRules(registration);
        registerOwnRoleVoiceRules(registration);
        // Speaking-player HUD, appended last: lowest-priority observers that never cancel, so no earlier handler moves.
        // 说话玩家列表，追加在最后：最低优先级且从不取消的观察者，因此更早的处理器位置都不变。
        dev.caecorthus.sparkdlc.voice.hud.SpeakerVoiceObserver.register(registration);
        ClientVoiceReceivers.registerSpeakerHudOnClient(registration);
        registerTimeStopVoiceRules(registration);
        registerSelfSelectVoiceRules(registration);
        registerRemiliaHoldVoiceRules(registration);
        VoicechatPlugin.super.registerEvents(registration);
    }

    /**
     * Remilia's mark (owner 2026-12-16: "无法听到死亡频道的语音，只有拒绝复活后才能…听死亡频道"): until the hold lets go, the
     * marked player hears no dead player, who would tell them who is who before they come back as a servant
     * ({@link RemiliaRules#heldCannotHear}). They stay in Wathe's spectator group, so nothing has to be put back
     * afterwards; they are not muted, and the living near the corpse are still heard. Highest priority and appended
     * after every earlier handler, which all keep their place (equal-priority handlers only cancel). Voice thread: the
     * component flag is all that is read of the hold ({@link RemiliaConversionService#isCutOff}).
     * 蕾米莉亚的标记（所有者 2026-12-16：“无法听到死亡频道的语音，只有拒绝复活后才能…听死亡频道”）：固定解除之前，被标记的玩家听不到
     * 任何死者说话，否则死者会在他作为仆从回来之前告诉他谁是什么身份（{@link RemiliaRules#heldCannotHear}）。他仍留在 Wathe 的旁观者
     * 群组里，因此事后无需恢复任何东西；他不会被静音，尸体附近存活玩家的声音也照常听得到。最高优先级，追加在所有更早的处理器之后，
     * 它们的位置都不变（同优先级的处理器都只做取消）。语音线程：关于固定只读取组件标记（{@link RemiliaConversionService#isCutOff}）。
     */
    private void registerRemiliaHoldVoiceRules(EventRegistration registration) {
        registration.registerEvent(EntitySoundPacketEvent.class, this::blockRemiliaHeldListener, Integer.MAX_VALUE);
        registration.registerEvent(LocationalSoundPacketEvent.class, this::blockRemiliaHeldListener, Integer.MAX_VALUE);
        registration.registerEvent(StaticSoundPacketEvent.class, this::blockRemiliaHeldListener, Integer.MAX_VALUE);
    }

    private <T extends Packet> void blockRemiliaHeldListener(SoundPacketEvent<T> event) {
        ServerPlayerEntity listener = resolveServerPlayer(event.getReceiverConnection());
        if (listener == null || !RemiliaConversionService.isCutOff(listener)) {
            return;
        }
        // A packet that names no online player (another plugin's audio) is nobody dead speaking.
        // 没有指明任何在线玩家的语音包（其他插件的音频）不是死者在说话。
        ServerPlayerEntity speaker = soundPacketSpeaker(event, listener);
        if (RemiliaRules.heldCannotHear(true, SoundPacketEvent.SOURCE_GROUP.equals(event.getSource()),
                speaker == null || GameFunctions.isPlayerPlayingAndAlive(speaker))) {
            event.cancel();
        }
    }

    /**
     * The opening of a self-select round (owner 2026-12-14; rules in {@link SelfSelectComms}). No Simple Voice Chat
     * group is involved: Wathe clears the group of every player inside the play area once a second while STARTING,
     * and the mod tells every client who shares a group, which would give the Witch faction and Team Jiahao away.
     * <p>
     * (1) A participant's microphone never takes its ordinary route: the event is cancelled, and Simple Voice Chat
     * stops dispatching a cancelled event, so no proximity or group packet is made and no handler of a lower priority
     * runs (the Morphling and Reporter relays below, NoellesRoles' handlers, Wathe's walkie-talkie, the Blind's
     * perception; all of them are registered at a priority below this one). The handlers of the same
     * priority registered before it (Jester moment, Depression, the play-dead mutes, time stop) only cancel, and a
     * voice they cancelled is not relayed either. (2) A talk-group member's packet is relayed, on the voice thread it
     * arrived on, as a static (non-positional) packet to each other member of the same group whose voice chat is
     * connected and not switched off ({@link #canReceiveVoice}): never back to the speaker, never to anybody else.
     * (3) Every voice packet on its way to one listener, the relay included and whoever built it, passes
     * {@link SelfSelectComms#mayHear}: a participant hears only their own talk group, and nobody else hears a
     * participant. A player the opening does not concern is touched by none of the three among their own kind.
     * 自选局的开局阶段（所有者 2026-12-14；规则见 {@link SelfSelectComms}）。不涉及任何 Simple Voice Chat 群组：STARTING 期间
     * Wathe 每秒清除游玩区域内每名玩家的群组，而该模组会把“谁与谁同组”告诉所有客户端，这会暴露魔女阵营与嘉豪阵营。
     * （1）参与者的麦克风从不走常规路由：事件被取消，而 Simple Voice Chat 不再分发已取消的事件，因此不会产生近距离或群组语音包，
     * 更低优先级的处理器也都不会运行（下方的变形与记者转发、NoellesRoles 的处理器、Wathe 对讲机、盲人感知；它们的
     * 优先级都低于此处）。同优先级且更早注册的处理器（小丑时刻、抑郁、装死静音、时停）都只做取消，被它们取消的声音同样不会被转发。
     * （2）可交流分组成员的语音包在其到达的语音线程上，以静态（无位置）语音包转发给同组中每一名语音已连接且未关闭的其他成员
     * （{@link #canReceiveVoice}）：绝不回发给说话者，也绝不发给其他任何人。（3）每个发往某名听者的语音包（包括上述转发，无论由谁构造）都经过
     * {@link SelfSelectComms#mayHear}：参与者只能听到自己的可交流分组，其他任何人都听不到参与者。与开局阶段无关的玩家彼此之间
     * 不受这三条中任何一条影响。
     */
    private void registerSelfSelectVoiceRules(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::relaySelfSelectSpeaker, Integer.MAX_VALUE);
        registration.registerEvent(EntitySoundPacketEvent.class, this::blockSelfSelectListener, Integer.MAX_VALUE);
        registration.registerEvent(LocationalSoundPacketEvent.class, this::blockSelfSelectListener, Integer.MAX_VALUE);
        registration.registerEvent(StaticSoundPacketEvent.class, this::blockSelfSelectListener, Integer.MAX_VALUE);
        // Client half, appended last: lowest-priority observers that never cancel (who of the faction is talking).
        // 客户端部分，追加在最后：最低优先级且从不取消的观察者（本阵营谁在说话）。
        ClientVoiceReceivers.registerSelfSelectTalkersOnClient(registration);
    }

    // Package-private for the game test of the relay; nothing else calls it. / 包内可见，供转发的游戏测试调用；别处不调用。
    void relaySelfSelectSpeaker(MicrophonePacketEvent event) {
        UUID speaker = playerUuid(event.getSenderConnection());
        if (!SelfSelectComms.isParticipant(speaker)) {
            return;
        }
        event.cancel();
        Set<UUID> recipients = SelfSelectComms.voiceRecipients(speaker);
        if (recipients.isEmpty()) {
            return;
        }
        VoicechatServerApi api = event.getVoicechat();
        StaticSoundPacket relayed = null;
        for (UUID recipient : recipients) {
            // Looked up once per packet: a connection object is a snapshot of the player's voice state.
            // 每个包只查询一次：连接对象是该玩家语音状态的一份快照。
            VoicechatConnection connection = api.getConnectionOf(recipient);
            if (!canReceiveVoice(connection)) {
                continue;
            }
            if (relayed == null) {
                // Built from the microphone packet, so it keeps the speaker as its sender: the listener's client
                // plays it at the volume it set for that player, and the per-listener rule below recognises it.
                // Its channel id is the speaker too (never set one here): the listener's client reads who is
                // talking from it (client SelfSelectTalkReceiver).
                // 由麦克风包构造，因此保留说话者作为发送者：听者的客户端按其为该玩家设定的音量播放，下方的逐听者规则也能认出它。
                // 它的频道 id 同样是说话者（这里绝不另行设置）：听者的客户端据此得知谁在说话（客户端 SelfSelectTalkReceiver）。
                relayed = event.getPacket().staticSoundPacketBuilder().build();
            }
            api.sendStaticSoundPacketTo(connection, relayed);
        }
    }

    /**
     * Whether a voice packet can be delivered over this connection. Simple Voice Chat hands out a connection object
     * for every online player it keeps a state for, also one whose voice chat never connected or who switched it
     * off; a packet submitted for those still runs every plugin's sound-packet listeners before it is thrown away.
     * 语音包能否通过这条连接送达。Simple Voice Chat 会为它保有状态的每名在线玩家给出连接对象，包括语音从未连上或已关闭语音的
     * 玩家；为这些玩家提交的语音包在被丢弃之前，仍会先跑一遍所有插件的语音包监听器。
     */
    private static boolean canReceiveVoice(@Nullable VoicechatConnection connection) {
        return connection != null && connection.isConnected() && !connection.isDisabled();
    }

    private <T extends Packet> void blockSelfSelectListener(SoundPacketEvent<T> event) {
        if (!SelfSelectComms.isOpen()) {
            return;
        }
        // A packet sent through the API (this plugin's relay, or another plugin's) has no sender connection; it still
        // names the speaker. / 通过 API 发送的语音包（本插件的转发或其他插件的）没有发送者连接；其数据包仍带有说话者。
        UUID speaker = playerUuid(event.getSenderConnection());
        if (speaker == null) {
            speaker = soundPacket(event).getSender();
        }
        if (!SelfSelectComms.mayHear(speaker, playerUuid(event.getReceiverConnection()))) {
            event.cancel();
        }
    }

    private static @Nullable UUID playerUuid(@Nullable VoicechatConnection connection) {
        return connection == null || connection.getPlayer() == null ? null : connection.getPlayer().getUuid();
    }

    /**
     * Time stop (2026-12-08, StarRailExpress' voice plugin): a frozen player neither speaks nor hears. Highest priority
     * like the other mutes, so a frozen voice never reaches Wathe's walkie-talkie relay or any other relay; appended
     * after every earlier handler, which all keep their place (equal-priority handlers only cancel).
     * 时停（2026-12-08，参照 StarRailExpress 的语音插件）：被冻结的玩家既不能说话也听不见。与其他静音一样使用最高优先级，被冻结者的
     * 声音不会进入 Wathe 对讲机或任何转发；追加在所有更早的处理器之后，它们的位置都不变（同优先级的处理器都只做取消）。
     */
    private void registerTimeStopVoiceRules(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::blockFrozenSpeaker, Integer.MAX_VALUE);
        registration.registerEvent(EntitySoundPacketEvent.class, this::blockFrozenListener, Integer.MAX_VALUE);
        registration.registerEvent(LocationalSoundPacketEvent.class, this::blockFrozenListener, Integer.MAX_VALUE);
        registration.registerEvent(StaticSoundPacketEvent.class, this::blockFrozenListener, Integer.MAX_VALUE);
    }

    private void blockFrozenSpeaker(MicrophonePacketEvent event) {
        if (TimeStopService.isFrozen(resolveServerPlayer(event.getSenderConnection()))) {
            event.cancel();
        }
    }

    private void blockFrozenListener(PacketEvent<?> event) {
        if (TimeStopService.isFrozen(resolveServerPlayer(event.getReceiverConnection()))) {
            event.cancel();
        }
    }

    /** Jester moment, Morphling disguise and Reporter relays. / 小丑时刻、变形伪装与记者转发。 */
    private void registerRoleKitVoiceRules(EventRegistration registration) {
        // Highest priority: Simple Voice Chat stops dispatching once an event is cancelled, so a muted Jester's voice
        // never reaches Wathe's walkie-talkie relay, the Noisemaker broadcast or the morph relay below.
        // 最高优先级：事件被取消后 Simple Voice Chat 不再分发，因此静音小丑的声音不会进入 Wathe 对讲机、喧哗者广播或下方的伪装转发。
        registration.registerEvent(MicrophonePacketEvent.class, this::blockJesterMomentSpeaker, Integer.MAX_VALUE);
        // Every server-to-client voice packet, including relays other plugins build, passes these per-listener events.
        // 每个服务端发往客户端的语音包（包括其他插件构造的转发）都会经过这些逐接收者事件。
        registration.registerEvent(EntitySoundPacketEvent.class, this::blockJesterMomentListener, Integer.MAX_VALUE);
        registration.registerEvent(LocationalSoundPacketEvent.class, this::blockJesterMomentListener, Integer.MAX_VALUE);
        registration.registerEvent(StaticSoundPacketEvent.class, this::blockJesterMomentListener, Integer.MAX_VALUE);
        registration.registerEvent(MicrophonePacketEvent.class, this::handleMicrophonePacket);
    }

    /** Depression psycho silence. / 抑郁疯魔期间的静音。 */
    private void registerTraitVoiceRules(EventRegistration registration) {
        // Cancel before Wathe can relay walkie-talkie audio manually.
        // 必须先于 Wathe 取消事件，避免对讲机绕过抑郁疯魔的静音。
        registration.registerEvent(
                MicrophonePacketEvent.class,
                this::blockDepressionSpeaker,
                Integer.MAX_VALUE
        );
        registration.registerEvent(EntitySoundPacketEvent.class, this::blockDepressionListener);
        registration.registerEvent(LocationalSoundPacketEvent.class, this::blockDepressionListener);
    }

    /** Wraith rules, play-dead mutes, Saboteur voice, Blind perception, client filters. / 冤魂规则、装死静音、破坏者语音、盲人感知与客户端滤波。 */
    private void registerOwnRoleVoiceRules(EventRegistration registration) {
        registration.registerEvent(
                MicrophonePacketEvent.class,
                this::blockWraithSpeaker,
                Integer.MAX_VALUE
        );
        /*
         * 必须在声音包阶段过滤，而不能在这里直接取消已晋升身份的麦克风事件：
         * Wind Spirit、Vendetta、Curser 和 Saboteur 的对讲机功能依赖 Wathe
         * TrainVoicePlugin 继续收到 MicrophonePacketEvent。
         *
         * 三类声音包都要过滤，因为原生近距离语音、实体语音和插件转发的对讲机
         * 可能走不同的包类型。
         */
        registration.registerEvent(EntitySoundPacketEvent.class, this::blockRestrictedRecipient, Integer.MAX_VALUE);
        registration.registerEvent(LocationalSoundPacketEvent.class, this::blockRestrictedRecipient, Integer.MAX_VALUE);
        registration.registerEvent(StaticSoundPacketEvent.class, this::blockRestrictedRecipient, Integer.MAX_VALUE);
        // Lowest priority: the Blind only perceives speakers that no listener muted. / 最低优先级：盲人只感知未被静音的说话者。
        registration.registerEvent(
                MicrophonePacketEvent.class,
                BlindVoicePerceptionListener::onMicrophonePacket,
                Integer.MIN_VALUE
        );
        // Physical client only: Holy Flash muffles incoming voice; a no-op on dedicated servers.
        // 仅物理客户端：圣光弹压低传入语音；专用服务器上不做任何事。
        ClientVoiceReceivers.registerHolyFlashOnClient(registration);
        // Physical client only, after Holy Flash so both compose: BEAR hearing scales incoming voice (H7).
        // 仅物理客户端，排在圣光弹之后以便二者相乘：BEAR 听力缩放传入语音（H7）。
        ClientVoiceReceivers.registerBearHearingOnClient(registration);
    }


    private void blockJesterMomentSpeaker(MicrophonePacketEvent event) {
        if (JesterMomentService.isVoiceBlocked(resolveServerPlayer(event.getSenderConnection()))) {
            event.cancel();
        }
    }

    private void blockJesterMomentListener(PacketEvent<?> event) {
        if (JesterMomentService.isVoiceBlocked(resolveServerPlayer(event.getReceiverConnection()))) {
            event.cancel();
        }
    }

    private void handleMicrophonePacket(MicrophonePacketEvent event) {
        VoicechatServerApi api = event.getVoicechat();
        ServerPlayerEntity sender = resolveServerPlayer(event.getSenderConnection());
        if (sender == null) {
            return;
        }

        MorphMarkPlayerComponent senderMark = MorphMarkPlayerComponent.KEY.get(sender);
        if (senderMark.isActive()) {
            // 伪装者自己的声音不应该按真实身份播出；真正的“伪装声音”由被采样目标说话时转发。
            event.cancel();
            return;
        }

        /*
         * 记者通讯是“额外复制一份语音”的能力，不能被变形怪的伪装列表早退挡住。
         * 因此先无条件尝试记者转发，再继续处理可能存在的变形伪装转发。
         */
        relayReporterCommunicationVoice(api, event, sender);

        List<ServerPlayerEntity> disguisedPlayers = MorphlingService.findActivePlayersDisguisedAs(sender);
        for (ServerPlayerEntity disguisedPlayer : disguisedPlayers) {
            relayVoiceAsDisguisedPlayer(api, event, sender, disguisedPlayer);
        }
    }

    private void relayVoiceAsDisguisedPlayer(
            VoicechatServerApi api,
            MicrophonePacketEvent event,
            ServerPlayerEntity originalSpeaker,
            ServerPlayerEntity disguisedPlayer
    ) {
        EntitySoundPacket.Builder<?> builder = event.getPacket()
                .entitySoundPacketBuilder()
                .entityUuid(disguisedPlayer.getUuid())
                .whispering(event.getPacket().isWhispering())
                .distance((float) api.getVoiceChatDistance());

        /*
         * simple-voice-chat 2.6.x 的公开 entityUuid(...) 在部分路径里不会真正改到底层 sender。
         * 参考 NoellesRoles 自改版的处理，这里在 build 前同步修正 builder 内部 sender/channelId，
         * 确保客户端看到的声源实体、说话图标和空间位置都落到伪装者 A 身上。
         */
        if (!retargetEntitySoundBuilder(
                builder,
                getMorphVoiceChannelId(originalSpeaker, disguisedPlayer),
                disguisedPlayer.getUuid()
        )) {
            return;
        }

        EntitySoundPacket redirectedPacket = builder.build();
        for (ServerPlayerEntity recipient : originalSpeaker.getServer().getPlayerManager().getPlayerList()) {
            VoicechatConnection connection = api.getConnectionOf(recipient.getUuid());
            if (connection != null) {
                // 不跳过原说话者 B：如果 B 在 A 的声音范围内，也能听见自己被 A “复读”的那份伪装语音。
                api.sendEntitySoundPacketTo(connection, redirectedPacket);
            }
        }
    }

    private UUID getMorphVoiceChannelId(ServerPlayerEntity originalSpeaker, ServerPlayerEntity disguisedPlayer) {
        return UUID.nameUUIDFromBytes(
                (SparkDLC.MOD_ID + ":morph_voice:" + originalSpeaker.getUuid() + ":" + disguisedPlayer.getUuid())
                        .getBytes(StandardCharsets.UTF_8)
        );
    }

    private void relayReporterCommunicationVoice(
            VoicechatServerApi api,
            MicrophonePacketEvent event,
            ServerPlayerEntity sender
    ) {
        if (!ReporterCommunicationService.isCommunicableEndpoint(sender)) {
            return;
        }

        /*
         * 记者通讯的语音要求是“远距离也能直接听到”，并且需要让饕餮肚子里的人
         * 在被接线/广播时越过胃部语音隔离。StaticSoundPacket 不绑定世界位置，
         * 手动发给目标连接即可，正好复刻自改版接线员的无距离衰减效果。
         */
        StaticSoundPacket redirectedPacket = null;
        int broadcasts = 0;
        for (ServerPlayerEntity possibleReporter : sender.getServer().getPlayerManager().getPlayerList()) {
            ReporterCommunicationComponent component = ReporterCommunicationComponent.KEY.get(possibleReporter);
            // Deliver connections first, then one broadcast per matching interview, even when several overlap.
            // 先接线，再按命中的采访次数广播；多名记者同时采访同一人时也不合并。
            if (component.hasActiveBroadcast() && sender.getUuid().equals(component.getBroadcastTarget())) {
                broadcasts++;
            }
            ReporterCommunicationManager.UUIDPair pair = ReporterCommunicationManager.getConnectionPair(component);
            if (pair == null) {
                continue;
            }

            UUID recipientUuid = null;
            if (sender.getUuid().equals(pair.first())) {
                recipientUuid = pair.second();
            } else if (sender.getUuid().equals(pair.second())) {
                recipientUuid = pair.first();
            }

            if (recipientUuid == null) {
                continue;
            }

            ServerPlayerEntity recipient = sender.getServer().getPlayerManager().getPlayer(recipientUuid);
            if (!ReporterCommunicationService.isCommunicableEndpoint(recipient)) {
                continue;
            }

            VoicechatConnection connection = api.getConnectionOf(recipientUuid);
            if (connection != null) {
                if (redirectedPacket == null) {
                    redirectedPacket = event.getPacket().staticSoundPacketBuilder().build();
                }
                api.sendStaticSoundPacketTo(connection, redirectedPacket);
            }
        }
        if (broadcasts > 0) {
            if (redirectedPacket == null) {
                redirectedPacket = event.getPacket().staticSoundPacketBuilder().build();
            }
            for (int i = 0; i < broadcasts; i++) {
                relayReporterBroadcastVoice(api, sender, redirectedPacket);
            }
        }
    }

    private void relayReporterBroadcastVoice(
            VoicechatServerApi api,
            ServerPlayerEntity sender,
            StaticSoundPacket redirectedPacket
    ) {
        for (ServerPlayerEntity recipient : sender.getServer().getPlayerManager().getPlayerList()) {
            if (recipient.getUuid().equals(sender.getUuid())) {
                continue;
            }
            // 广播采访按需求覆盖所有本局在线玩家，不按存活状态过滤。
            if (!ReporterCommunicationService.isInGameOnlinePlayer(sender, recipient)) {
                continue;
            }
            VoicechatConnection connection = api.getConnectionOf(recipient.getUuid());
            if (connection != null) {
                api.sendStaticSoundPacketTo(connection, redirectedPacket);
            }
        }
    }

    private boolean retargetEntitySoundBuilder(
            EntitySoundPacket.Builder<?> builder,
            UUID channelId,
            UUID senderUuid
    ) {
        try {
            setFieldRecursively(builder, "sender", senderUuid);
            setFieldRecursively(builder, "channelId", channelId);
            return true;
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private void setFieldRecursively(Object instance, String fieldName, Object value) throws ReflectiveOperationException {
        Class<?> type = instance.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.set(instance, value);
                return;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(fieldName);
    }

    private @Nullable ServerPlayerEntity resolveServerPlayer(@Nullable VoicechatConnection connection) {
        if (connection == null || connection.getPlayer() == null || connection.getPlayer().getPlayer() == null) {
            return null;
        }

        Object rawPlayer = connection.getPlayer().getPlayer();
        return rawPlayer instanceof ServerPlayerEntity serverPlayer ? serverPlayer : null;
    }


    private void blockDepressionSpeaker(MicrophonePacketEvent event) {
        if (event.getSenderConnection() == null
                || event.getSenderConnection().getPlayer() == null
                || event.getSenderConnection().getPlayer().getPlayer() == null) {
            return;
        }
        ServerPlayerEntity speaker = (ServerPlayerEntity) event.getSenderConnection().getPlayer().getPlayer();
        if (DepressionTraitService.shouldMuteVoice(speaker)) {
            event.cancel();
        }
    }

    private <T extends Packet> void blockDepressionListener(SoundPacketEvent<T> event) {
        if (event.getReceiverConnection() == null
                || event.getReceiverConnection().getPlayer() == null
                || event.getReceiverConnection().getPlayer().getPlayer() == null) {
            return;
        }
        ServerPlayerEntity listener = (ServerPlayerEntity) event.getReceiverConnection().getPlayer().getPlayer();
        if (DepressionTraitService.shouldMuteVoice(listener)) {
            event.cancel();
        }
    }


    private void blockRestrictedRecipient(SoundPacketEvent<?> event) {
        if (shouldBlockRecipient(event)) {
            event.cancel();
        }
    }

    private boolean shouldBlockRecipient(SoundPacketEvent<?> event) {
        ServerPlayerEntity recipient = player(event.getReceiverConnection());
        if (recipient == null) {
            return false;
        }
        ServerPlayerEntity speaker = soundPacketSpeaker(event, recipient);
        if (RefugeeComponent.blocksDeadVoice(recipient, speaker, SoundPacketEvent.SOURCE_GROUP.equals(event.getSource()))) {
            return true;
        }
        boolean activeWraith = WraithStateService.isActive(recipient);
        boolean speakerActiveWraith = WraithStateService.isActive(speaker);
        // Both policies require an active Wraith, including a promoted Saboteur. Other listeners still run.
        // 两条规则都只涉及激活的冤魂（包括晋升的破坏者）；其他语音监听仍照常执行。
        if (!activeWraith && !speakerActiveWraith) {
            return false;
        }
        if (speaker != null && SaboteurVoiceRules.shouldBlockPacket(speaker, recipient)) {
            return true;
        }
        Role role = GameWorldComponent.KEY.get(recipient.getServerWorld()).getRole(recipient);
        boolean promotedWraith = WraithStateService.isPromoted(recipient);
        boolean guardianAngel = GuardianAngelRules.isGuardianAngel(role);

        /*
         * 未晋升冤魂继续保持完全静音；已晋升身份不再被普通 Wraith 接收限制
         * 拦截。Saboteur 的阵营语音限制已经由 SaboteurVoiceRules 双向处理。
         */
        if (WraithCommunicationPolicy.shouldBlockCommunication(
                activeWraith,
                promotedWraith,
                guardianAngel,
                recipient.isCreative()
        )) {
            return true;
        }

        if (speaker == null || !speakerActiveWraith) {
            return false;
        }

        Role speakerRole = GameWorldComponent.KEY.get(speaker.getServerWorld()).getRole(speaker);
        boolean speakerPromotedWraith = WraithStateService.isPromoted(speaker);
        boolean speakerGuardianAngel = GuardianAngelRules.isGuardianAngel(speakerRole);
        boolean speakerSaboteur = SaboteurRules.isActivePromotedSaboteur(speaker);
        boolean walkieTalkiePacket = isWalkieTalkiePacket(event);
        boolean recipientPlayingAndAlive = GameFunctions.isPlayerPlayingAndAlive(recipient);
        boolean livingWitchFactionRecipient = WitchFactionRules.isGrandWitch(role)
                || WitchFactionRules.isAccompliceLike(role);

        /*
         * 诅咒者是转身后需要继续和存活魔女阵营协作的特殊身份。
         * 这里只给大魔女 / 共犯补一条直通例外，其他存活玩家仍然交给下面的
         * 通用冤魂语音规则处理。
         */
        if (WraithCommunicationPolicy.shouldAllowPromotedCurserVoiceToLivingWitchFaction(
                speakerActiveWraith,
                speakerPromotedWraith,
                CurserFeatureService.isActivePromotedCurser(speaker),
                speaker.isCreative(),
                recipientPlayingAndAlive,
                livingWitchFactionRecipient
        )) {
            return false;
        }

        /*
         * 守护天使保留 Wathe 隐藏死者组。它可以向死者组说话，也可以从正常
         * 存活玩家处接收近距离语音，但任何发往正常存活玩家的声音包都必须取消。
         * 这里包含对讲机包，解决 Wathe 手动复制语音绕过分组的问题。
         */
        if (WraithCommunicationPolicy.shouldBlockGuardianAngelVoiceToLiving(
                speakerActiveWraith,
                speakerPromotedWraith,
                speakerGuardianAngel,
                recipientPlayingAndAlive
        )) {
            return true;
        }

        /*
         * 风精灵、仇杀客和诅咒者可以继续使用对讲机，但普通近距离语音不能
         * 被正常存活玩家听到。不能取消麦克风事件，否则 Wathe 的对讲机转发
         * 也会一起失效，所以只在最终声音包阶段屏蔽。
         */
        return WraithCommunicationPolicy.shouldBlockPromotedCivilianVoiceToLiving(
                speakerActiveWraith,
                speakerPromotedWraith,
                speakerGuardianAngel,
                speakerSaboteur,
                speaker.isCreative(),
                walkieTalkiePacket,
                recipientPlayingAndAlive
        );
    }

    private void blockWraithSpeaker(MicrophonePacketEvent event) {
        if (event.getSenderConnection() == null
                || event.getSenderConnection().getPlayer() == null
                || event.getSenderConnection().getPlayer().getPlayer() == null) {
            return;
        }
        ServerPlayerEntity speaker = (ServerPlayerEntity) event.getSenderConnection().getPlayer().getPlayer();
        if (KidnapperControlComponent.KEY.get(speaker).isControlled()
                && GameFunctions.isPlayerAliveAndSurvival(speaker)) {
            // 迷药控制期间目标黑屏且无法主动行动；语音也必须在同一入口静音，避免报点破坏劫持效果。
            event.cancel();
            return;
        }
        if (FiendFeignService.isFeigning(speaker)) {
            // A feigning Fiend plays dead: muted but still hears, and never joins the dead players' group.
            // 假死的魔人在装死：被静音但仍能听见，也从不加入死者语音组。
            event.cancel();
            return;
        }
        if (FerrymanFeignService.isFeigning(speaker)) {
            // A player feigning before the Charon plays dead too: muted but still hears, like a feigning Fiend.
            // 在卡戎面前假死的玩家同样在装死：被静音但仍能听见，与假死的魔人相同。
            event.cancel();
            return;
        }
        if (FeigningVictims.isFeigned(speaker)) {
            // A fake-dead victim of 二阶堂希罗 lies dead to everyone: muted but still hears, and it joins the dead
            // players' group only when the death becomes real.
            // 二阶堂希罗的假死受害者在所有人眼中已经死亡：被静默但仍能听见，只有死亡成真时才加入死者语音组。
            event.cancel();
            return;
        }
        if (SchrodingersCatService.isSpectre(speaker)) {
            // A Schrödinger's Cat in its 3 s spectre is a living spectator: muted but still hears, like a feigning
            // Fiend. / 处于 3 秒幽魂阶段的薛定谔之猫是活着的旁观者：被静音但仍能听见，与假死的魔人相同。
            event.cancel();
            return;
        }
        if (RiftSessionService.isInside(speaker)) {
            // Rift Gate occupants are muted but still hear (plan §6.6): no voice may leak from a gate, and the NR
            // Paranoid would otherwise hear them as non-swallowed spectators.
            // 裂隙门内的玩家被静音但仍能听见（plan §6.6）：门口不得传出人声，否则 NR 偏执杀手会把他们当作未被吞的旁观者听到。
            event.cancel();
            return;
        }
        if (NooseService.isHanged(speaker)) {
            // A player hanged by 二阶堂希罗's Noose is choking: muted but still hears (owner 2026-12-04). The set is
            // concurrent, so this voice thread may read it. / 被二阶堂希罗的套绳吊住的玩家正在窒息：被静音但仍能听见（所有者
            // 2026-12-04）。该集合是并发的，语音线程可以安全读取。
            event.cancel();
            return;
        }
        if (BlackRavenCrowForm.isInCrowForm(speaker)) {
            // A Black Raven in Raven Form is muted but still hears (owner Q6), like a Rift Gate occupant: no voice may
            // leave the hidden body. / 化鸦中的黑羽鸦被静音但仍能听见（所有者 Q6），与裂隙门内玩家相同：隐藏的本体不得传出人声。
            event.cancel();
            return;
        }
        if (dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands.isSilenced(speaker)) {
            // 禁止发言 (Decree Mage): a player bound by it is muted but still hears. Cancelled here, at the highest
            // priority, so the voice reaches neither Wathe's walkie-talkie relay nor any later listener.
            // “禁止发言”（律令法师）：被其约束的玩家被静音但仍能听见。在最高优先级的这里取消，声音既不会进入 Wathe 的对讲机转发，
            // 也不会到达任何后续监听器。
            event.cancel();
            return;
        }
        if (dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerSpeech.isMuted(speaker)) {
            // A living Cat Killer cannot speak (owner 2026-12-12): muted but still hears.
            // 存活的猫娘杀手不能说话（所有者 2026-12-12）：被静音但仍能听见。
            event.cancel();
            return;
        }
        Role role = GameWorldComponent.KEY.get(speaker.getServerWorld()).getRole(speaker);
        if (WraithCommunicationPolicy.shouldBlockCommunication(
                WraithStateService.isActive(speaker),
                WraithStateService.isPromoted(speaker),
                GuardianAngelRules.isGuardianAngel(role),
                speaker.isCreative()
        )) {
            // 只有未晋升的普通冤魂在麦克风入口静音；已晋升身份必须放行，
            // 否则 Wathe 无法收到它们的对讲机语音。
            event.cancel();
        }
    }

    private boolean isWalkieTalkiePacket(de.maxhenkel.voicechat.api.events.PacketEvent<?> event) {
        return event instanceof SoundPacketEvent<?> soundPacketEvent
                && TrainVoicePlugin.WALKIE_TALKIE_CATEGORY.equals(
                soundPacket(soundPacketEvent).getCategory()
        );
    }

    /**
     * 优先使用事件提供的发送者连接；Wathe 通过 VoicechatServerApi 手动发送
     * 对讲机包时，部分版本的事件可能没有 senderConnection，因此再从声音包
     * 自带的 sender UUID 解析说话者。
     */
    private ServerPlayerEntity soundPacketSpeaker(
            de.maxhenkel.voicechat.api.events.PacketEvent<?> event,
            ServerPlayerEntity recipient
    ) {
        ServerPlayerEntity speaker = player(event.getSenderConnection());
        if (speaker != null || !(event instanceof SoundPacketEvent<?> soundPacketEvent)
                || recipient.getServer() == null
                || soundPacket(soundPacketEvent).getSender() == null) {
            return speaker;
        }
        return recipient.getServer().getPlayerManager().getPlayer(
                soundPacket(soundPacketEvent).getSender()
        );
    }

    private SoundPacket soundPacket(SoundPacketEvent<?> event) {
        /*
         * voicechat-api 的 SoundPacketEvent 泛型上界是基础 Packet；
         * 三类服务端声音事件的运行时包统一实现 SoundPacket。
         */
        return (SoundPacket) event.getPacket();
    }

    private ServerPlayerEntity player(de.maxhenkel.voicechat.api.VoicechatConnection connection) {
        if (connection == null || connection.getPlayer() == null
                || !(connection.getPlayer().getPlayer() instanceof ServerPlayerEntity player)) {
            return null;
        }
        return player;
    }
}
