package dev.caecorthus.sparkdlc.role.civilian.prophet;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.net.OpenProphecyS2CPacket;
import dev.caecorthus.sparkdlc.record.AchievementRecords;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent.ProphecyRecord;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetProphecyRules.Verdict;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.skill.WitchSkillUseService;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Server-authoritative Prophecy flow: request → one-shot session → priced confirmation. The client only ever sees the
 * dead players' names and its own owner-synced results; the ledger's cause group and killer never leave the server
 * as identified facts. A correct guess sends only a shuffled shortlist. Prophecy is a role-owned skill and never
 * appears in the Witch inventory skill panel.
 * 服务端权威的预言流程：请求 → 一次性会话 → 付费确认。客户端只会看到死者名字与自己仅同步给拥有者的结果；
 * 猜中后只发送打乱的嫌疑名单，不标出真凶。预言是职业自有技能，绝不出现在魔女背包技能面板。
 */
public final class ProphetProphecyService {
    private static final ProphetProphecySessions SESSIONS = new ProphetProphecySessions();
    private static boolean registered;

    private ProphetProphecyService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> SESSIONS.clear());
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> SESSIONS.clear());
        RoleAssigned.EVENT.register((player, role) -> SESSIONS.invalidate(player.getUuid()));
        ServerDisconnectCleanup.register((player, server) -> SESSIONS.invalidate(player.getUuid()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> SESSIONS.clear());
    }

    /** A living, playing, non-spectating Prophet in an active round. / 处于进行中对局、存活、参与且非旁观的先知。 */
    public static boolean canProphesy(ServerPlayerEntity player) {
        if (player == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && ProphetRules.isProphet(game.getRole(player))
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player)
                && !SparkRoleApi.isWraithRestricted(player);
    }

    /**
     * Opens a session listing every dead participant but the Prophet (owner decision Q3). Opening and cancelling are
     * free: nothing is charged and no cooldown starts here.
     * 打开会话，列出除先知本人外的所有死亡参与者（所有者决定 Q3）。打开与取消都免费：此处不扣费也不进入冷却。
     */
    public static void requestSession(ServerPlayerEntity player) {
        if (!canProphesy(player)) {
            actionBar(player, "unavailable");
            return;
        }
        if (GrandWitchFearService.denyRoleSkillIfFeared(player)) {
            return;
        }
        if (!WitchSkillUseService.checkDedicatedSkillReady(player, ProphetRules.PROPHECY_ID)) {
            return;
        }
        UUID match = currentMatchId();
        if (match == null || !ServerPlayNetworking.canSend(player, OpenProphecyS2CPacket.ID)) {
            actionBar(player, "unavailable");
            return;
        }
        ServerWorld world = player.getServerWorld();
        List<ProphetDeathRecord> dead = ProphetDeathLedger.deadCandidates(world).stream()
                .filter(record -> !record.victim().equals(player.getUuid()))
                .limit(OpenProphecyS2CPacket.MAX_CANDIDATES)
                .toList();
        if (dead.isEmpty()) {
            actionBar(player, "no_dead");
            return;
        }
        Optional<ProphetProphecySessions.Session> session = SESSIONS.open(
                player.getUuid(), match, dead.stream().map(ProphetDeathRecord::victim).toList(), now(player));
        if (session.isEmpty()) {
            return;
        }
        // Drop records made against an earlier death of a now re-dead victim before the screen opens: the owner sync
        // is sent ahead of the session packet, so the screen never shows stale exclusions. Only serials are compared.
        // 在界面打开前删除针对已复活又再次死亡者旧死亡的记录：所有者同步先于会话包发出，界面不会显示过期的排除项。只比较序号。
        Map<UUID, Long> serials = new HashMap<>();
        dead.forEach(record -> serials.put(record.victim(), record.serial()));
        ProphetPlayerComponent.KEY.get(player).forgetStaleProphecies(serials);
        // Names only: the cause group and killer stay in the server ledger. / 只发送名字：死因分组与凶手留在服务端账本。
        List<OpenProphecyS2CPacket.Candidate> candidates = dead.stream()
                .map(record -> new OpenProphecyS2CPacket.Candidate(record.victim(), packetName(record)))
                .toList();
        try {
            ServerPlayNetworking.send(player, new OpenProphecyS2CPacket(session.get().nonce(), candidates));
        } catch (RuntimeException error) {
            SESSIONS.invalidate(player.getUuid());
            throw error;
        }
    }

    /**
     * Consumes the session nonce, re-checks everything the request checked plus the guess itself, records the outcome
     * on the owner-synced component, then charges 50 coins and starts the shared 30 s cooldown. Any refusal, including
     * a write the component rejects, charges nothing and starts no cooldown.
     * 消费会话标识，重新检查请求时的全部条件以及猜测本身，把结果写入仅同步给拥有者的组件，然后扣除 50 金币并启动共享的
     * 30 秒冷却。任何拒绝（包括组件拒绝写入）都不扣费、不进入冷却。
     */
    public static void confirmGuess(ServerPlayerEntity player, UUID nonce, UUID victim, String groupId) {
        Optional<ProphetProphecySessions.Session> session = SESSIONS.consume(
                player.getUuid(), nonce, currentMatchId(), now(player));
        if (session.isEmpty()) {
            actionBar(player, "no_pending");
            return;
        }
        if (!canProphesy(player)) {
            actionBar(player, "unavailable");
            return;
        }
        if (GrandWitchFearService.denyRoleSkillIfFeared(player)) {
            return;
        }
        if (!WitchSkillUseService.checkDedicatedSkillReady(player, ProphetRules.PROPHECY_ID)) {
            return;
        }
        if (victim == null || !session.get().victims().contains(victim)) {
            actionBar(player, "invalid_target");
            return;
        }
        ServerWorld world = player.getServerWorld();
        // Still dead and still in the ledger right now, not just when the session opened.
        // 必须此刻仍处于死亡状态且仍在账本中，而不仅是会话开启时。
        ProphetDeathRecord death = ProphetDeathLedger.deadCandidates(world).stream()
                .filter(record -> record.victim().equals(victim))
                .findFirst()
                .orElse(null);
        ProphetPlayerComponent component = ProphetPlayerComponent.KEY.get(player);
        ProphecyRecord existing = component.prophecy(victim).orElse(null);
        ProphetDeathCauseGroup guess = ProphetDeathCauseGroup.byId(groupId).orElse(null);
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        Verdict verdict = ProphetProphecyRules.evaluate(player.getUuid(), death, existing, guess, shop.getBalance());
        if (!verdict.isGuess()) {
            if (verdict == Verdict.NOT_ENOUGH_MONEY) {
                actionBar(player, verdict.messageKey(), ProphetRules.PROPHECY_COIN_COST);
            } else {
                actionBar(player, verdict.messageKey());
            }
            return;
        }

        // Record first (a stale record for an earlier death is replaced inside the write); charge and cool down only
        // when the record was actually written, e.g. not when the record cap is full.
        // 先记录（针对更早死亡的过期记录在写入时被替换）；只有确实写入后才扣费并进入冷却，例如记录数已达上限时不扣费。
        Text cause = Text.translatable(guess.translationKey());
        int attempt = ProphetProphecyRules.attemptNumber(existing, death);
        Text result;
        boolean recorded;
        if (verdict == Verdict.WRONG) {
            recorded = component.recordWrongGuess(victim, death.victimName(), guess, death.serial());
            result = Text.translatable(verdict.messageKey(), death.victimName(), cause);
        } else {
            String suspects = death.responsible() == null ? null : suspectNames(player, death.responsible());
            recorded = component.recordCorrectGuess(victim, death.victimName(), suspects, death.serial());
            result = suspects == null
                    ? Text.translatable(verdict.messageKey(), death.victimName(), cause)
                    : Text.translatable(verdict.messageKey(), death.victimName(), cause, suspects);
        }
        if (!recorded) {
            actionBar(player, "unavailable");
            return;
        }
        shop.addToBalance(-ProphetRules.PROPHECY_COIN_COST);
        WitchSkillUseService.startDedicatedSkillCooldown(player, ProphetRules.PROPHECY_ID);
        // W11 tracks only the actual culprit, never the decoys. / W11 只记真凶，不记干扰项。
        AchievementRecords.prophecy(player, victim, guess.id(), verdict.isCorrect(), attempt,
                verdict == Verdict.CORRECT_KILLER ? death.responsible() : null);
        // Private chat line and sound: nobody else learns that a Prophecy happened. / 私有聊天与音效：其他人不会得知发生了预言。
        player.sendMessage(result, false);
        if (verdict.isCorrect()) {
            player.playSoundToPlayer(SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 1.0F, 1.0F);
        } else {
            player.playSoundToPlayer(SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.6F, 0.8F);
        }
    }

    private static String suspectNames(ServerPlayerEntity prophet, UUID culprit) {
        ServerWorld world = prophet.getServerWorld();
        Map<UUID, String> names = new HashMap<>();
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (GameFunctions.isPlayerPlayingAndAlive(player)) {
                names.put(player.getUuid(), player.getGameProfile().getName());
            }
        }
        List<UUID> suspects = ProphetProphecyRules.suspects(prophet.getUuid(), culprit, names.keySet(),
                ThreadLocalRandom.current());
        // Wathe keeps dead players' profiles, but they must not count towards the draw.
        // Wathe 保留死者的档案，但抽取名单时不能把死者计入存活人数。
        names.computeIfAbsent(culprit, id -> {
            GameProfile profile = GameWorldComponent.KEY.get(world).getGameProfiles().get(id);
            return profile != null ? profile.getName()
                    : ProphetDeathLedger.get(world, id).map(ProphetDeathRecord::victimName).orElse("?");
        });
        return String.join(", ", suspects.stream().map(names::get).toList());
    }

    private static String packetName(ProphetDeathRecord record) {
        String name = record.victimName();
        if (name == null || name.isBlank()) {
            name = record.victim().toString().substring(0, 8);
        }
        return name.length() > OpenProphecyS2CPacket.MAX_NAME_LENGTH
                ? name.substring(0, OpenProphecyS2CPacket.MAX_NAME_LENGTH) : name;
    }

    private static long now(ServerPlayerEntity player) {
        return player.getServerWorld().getServer().getTicks();
    }

    private static @Nullable UUID currentMatchId() {
        GameRecordManager.MatchRecord match = GameRecordManager.getCurrentMatch();
        return GameRecordManager.hasActiveMatch() && match != null ? match.getMatchId() : null;
    }

    private static void actionBar(ServerPlayerEntity player, String key, Object... arguments) {
        String translationKey = key.startsWith(ProphetProphecyRules.MESSAGE_PREFIX)
                ? key : ProphetProphecyRules.MESSAGE_PREFIX + key;
        player.sendMessage(Text.translatable(translationKey, arguments), true);
    }
}
