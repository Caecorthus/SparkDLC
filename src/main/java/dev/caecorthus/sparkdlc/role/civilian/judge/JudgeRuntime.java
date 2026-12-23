package dev.caecorthus.sparkdlc.role.civilian.judge;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.m16a4.M16A4Item;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.net.OpenJudgeSelectionS2CPacket;
import dev.caecorthus.sparkdlc.record.AchievementRecords;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.ladysnake.cca.api.v3.component.ComponentProvider;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JudgeRuntime {
    private static boolean registered;

    private JudgeRuntime() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                JudgeWorldComponent component = JudgeWorldComponent.KEY.get(world);
                component.sessions().clear();
                component.state().begin(UUID.randomUUID(), game.getAllPlayers());
                JudgeTrainFallAttribution.clearWorld(serverWorld);
                component.sync();
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                clearRound(serverWorld);
            }
        });
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                assignForRole(serverPlayer, role);
            }
        });
        TaskComplete.EVENT.register((player, task) -> JudgeEconomyService.onTaskComplete(player));
        CanSeeMoney.EVENT.register(player -> canJudge(player) ? CanSeeMoney.Result.ALLOW : null);
        // JOIN fires inside PlayerManager#onPlayerConnect before the joiner is added to its world, so a world-wide
        // sync reached only the players already there, whose views a join cannot change; CCA then syncs every world
        // component to the joiner in sendWorldInfo. Only the joiner is synced here.
        // JOIN 在 PlayerManager#onPlayerConnect 中、加入者被加入世界之前触发，因此全世界同步只会发给已在世界中的玩家，
        // 而加入不会改变他们的视图；随后 CCA 在 sendWorldInfo 中把所有世界组件同步给加入者。这里只同步加入者。
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                JudgeWorldComponent.KEY.syncWith(handler.player, (ComponentProvider) handler.player.getServerWorld()));
        ServerDisconnectCleanup.register((player, server) -> {
            for (ServerWorld world : server.getWorlds()) {
                JudgeWorldComponent.KEY.get(world).sessions().invalidate(player.getUuid());
            }
        });
        ServerWorldEvents.UNLOAD.register((server, world) -> clearRound(world));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerWorld world : server.getWorlds()) {
                clearRound(world);
            }
        });
    }

    private static void clearRound(ServerWorld world) {
        JudgeWorldComponent.KEY.get(world).clearRound();
        JudgeTrainFallAttribution.clearWorld(world);
    }

    private static void assignForRole(ServerPlayerEntity player, Role role) {
        JudgeWorldComponent component = JudgeWorldComponent.KEY.get(player.getServerWorld());
        component.sessions().invalidate(player.getUuid());
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        if (JudgeRules.isJudge(role) && game.getGameStatus() == GameWorldComponent.GameStatus.STARTING
                && component.initializeJudge(player.getUuid())) {
            player.giveItemStack(new ItemStack(WatheItems.REVOLVER));
            JudgeEconomyService.initialize(player);
        }
    }

    /**
     * Mid-round entry for a player who becomes a Judge after the round start (Schrödinger's Cat transformation): the
     * same per-player revolver and economy, gated by the same once-per-round {@code initializeJudge} the round start
     * hands out, called once after {@code RoleAssigned}.
     * 对局开始后才成为法官的玩家的中途入口（薛定谔之猫转化）：
     * 与开局相同的个人左轮与经济，受同一个每局一次的 {@code initializeJudge} 约束，在 {@code RoleAssigned} 之后调用一次。
     */
    public static void grantLateLoadout(ServerPlayerEntity player) {
        JudgeWorldComponent component = JudgeWorldComponent.KEY.get(player.getServerWorld());
        if (JudgeRules.isJudge(GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player))
                && component.initializeJudge(player.getUuid())) {
            player.giveItemStack(new ItemStack(WatheItems.REVOLVER));
            JudgeEconomyService.initialize(player);
        }
    }

    static void tick(ServerWorld world, JudgeWorldComponent component) {
        if (GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            if (component.state().active()) {
                clearRound(world);
            }
            return;
        }
        long now = world.getTime();
        if (component.state().expire(now)) {
            component.sync();
        }
        component.sessions().expire(now);
        for (UUID actor : component.sessions().actors()) {
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(actor);
            if (player == null || player.getServerWorld() != world || !canJudge(player)) {
                component.sessions().invalidate(actor);
            }
        }
    }

    public static boolean canJudge(PlayerEntity player) {
        if (player == null || GameWorldComponent.KEY.get(player.getWorld()).getGameStatus()
                != GameWorldComponent.GameStatus.ACTIVE) {
            return false;
        }
        return JudgeRules.isJudge(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))
                && activeParticipant(player) && !SparkRoleApi.isWraithRestricted(player);
    }

    // Playing, survival or adventure; no Wraith or role gate here (canJudge checks the role and Wraith restriction).
    // 在局、生存或冒险模式；此处不检查冤魂与职业（canJudge 自行检查职业与冤魂限制）。
    private static boolean activeParticipant(PlayerEntity player) {
        return RoundParticipants.JUDGE_ACTIVE.test(player);
    }

    // Check the same candidates when opening and confirming, even across a form change.
    // 打开面板和提交审判使用相同规则，期间目标可能切换形态。
    static boolean canSelect(PlayerEntity judge, PlayerEntity target) {
        return target != judge && activeParticipant(target)
                && DirectSkillTargeting.allows(judge, target, DirectSkillTargeting.Selection.VERDICT);
    }

    public static void openSelection(ServerPlayerEntity player) {
        if (!canJudge(player)) {
            message(player, "unavailable");
            return;
        }
        if (GrandWitchFearService.denyRoleSkillIfFeared(player)) {
            return;
        }
        if (!ServerPlayNetworking.canSend(player, OpenJudgeSelectionS2CPacket.ID)) {
            message(player, "unavailable");
            return;
        }
        ServerWorld world = player.getServerWorld();
        JudgeWorldComponent component = JudgeWorldComponent.KEY.get(world);
        if (!component.state().active()) {
            message(player, "unavailable");
            return;
        }
        List<ServerPlayerEntity> targets = world.getPlayers().stream()
                .filter(target -> canSelect(player, target))
                .sorted(Comparator.comparing((ServerPlayerEntity target) -> target.getName().getString(),
                                String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(target -> target.getUuid().toString()))
                .toList();
        if (targets.isEmpty() || targets.size() > JudgeRules.MAX_SELECTION_TARGETS) {
            message(player, "unavailable");
            return;
        }
        List<UUID> ids = targets.stream().map(ServerPlayerEntity::getUuid).toList();
        Optional<JudgeSelectionSessions.Session> session = component.sessions().open(
                player.getUuid(), component.state().match(), ids, world.getTime());
        if (session.isEmpty()) {
            return;
        }
        try {
            ServerPlayNetworking.send(player, new OpenJudgeSelectionS2CPacket(
                    session.get().nonce(), ids, targets.stream().map(target -> target.getName().getString()).toList()));
        } catch (RuntimeException error) {
            component.sessions().invalidate(player.getUuid());
            throw error;
        }
    }

    /**
     * A valid attempt is charged once, guilty or not (owner 2026-12-07: 50 coins a judgment). A guilty verdict (the
     * defendant has killed this round) is heard by everyone as an anvil crashing down, the defendant is told, and the
     * sentence of their kills applies ({@link JudgeRules#sentenceFor}); a death sentence is also shown to everyone as a
     * title and hands the Judge a rifle that hits only the condemned.
     * 合法尝试只扣款一次，无论是否有罪（所有者 2026-12-07：每次审判 50 金币）。有罪判决（被告本局杀过人）时全场都会听到一声
     * 铁砧砸地的巨响，被告会收到提示，并按其击杀数执行刑罚（{@link JudgeRules#sentenceFor}）；死刑还会以标题告知所有人，
     * 并给法官一把只能击中死囚的步枪。
     */
    public static void confirmSelection(ServerPlayerEntity player, UUID nonce, UUID targetUuid) {
        ServerWorld world = player.getServerWorld();
        JudgeWorldComponent component = JudgeWorldComponent.KEY.get(world);
        Optional<JudgeSelectionSessions.Session> session = component.sessions().consume(
                player.getUuid(), nonce, component.state().match(), world.getTime());
        if (session.isEmpty()) {
            message(player, "no_pending");
            return;
        }
        if (!canJudge(player) || !session.get().targets().contains(targetUuid)
                || player.getUuid().equals(targetUuid)) {
            message(player, "invalid_selection");
            return;
        }
        if (GrandWitchFearService.denyRoleSkillIfFeared(player)) {
            return;
        }
        ServerPlayerEntity target = world.getServer().getPlayerManager().getPlayer(targetUuid);
        if (target == null || target.getServerWorld() != world || !canSelect(player, target)) {
            message(player, "invalid_selection");
            return;
        }
        applyJudgment(player, target, component);
    }

    private static void applyJudgment(ServerPlayerEntity player, ServerPlayerEntity target, JudgeWorldComponent component) {
        ServerWorld world = player.getServerWorld();
        UUID targetUuid = target.getUuid();
        component.state().admit(targetUuid);
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        JudgeRoundState.Judgment result = component.state().judge(targetUuid, world.getTime(), shop.getBalance());
        if (result.cost() != 0) {
            shop.addToBalance(-result.cost());
        }
        JudgeRules.Sentence sentence = result.sentence();
        switch (result.verdict()) {
            case INVALID -> message(player, "invalid_selection");
            case ALREADY_SENTENCED -> message(player, "already_sentenced");
            case INSUFFICIENT_MONEY -> message(player, "insufficient_money", JudgeRules.JUDGMENT_COST);
            case ACQUITTED -> message(player, "not_guilty", target.getName(), JudgeRules.JUDGMENT_COST);
            case SENTENCED -> {
                component.sync();
                announceVerdict(world, target, sentence);
                if (sentence.condemns()) {
                    message(player, "condemned", target.getName());
                    grantExecutionRifle(player);
                } else if (sentence.banTicks() > 0) {
                    message(player, "sentenced_ban", target.getName(), seconds(sentence.revealTicks()),
                            seconds(sentence.banTicks()));
                } else {
                    message(player, "sentenced", target.getName(), seconds(sentence.revealTicks()));
                }
            }
        }
        if (result.cost() != 0) {
            // Achievement record W13: every charged judgment, sentenced or not, after the fee and the verdict.
            // 成就记录 W13：每次已扣费的审判（无论是否判刑），在扣费与判决之后写入。
            AchievementRecords.judgeVerdict(player, target, sentence.guilty(), component.state().kills(targetUuid),
                    sentence.condemns(), sentence.condemns() ? Integer.MAX_VALUE
                            : Math.max(sentence.revealTicks(), sentence.banTicks()));
        }
    }

    /**
     * What everyone learns of a guilty verdict: the anvil crash for every player in the world, the defendant's own
     * notice of the sentence, and for a death sentence the title "本庭宣判 X 死刑" for everyone.
     * 有罪判决让所有人得知的内容：世界中每名玩家都听到铁砧巨响，被告收到自己的刑罚提示；死刑时所有人还会看到标题“本庭宣判 X 死刑”。
     */
    private static void announceVerdict(ServerWorld world, ServerPlayerEntity defendant, JudgeRules.Sentence sentence) {
        Text title = sentence.condemns()
                ? Text.translatable("title.sparkdlc.judge.death_sentence", defendant.getName()).formatted(Formatting.DARK_RED)
                : null;
        for (ServerPlayerEntity recipient : world.getPlayers()) {
            recipient.playSoundToPlayer(SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 1.0F, 0.8F);
            if (title != null) {
                recipient.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 70, 20));
                recipient.networkHandler.sendPacket(new SubtitleS2CPacket(Text.empty()));
                recipient.networkHandler.sendPacket(new TitleS2CPacket(title));
            }
        }
        Text notice;
        if (sentence.condemns()) {
            notice = Text.translatable("message.sparkdlc.judge.defendant.condemned");
        } else if (sentence.banTicks() > 0) {
            notice = Text.translatable("message.sparkdlc.judge.defendant.sentenced_ban",
                    seconds(sentence.revealTicks()), seconds(sentence.banTicks()));
        } else {
            notice = Text.translatable("message.sparkdlc.judge.defendant.sentenced", seconds(sentence.revealTicks()));
        }
        defendant.sendMessage(notice.copy().formatted(Formatting.RED), false);
    }

    /**
     * The death sentence's rifle: an ordinary M16A4 marked to hit only the condemned (a rule of the item and the
     * target, so it works the same for whoever comes to hold it); into the Judge's inventory, else dropped at their feet.
     * 死刑步枪：一把普通的 M16A4，标记为只能击中死囚（物品与目标的规则，因此无论谁拿到它都一样）；放进法官的物品栏，放不下则掉在
     * 脚下。
     */
    private static void grantExecutionRifle(ServerPlayerEntity judge) {
        judge.getInventory().offerOrDrop(M16A4Item.condemnedOnly(new ItemStack(SparkDlcItems.m16a4())));
    }

    private static int seconds(int ticks) {
        return ticks / 20;
    }

    /** Offline or dead perpetrators remain bound by their UUID's unexpired sentence.
     * 责任玩家即使离线或死亡，其 UUID 上未到期的判决仍有效。 */
    public static boolean blocksKill(ServerWorld world, UUID responsiblePlayer, UUID victim) {
        if (world == null || responsiblePlayer == null || victim == null || responsiblePlayer.equals(victim)
                || GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return false;
        }
        return JudgeWorldComponent.KEY.get(world).state().isBanned(responsiblePlayer, world.getTime());
    }

    /** Whether {@code player} is condemned (死囚) in this world's round. / {@code player} 在本世界的对局中是否为死囚。 */
    public static boolean isCondemned(ServerWorld world, UUID player) {
        return world != null && JudgeWorldComponent.KEY.get(world).isCondemned(player);
    }

    public static void recordKill(ServerWorld world, UUID responsiblePlayer, UUID victim) {
        if (world == null || responsiblePlayer == null || victim == null) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        JudgeRoundState state = JudgeWorldComponent.KEY.get(world).state();
        if (game.hasAnyRole(responsiblePlayer)) {
            state.admit(responsiblePlayer);
        }
        if (game.hasAnyRole(victim)) {
            state.admit(victim);
        }
        state.recordKill(responsiblePlayer, victim);
    }

    private static void message(ServerPlayerEntity player, String key, Object... arguments) {
        player.sendMessage(Text.translatable("message.sparkdlc.judge." + key, arguments), true);
    }
}
