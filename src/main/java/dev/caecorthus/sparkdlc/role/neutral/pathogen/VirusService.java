package dev.caecorthus.sparkdlc.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusCarrierComponent;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.pathogen.InfectedPlayerComponent;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server side of the Virus (病毒). Using it on a player makes that player a carrier: NoellesRoles counts the player as
 * infected, and the target sneezes at once if they were not infected yet (owner 2026-12-12) and is told at once that
 * they feel unwell (owner 2026-12-13). Put on a platter instead
 * ({@code VirusPlatterService}), it does the same to whoever eats or drinks the next item taken from it. Every 30 s a carrier infects the nearest uninfected non-Pathogen within 3
 * blocks in line of sight and sneezes again. Those new cases are plain infections and never carriers themselves (Q1).
 * The Toxicologist's antidote cures a carrier of both the virus and the infection (Q3).
 * 病毒的服务端逻辑。对玩家使用后该玩家成为带毒者：NoellesRoles 将其视为已感染，目标此前未感染时立刻打喷嚏（所有者
 * 2026-12-12），并立刻得知自己身体不适（所有者 2026-12-13）。放进餐盘时（{@code VirusPlatterService}），对吃喝从中拿走的下一件物品的人产生同样效果。带毒者每 30 秒感染 3 格内
 * 视线中最近的一名未感染非病原体并再次打喷嚏；被传染者只是普通感染，不会继续带毒（Q1）。毒理学家的解毒剂会同时清除
 * 带毒者的病毒与感染（Q3）。
 */
public final class VirusService {
    /** {@code SparkFactionApi.canAffectPlayer} action id for the Virus. / 病毒的 canAffectPlayer 行为 id。 */
    public static final Identifier VIRUS_ACTION_ID = SparkDLC.id("pathogen_virus");
    public static final Identifier VIRUS_USED_EVENT = SparkDLC.id("pathogen_virus_used");
    public static final Identifier VIRUS_SPREAD_EVENT = SparkDLC.id("pathogen_virus_spread");
    public static final Identifier VIRUS_CURED_EVENT = SparkDLC.id("pathogen_virus_cured");
    /** The shop Virus's "you have been infected" line. / 商店病毒的“你被传染了”提示。 */
    static final String INFECTED_NOTICE_KEY = "message.sparkdlc.pathogen.infected_notice";

    private VirusService() {
    }

    /**
     * Server only: tries the Virus on {@code target}; true when it took effect (the caller consumes the item).
     * Owner 2026-11-30: use never reads the role. Any living holder in an active round may use it (a Ragpicker's loot,
     * a kept inventory after a role change, an admin's gift); the target rules, the faction gate and the carrier's
     * spread are the same for every holder, and the infection still counts for the Pathogen.
     * 仅服务端：尝试对 {@code target} 使用病毒；生效时返回 true（由调用方消耗物品）。
     * 所有者 2026-11-30：使用从不读取身份。对局中任何存活的持有者都可以使用（拾荒者的战利品、身份变更后保留的物品、
     * 管理员给予）；目标规则、阵营判定与带毒者的传播对所有持有者相同，造成的感染仍计入病原体。
     */
    public static boolean useVirus(ServerPlayerEntity user, ServerPlayerEntity target) {
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        // The range is measured to the target's box, or with health mode on to the box around its drawn body: the
        // crosshair picks a player by its body-part boxes, so an arm or a lying body past the vanilla box is in reach.
        // 距离量到目标的碰撞箱；健康模式开启时量到包住其绘制身体的箱体：准星按身体部位箱体选取玩家，因此伸出原版碰撞箱的
        // 手臂或躺倒的身体也在距离内。
        boolean userIsLivingParticipant = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && SparkPlayers.isLivingParticipant(user);
        PathogenRules.VirusVerdict verdict = PathogenRules.virusVerdict(
                userIsLivingParticipant,
                SwallowedPlayerComponent.isPlayerSwallowed(user),
                SparkPlayers.isLivingParticipant(target),
                SwallowedPlayerComponent.isPlayerSwallowed(target),
                PathogenVisibility.isPathogen(target),
                VirusCarrierComponent.isCarrier(target),
                PlayerHitVolumes.envelope(target).squaredMagnitude(user.getEyePos()),
                user.canSee(target),
                DirectSkillTargeting.allows(user, target) && SparkFactionApi.canAffectPlayer(user, target, VIRUS_ACTION_ID)
        );
        switch (verdict) {
            case UNAVAILABLE -> {
                user.sendMessage(Text.translatable("message.sparkdlc.pathogen.virus_unavailable"), true);
                return false;
            }
            // The two named refusals tell the user what the target is, so only a user who may know it reads them: a
            // Pathogen for a fellow Pathogen, and whoever sees carriers (Pathogen, Toxicologist) for a carrier. Any
            // other holder gets the plain "unavailable" line, or a looted Virus would be a free role and carrier test.
            // 这两条具名拒绝会透露目标的身份或状态，因此只有本就可以知道的使用者才能看到：对病原体目标须使用者是病原体，
            // 对带毒者须使用者能看到带毒者（病原体、毒理学家）。其他持有者只得到普通的“无法使用”提示，否则捡来的病毒就成了
            // 免费的身份与带毒检测器。
            case PATHOGEN_TARGET -> {
                user.sendMessage(Text.translatable(PathogenVisibility.isPathogen(user)
                        ? "message.sparkdlc.pathogen.virus_pathogen_target"
                        : "message.sparkdlc.pathogen.virus_unavailable"), true);
                return false;
            }
            case ALREADY_CARRIER -> {
                user.sendMessage(Text.translatable(PathogenVisibility.seesCarriers(user)
                        ? "message.sparkdlc.pathogen.virus_already_carrier"
                        : "message.sparkdlc.pathogen.virus_unavailable"), true);
                return false;
            }
            case OUT_OF_RANGE -> {
                user.sendMessage(Text.translatable("message.sparkdlc.pathogen.virus_out_of_range"), true);
                return false;
            }
            case OK -> {
            }
        }

        infect(target, user.getUuid(), true);
        recordPair(user, VIRUS_USED_EVENT, target);
        user.sendMessage(Text.translatable("message.sparkdlc.pathogen.virus_applied", target.getDisplayName()),
                true);
        return true;
    }

    /**
     * Makes {@code target} a carrier for {@code source}, the Virus's effect wherever it came from (used on the player,
     * or eaten from a laced platter). An infected non-carrier is upgraded (Q9) silently. A fresh one sneezes at once
     * ({@link PathogenRules#sneezesOnInfection}); with {@code tellNow} (the Virus used on a player, owner 2026-12-13:
     * 「不仅会立即播放咳嗽声，还会告诉该名玩家你被传染了」) it also reads "你被传染了" on the action bar at
     * once and NoellesRoles' delayed sneeze and line are cancelled, so nothing repeats later; without it (a laced
     * platter) NoellesRoles' delayed notice stays as it was.
     * 让 {@code target} 成为由 {@code source} 带来的带毒者，即病毒的效果，不论来自对玩家使用还是吃下放了病毒的餐盘食物。已感染但
     * 未带毒者被无声升级（Q9）。新感染者立刻打喷嚏（{@link PathogenRules#sneezesOnInfection}）；{@code tellNow} 为真时（对玩家使用
     * 病毒，所有者 2026-12-13）还会立刻在动作栏收到“你被传染了”，并取消 NoellesRoles 的延迟喷嚏与提示，
     * 之后不再重复；为假时（放了病毒的餐盘）保留 NoellesRoles 原有的延迟提示。
     */
    static void infect(ServerPlayerEntity target, @Nullable UUID source, boolean tellNow) {
        InfectedPlayerComponent infected = InfectedPlayerComponent.KEY.get(target);
        boolean wasInfected = infected.isInfected();
        if (!wasInfected) {
            if (tellNow) {
                PathogenMomentService.infectWithoutDelayedNotice(target, source);
            } else {
                infected.setInfected(true, source);
            }
        }
        VirusCarrierComponent.KEY.get(target).startCarrying(source);
        // The Virus used on a player always tells its target, even one the silent active skill infected earlier
        // (owner: 「立即播放咳嗽声，还会告诉该名玩家你被传染了」); a platter keeps the old fresh-infection-only sneeze.
        // 对玩家使用病毒时总是告知目标，即使对方此前已被无声的主动技能感染（主人：「立即播放咳嗽声，还会告诉该名玩家你被传染了」）；
        // 餐盘仍只在新感染时打喷嚏。
        if (tellNow || PathogenRules.sneezesOnInfection(wasInfected)) {
            sneeze(target);
            if (tellNow) {
                target.sendMessage(Text.translatable(INFECTED_NOTICE_KEY), true);
            }
        }
    }

    /**
     * The Pathogen's ability key in the Pathogen Moment gives the Virus (owner 2026-12-14): {@code target} becomes a
     * carrier for {@code pathogen} with the item's effect, but silently, as everything the ability does: no sneeze, no
     * line now or later. Recorded as a Virus use. The caller has already chosen the target by the ability's own
     * gates (the same as its infection and its detonation), not the item's range and faction gate.
     * 病原时刻中病原体的技能键给予病毒（所有者 2026-12-14）：{@code target} 成为由 {@code pathogen} 带来的带毒者，效果与物品
     * 相同，但和技能的其他效果一样无声：不打喷嚏，当下与之后都没有提示。记为一次病毒使用。目标已由调用方按技能自身的门槛
     * （与技能的感染和引爆相同）选定，不经过物品的距离与阵营判定。
     */
    static void giveSilently(ServerPlayerEntity pathogen, ServerPlayerEntity target) {
        if (!InfectedPlayerComponent.KEY.get(target).isInfected()) {
            PathogenMomentService.infectWithoutDelayedNotice(target, pathogen.getUuid());
        }
        VirusCarrierComponent.KEY.get(target).startCarrying(pathogen.getUuid());
        recordPair(pathogen, VIRUS_USED_EVENT, target);
    }

    /**
     * Server only: {@code eater} ate or drank an item a laced platter handed out ({@code VirusPlatterService}); true
     * when it made them a carrier. Recorded as a Virus use by the player who laced the platter, when they are online.
     * 仅服务端：{@code eater} 吃喝了放了病毒的餐盘发出的物品（{@code VirusPlatterService}）；使其成为带毒者时返回 true。
     * 放病毒的玩家在线时，记为他的一次病毒使用。
     */
    public static boolean infectFromFood(ServerPlayerEntity eater, @Nullable UUID source) {
        GameWorldComponent game = GameWorldComponent.KEY.get(eater.getWorld());
        if (!PathogenRules.foodInfects(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                SparkPlayers.isLivingParticipant(eater),
                SwallowedPlayerComponent.isPlayerSwallowed(eater),
                PathogenVisibility.isPathogen(eater),
                VirusCarrierComponent.isCarrier(eater))) {
            return false;
        }
        infect(eater, source, false);
        ServerPlayerEntity lacer = source == null || eater.getServer() == null
                ? null
                : eater.getServer().getPlayerManager().getPlayer(source);
        if (lacer != null) {
            recordPair(lacer, VIRUS_USED_EVENT, eater);
        }
        return true;
    }

    /** END_WORLD_TICK: carrier upkeep and the 30 s spread. / 世界刻末：带毒者维护与 30 秒传播。 */
    public static void tick(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        boolean resync = world.getTime() % PathogenRules.CARRIER_RESYNC_INTERVAL_TICKS == 0;
        // Nothing below adds or removes players (syncs, infection, a sneeze, a replay record), so no copy is needed.
        // 下面不会增删玩家（同步、感染、喷嚏、回放记录），无需复制列表。
        for (ServerPlayerEntity player : world.getPlayers()) {
            VirusCarrierComponent carrier = VirusCarrierComponent.KEY.get(player);
            if (!carrier.isCarrier()) {
                continue;
            }
            if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                carrier.clear();
                continue;
            }
            if (resync) {
                // Toxicologists and Pathogens can appear mid-round (disguises, revives); re-send the flag.
                // 毒理学家与病原体可能在局中出现（伪装、复活）；定期重发标记。
                carrier.sync();
            }
            if (SwallowedPlayerComponent.isPlayerSwallowed(player)) {
                // Inside the Taotie NoellesRoles' own stomach spread applies; the countdown waits.
                // 在饕餮肚子里沿用 NoellesRoles 自身的胃内传染；倒计时暂停。
                continue;
            }
            int countdown = carrier.getSpreadCountdown();
            if (PathogenRules.spreadsThisTick(countdown)) {
                trySpread(world, player, carrier);
            }
            carrier.setSpreadCountdown(PathogenRules.nextSpreadCountdown(countdown));
        }
    }

    private static void trySpread(ServerWorld world, ServerPlayerEntity carrierPlayer, VirusCarrierComponent carrier) {
        double rangeSquared = PathogenRules.SPREAD_RANGE * PathogenRules.SPREAD_RANGE;
        List<PathogenRules.SpreadCandidate> candidates = new ArrayList<>();
        Map<UUID, ServerPlayerEntity> byId = new HashMap<>();
        for (ServerPlayerEntity other : world.getPlayers()) {
            if (other == carrierPlayer) {
                continue;
            }
            double distanceSquared = carrierPlayer.squaredDistanceTo(other);
            if (distanceSquared >= rangeSquared) {
                continue;
            }
            boolean eligible = SparkPlayers.isLivingParticipant(other)
                    && !PathogenVisibility.isPathogen(other)
                    && !InfectedPlayerComponent.KEY.get(other).isInfected()
                    && !SwallowedPlayerComponent.isPlayerSwallowed(other);
            candidates.add(new PathogenRules.SpreadCandidate(other.getUuid(), distanceSquared, eligible,
                    eligible && carrierPlayer.canSee(other)));
            byId.put(other.getUuid(), other);
        }
        UUID chosen = PathogenRules.pickSpreadTarget(candidates);
        ServerPlayerEntity target = chosen == null ? null : byId.get(chosen);
        if (target == null) {
            return;
        }
        UUID source = carrier.getSource() != null ? carrier.getSource() : carrierPlayer.getUuid();
        InfectedPlayerComponent.KEY.get(target).setInfected(true, source);
        sneeze(carrierPlayer);
        recordPair(carrierPlayer, VIRUS_SPREAD_EVENT, target);
    }

    /**
     * Antidote cure (Q3): clears the virus and the infection. Returns whether {@code target} was a carrier.
     * 解毒剂治疗（Q3）：清除病毒与感染。返回 {@code target} 是否为带毒者。
     */
    public static boolean cureCarrier(@Nullable PlayerEntity curer, PlayerEntity target) {
        VirusCarrierComponent carrier = VirusCarrierComponent.KEY.get(target);
        if (!carrier.isCarrier()) {
            return false;
        }
        carrier.clear();
        InfectedPlayerComponent.KEY.get(target).reset();
        if (curer instanceof ServerPlayerEntity serverCurer && target instanceof ServerPlayerEntity serverTarget) {
            recordPair(serverCurer, VIRUS_CURED_EVENT, serverTarget);
        }
        return true;
    }

    /** Death, reset and round end. / 死亡、重置与局末。 */
    public static void clearPlayer(PlayerEntity player) {
        VirusCarrierComponent.KEY.get(player).clear();
    }

    /** NoellesRoles' sneeze, at the sneezing player. / NoellesRoles 的喷嚏音效，在打喷嚏的玩家处播放。 */
    static void sneeze(PlayerEntity at) {
        at.getWorld().playSound(null, at.getBlockPos(), SoundEvents.ENTITY_PANDA_SNEEZE, SoundCategory.PLAYERS,
                PathogenRules.SNEEZE_VOLUME, PathogenRules.SNEEZE_PITCH);
    }

    static void recordPair(ServerPlayerEntity actor, Identifier event, ServerPlayerEntity target) {
        NbtCompound extra = new NbtCompound();
        extra.putUuid("target", target.getUuid());
        GameRecordManager.recordGlobalEvent(actor.getServerWorld(), event, actor, extra);
    }
}
