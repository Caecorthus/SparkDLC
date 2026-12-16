package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRiteComponent.RelicView;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRiteComponent.State;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapPoints;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the Operators do to win a Rain-Prayer Village round (owner 2026-12-15): release the dead of the village, bring
 * their keepsakes to the altar and settle the grudge there. State in {@link RainVillageRiteComponent}, numbers in
 * {@link RainVillageRules}, only in the underworld and only for living Operators.
 * <ul>
 *     <li>Objectives exist when the map has an altar and at least one keepsake's place inside the play area
 *     ({@link #begin}); the round then uses every such place. Without them it goes on as before.</li>
 *     <li>One kneel (sneaking) does one thing, the first of: release the nearest dead one in reach, whose keepsake
 *     the releaser then carries; offer everything carried at the altar, without a break; once all is offered, the
 *     finale, which ends the round through {@link RainVillageService#escape}. Release and finale keep their progress
 *     and run no faster with more people.</li>
 *     <li>A keepsake whose carrier is no living Operator in this world any more falls where they last stood inside the
 *     play area. It is asked on every tick and needs no hook in the death. An Operator who comes close picks it
 *     up.</li>
 *     <li>The souls are told what was released and offered, never by whom or where.</li>
 * </ul>
 * Server only.
 * 干员赢得祈雨村对局要做的事（所有者 2026-12-15）：超度村中的亡魂，把他们的信物带到祭坛，在那里了结这场怨恨。状态在
 * {@link RainVillageRiteComponent}，数值在 {@link RainVillageRules}；只在里世界进行，只有存活的干员能做。
 * <ul>
 *     <li>地图设有祭坛且至少有一件信物的位置、并都在游玩区域内时才有目标（{@link #begin}）；对局会用上所有这样的位置。没有目标时对局
 *     照旧进行。</li>
 *     <li>一次蹲下（潜行）只做一件事，按顺序取第一件：超度够得着的最近亡魂，其信物随即由超度者携带；在祭坛不间断地供上携带的全部
 *     信物；全部供上之后进行终幕，终幕经由 {@link RainVillageService#escape} 结束对局。超度与终幕的进度会保留，人多也不会更快。</li>
 *     <li>携带者不再是这个世界里存活的干员时，信物掉落在其最后站立的、位于游玩区域内的地方。每个 tick 都按状态判断，无需挂接死亡。
 *     走近的干员会捡起它。</li>
 *     <li>怨魂会得知谁被超度、什么被供上，但不会得知是谁做的、在哪里。</li>
 * </ul>
 * 仅服务端。
 */
public final class RainVillageRiteService {
    private static final String KEY_PREFIX = "message.sparkdlc.rain_village.rite.";
    /** The lang key of the altar's name. / 祭坛名称的语言键。 */
    public static final String ALTAR_KEY = "message.sparkdlc.rain_village.altar";

    private RainVillageRiteService() {
    }

    // ---- Set-up / 设置 ----

    /** Whether a round on this map would have objectives. / 在此地图上的对局是否会有目标。 */
    public static boolean mapHasObjectives(ServerWorld world) {
        return usable(world, RainVillageMapComponent.KEY.get(world).altar()) && !usablePlaces(world).isEmpty();
    }

    /**
     * Right after the round's own begin. A world saved or copied in the middle of a round still holds that round's
     * objectives, which a map without any must not take over.
     * 紧接对局自身的开始。在对局中途存盘或复制的世界仍留有那一局的目标，没有目标的地图不得沿用它们。
     */
    static void begin(ServerWorld world) {
        RainVillageRiteComponent rite = RainVillageRiteComponent.KEY.get(world);
        rite.clear();
        if (mapHasObjectives(world)) {
            rite.begin(RainVillageMapComponent.KEY.get(world).altar(), usablePlaces(world));
        }
    }

    private static Map<RainVillageRelic, Vec3d> usablePlaces(ServerWorld world) {
        RainVillageMapComponent map = RainVillageMapComponent.KEY.get(world);
        Map<RainVillageRelic, Vec3d> places = new EnumMap<>(RainVillageRelic.class);
        for (RainVillageRelic relic : RainVillageRelic.values()) {
            Vec3d place = map.relicPlace(relic);
            if (usable(world, place)) {
                places.put(relic, place);
            }
        }
        return places;
    }

    // The play area may have been changed since the place was set. / 设定位置之后游玩区域可能已更改。
    private static boolean usable(ServerWorld world, @Nullable Vec3d place) {
        return place != null && TeamFightMapPoints.inPlayArea(world, place.x, place.y, place.z);
    }

    /** What {@code side} has to do now, in one short line. / {@code side} 此刻要做什么，一句短话。 */
    static Text task(ServerWorld world, RainVillageRoundComponent round, RainVillageSide side) {
        RainVillageRiteComponent rite = RainVillageRiteComponent.KEY.get(world);
        String key = "message.sparkdlc.rain_village." + (round.onSurface() ? "surface." : "underworld.") + side.id();
        return rite.hasObjectives() ? Text.translatable(key + ".rite", rite.relics().size()) : Text.translatable(key);
    }

    // ---- The rite / 仪式 ----

    static void tick(ServerWorld world, RainVillageRoundComponent round) {
        RainVillageRiteComponent rite = RainVillageRiteComponent.KEY.get(world);
        if (!rite.hasObjectives() || !round.inUnderworld()) {
            return;
        }
        List<ServerPlayerEntity> operators = world.getPlayers(player -> isLivingOperator(round, player));
        followCarriers(world, rite);
        pickUpFallen(world, rite, operators);

        Set<RainVillageRelic> released = EnumSet.noneOf(RainVillageRelic.class);
        Set<UUID> offering = new HashSet<>();
        List<ServerPlayerEntity> settlers = new ArrayList<>();
        for (ServerPlayerEntity operator : operators) {
            if (!operator.isSneaking()) {
                continue;
            }
            RelicView bound = nearest(rite, State.BOUND, operator, RainVillageRules.RITE_RADIUS);
            if (bound != null) {
                release(world, rite, operator, bound, released.add(bound.relic()));
            } else if (operator.getPos().isInRange(rite.altar(), RainVillageRules.RITE_RADIUS)) {
                if (carries(rite, operator)) {
                    offering.add(operator.getUuid());
                    offer(world, rite, operator);
                } else if (rite.allOffered()) {
                    settlers.add(operator);
                }
            }
        }
        rite.offering().keySet().retainAll(offering);
        if (!settlers.isEmpty()) {
            settle(world, rite, settlers);
        }
    }

    private static boolean isLivingOperator(RainVillageRoundComponent round, PlayerEntity player) {
        return round.sideOf(player) == RainVillageSide.OPERATORS && GameFunctions.isPlayerPlayingAndAlive(player)
                && !GameFunctions.isPlayerSpectatingOrCreative(player);
    }

    private static void followCarriers(ServerWorld world, RainVillageRiteComponent rite) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        List<RainVillageRelic> fallen = new ArrayList<>();
        for (RelicView view : rite.relics()) {
            if (view.state() != State.CARRIED) {
                continue;
            }
            PlayerEntity carrier = world.getPlayerByUuid(view.carrier());
            if (carrier == null || !isLivingOperator(round, carrier)) {
                rite.fall(view.relic());
                fallen.add(view.relic());
            } else if (carrier.isOnGround() && usable(world, carrier.getPos())) {
                rite.setFallPosition(view.relic(), carrier.getPos());
            }
        }
        if (!fallen.isEmpty()) {
            tellOperators(world, Text.translatable(KEY_PREFIX + "fell", names(fallen)).formatted(Formatting.RED));
        }
    }

    private static void pickUpFallen(ServerWorld world, RainVillageRiteComponent rite,
                                     List<ServerPlayerEntity> operators) {
        for (ServerPlayerEntity operator : operators) {
            RelicView fallen = nearest(rite, State.FALLEN, operator, RainVillageRules.PICK_UP_RADIUS);
            if (fallen != null) {
                rite.carry(fallen, operator.getUuid());
                tellOperators(world, Text.translatable(KEY_PREFIX + "picked_up", operator.getName(),
                        name(fallen.relic())).formatted(Formatting.GREEN));
            }
        }
    }

    // `first`: no other Operator has worked on this one in this tick. / `first`：本 tick 内还没有别的干员超度过它。
    private static void release(ServerWorld world, RainVillageRiteComponent rite, ServerPlayerEntity operator,
                                RelicView bound, boolean first) {
        RainVillageRelic relic = bound.relic();
        int ticks = first ? rite.addRelease(relic) : rite.releaseTicks(relic);
        Text dead = Text.translatable(relic.deadKey());
        note(operator, ticks, Text.translatable(KEY_PREFIX + "releasing", dead, ticks / 20,
                RainVillageRules.RELEASE_TICKS / 20));
        if (ticks < RainVillageRules.RELEASE_TICKS) {
            return;
        }
        rite.carry(bound, operator.getUuid());
        RainVillageReplay.recordReleased(operator, relic);
        int total = rite.relics().size();
        int done = total - rite.count(State.BOUND);
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (round.sideOf(player) == RainVillageSide.OPERATORS) {
                tell(player, Text.translatable(KEY_PREFIX + "released.operators", operator.getName(), dead,
                        name(relic), done, total).formatted(Formatting.GREEN));
                RainVillageService.title(player, name(relic), Text.translatable(KEY_PREFIX + "released.title", dead));
            } else {
                tell(player, Text.translatable(KEY_PREFIX + "released", dead, done, total)
                        .formatted(Formatting.GREEN));
            }
        }
    }

    private static void offer(ServerWorld world, RainVillageRiteComponent rite, ServerPlayerEntity operator) {
        int ticks = rite.offering().merge(operator.getUuid(), 1, Integer::sum);
        note(operator, ticks, Text.translatable(KEY_PREFIX + "offering", ticks / 20,
                RainVillageRules.OFFER_TICKS / 20));
        if (ticks < RainVillageRules.OFFER_TICKS) {
            return;
        }
        List<RelicView> before = rite.relics();
        rite.offerAll(operator.getUuid());
        List<RainVillageRelic> offered = new ArrayList<>();
        for (RelicView view : before) {
            if (operator.getUuid().equals(view.carrier())) {
                offered.add(view.relic());
                RainVillageReplay.recordOffered(operator, view.relic());
            }
        }
        Text line = Text.translatable(KEY_PREFIX + "offered", names(offered), rite.count(State.OFFERED),
                before.size()).formatted(Formatting.GOLD);
        boolean all = rite.allOffered();
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            tell(player, line);
            if (all && round.sideOf(player) == RainVillageSide.OPERATORS) {
                RainVillageService.title(player,
                        Text.translatable(KEY_PREFIX + "all_offered").formatted(Formatting.GOLD),
                        Text.translatable(KEY_PREFIX + "all_offered.subtitle"));
            }
        }
    }

    private static void settle(ServerWorld world, RainVillageRiteComponent rite, List<ServerPlayerEntity> settlers) {
        int ticks = rite.addFinale();
        for (ServerPlayerEntity settler : settlers) {
            note(settler, ticks, Text.translatable(KEY_PREFIX + "settling", ticks / 20,
                    RainVillageRules.FINALE_TICKS / 20));
        }
        if (ticks < RainVillageRules.FINALE_TICKS) {
            return;
        }
        RainVillageReplay.recordFinale(world);
        Text line = Text.translatable(KEY_PREFIX + "settled").formatted(Formatting.AQUA);
        for (ServerPlayerEntity player : world.getPlayers()) {
            tell(player, line);
        }
        RainVillageService.escape(world);
    }

    private static boolean carries(RainVillageRiteComponent rite, PlayerEntity player) {
        for (RelicView view : rite.relics()) {
            if (player.getUuid().equals(view.carrier())) {
                return true;
            }
        }
        return false;
    }

    private static @Nullable RelicView nearest(RainVillageRiteComponent rite, State state, PlayerEntity player,
                                               double radius) {
        RelicView nearest = null;
        for (RelicView view : rite.relics()) {
            if (view.state() == state && player.getPos().isInRange(view.position(), radius) && (nearest == null
                    || player.squaredDistanceTo(view.position()) < player.squaredDistanceTo(nearest.position()))) {
                nearest = view;
            }
        }
        return nearest;
    }

    // ---- Messages / 消息 ----

    private static Text name(RainVillageRelic relic) {
        return Text.translatable(relic.nameKey()).formatted(Formatting.GOLD);
    }

    private static Text names(List<RainVillageRelic> relics) {
        MutableText names = Text.empty();
        for (RainVillageRelic relic : relics) {
            names.append(names.getSiblings().isEmpty() ? "" : " ").append(name(relic));
        }
        return names;
    }

    // Wathe does not draw the chat for whoever is alive in a round (WatheClient.shouldDisableChat): they read the line
    // in the action bar, the dead and the bystanders in the chat.
    // Wathe 不为对局中存活的人绘制聊天栏（WatheClient.shouldDisableChat）：他们在动作栏读到这句话，死者与旁观者则在聊天栏读到。
    private static void tell(ServerPlayerEntity player, Text line) {
        player.sendMessage(line, GameFunctions.isPlayerPlayingAndAlive(player));
    }

    // The action bar is the mode's own there: its other lines are for the surface, for the waiting dead and the news
    // of `tell`. / 此时动作栏归本模式独用：其余文字用于表世界、等待归来的死者以及 `tell` 的消息。
    private static void note(ServerPlayerEntity operator, int ticks, MutableText progress) {
        if (ticks % RainVillageRules.RITE_NOTE_TICKS == 0) {
            operator.sendMessage(progress.formatted(Formatting.YELLOW), true);
        }
    }

    private static void tellOperators(ServerWorld world, Text line) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (round.sideOf(player) == RainVillageSide.OPERATORS) {
                tell(player, line);
            }
        }
    }
}
