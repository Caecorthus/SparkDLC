package dev.caecorthus.sparkdlc.achievement;

import dev.caecorthus.sparkdlc.achievement.MatchTimeline.TickWindow;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Small queries the achievement rules share. Each one is safe on a round without a match record and on events
 * missing fields an older server never wrote: it simply finds nothing.
 * 成就规则共用的小查询。没有对局记录、或事件缺少旧服务器没写的字段时都安全：只是什么也找不到。
 */
final class Rules {
    static final String DEATH_REASON = "death_reason";
    /**
     * The weapon of a death that came later than its attack (a bleed-out), written by the server only when it differs
     * from {@link #DEATH_REASON} ({@code record.DeathRecordEnricher.KEY_WEAPON_REASON}).
     * 晚于其攻击的死亡（流血致死）的武器，服务端仅在它与 {@link #DEATH_REASON} 不同时写入
     * （{@code record.DeathRecordEnricher.KEY_WEAPON_REASON}）。
     */
    static final String WEAPON_REASON = "weapon_reason";

    private Rules() {
    }

    // ---- My events 我的事件 ----

    /** My {@code global_event}s with this id. 我触发的、id 为此值的 {@code global_event}。 */
    static List<MatchEvent> myGlobalEvents(AchievementContext context, String eventId) {
        return withValue(context.myEvents(MatchEvent.GLOBAL_EVENT), "event", eventId);
    }

    /** My {@code item_use}s of this item. 我对这件物品的 {@code item_use}。 */
    static List<MatchEvent> myItemUses(AchievementContext context, String itemId) {
        return withValue(context.myEvents(MatchEvent.ITEM_USE), "item", itemId);
    }

    /** My {@code skill_use}s of this skill. 我对这个技能的 {@code skill_use}。 */
    static List<MatchEvent> mySkillUses(AchievementContext context, String skillId) {
        return withValue(context.myEvents(MatchEvent.SKILL_USE), "skill", skillId);
    }

    static List<MatchEvent> withValue(List<MatchEvent> events, String key, String value) {
        return events.stream().filter(event -> value.equals(event.value(key))).toList();
    }

    /** Whether I held {@code roleId} when {@code event} happened. {@code event} 发生时我是否为该身份。 */
    static boolean iWas(AchievementContext context, MatchEvent event, String roleId) {
        return roleId.equals(context.roleAt(context.self(), event));
    }

    // ---- Kills 击杀 ----

    /** My kills (never by my own hand) that pass {@code test}. 我满足 {@code test} 的击杀（不含死于自己之手）。 */
    static List<MatchEvent> myKills(AchievementContext context, Predicate<MatchEvent> test) {
        return context.kills().stream().filter(test).toList();
    }

    /**
     * Whether this death was by {@code reason}: the weapon of the death ({@link #weapon}), so a victim who bled out of
     * a knife wound died by the knife (owner ruling 5, 2026-12-03).
     * 这次死亡是否死于 {@code reason}：按这次死亡的武器（{@link #weapon}）判断，因此因刀伤流血而死的受害者算死于刀（所有者裁决 5，
     * 2026-12-03）。
     */
    static boolean reason(MatchEvent death, String reason) {
        return reason.equals(weapon(death));
    }

    /**
     * The weapon of this death: the wounding hit's reason for a death that came later than its attack, else the
     * death reason itself; null when the record has neither. Only "how did I die" readers (the lifetime death ways)
     * read the raw {@link #DEATH_REASON}, where a bleed-out is a way of its own.
     * 这次死亡的武器：晚于其攻击的死亡取造成伤口那一击的死因，否则取死因本身；两者都没有时为 null。只有“我是怎么死的”这类读取方
     * （终身死法统计）读取原始的 {@link #DEATH_REASON}，在那里流血致死是一种独立的死法。
     */
    static String weapon(MatchEvent death) {
        return death.value(WEAPON_REASON, death.value(DEATH_REASON, null));
    }

    /** Whether I killed as {@code roleId}. 我击杀时是否为该身份。 */
    static boolean killedAs(AchievementContext context, MatchEvent kill, String roleId) {
        return roleId.equals(context.timeline().killerRole(kill));
    }

    /** "非好人" victim: their effective faction at death is a real faction other than civilian. 死者在死亡时是非好人。 */
    static boolean victimNonCivilian(AchievementContext context, MatchEvent death) {
        return Factions.isNonCivilian(context.timeline().victimFaction(death));
    }

    /**
     * Victim not on the killer side: their effective faction at death is a real faction other than killer; a victim
     * of no real faction ({@code NONE} or unknown) does not count.
     * 死者不在杀手一方：死亡时的实际阵营是杀手以外的真实阵营；不属于任何真实阵营（NONE 或未知）的死者不算。
     */
    static boolean victimNonKiller(AchievementContext context, MatchEvent kill) {
        String faction = context.timeline().victimFaction(kill);
        return (Factions.isCivilian(faction) || Factions.isNonCivilian(faction)) && !Factions.KILLER.equals(faction);
    }

    /** The most of {@code events} that share one record tick. {@code events} 中同一记录 tick 的最多数量。 */
    static int mostAtOneTick(List<MatchEvent> events) {
        return MatchTimeline.groupByTick(events).stream().mapToInt(List::size).max().orElse(0);
    }

    /** How many of {@code events} fall inside any of {@code windows}. 落在任一时段内的事件数。 */
    static int countInWindows(List<MatchEvent> events, List<TickWindow> windows) {
        return (int) events.stream()
                .filter(event -> windows.stream().anyMatch(window -> window.contains(event.tick())))
                .count();
    }

    /** The most of {@code events} inside one of {@code windows}. 单个时段内的最多事件数。 */
    static int mostInOneWindow(List<MatchEvent> events, List<TickWindow> windows) {
        return windows.stream()
                .mapToInt(window -> (int) events.stream().filter(event -> window.contains(event.tick())).count())
                .max().orElse(0);
    }

    /**
     * When my on/off state from {@code type} events ({@code active} 1/0) was on. A window that never ended closes at
     * my death or at the end of the record.
     * 我由 {@code type} 事件（{@code active} 1/0）切换的状态处于开启的时段。没有结束的时段在我死亡或记录结束时关闭。
     */
    static List<TickWindow> myToggleWindows(AchievementContext context, String type) {
        UUID self = context.self();
        List<TickWindow> windows = new ArrayList<>();
        Integer openSince = null;
        for (MatchEvent event : context.timeline().events()) {
            boolean mine = self != null && self.equals(event.actor());
            if (mine && event.is(type) && event.has("active")) {
                if (event.bool("active")) {
                    openSince = openSince == null ? event.tick() : openSince;
                } else if (openSince != null) {
                    windows.add(new TickWindow(openSince, Math.max(openSince, event.tick())));
                    openSince = null;
                }
            } else if (openSince != null && event.is(MatchEvent.DEATH) && self != null && self.equals(event.target())) {
                windows.add(new TickWindow(openSince, Math.max(openSince, event.tick())));
                openSince = null;
            }
        }
        if (openSince != null) {
            windows.add(new TickWindow(openSince, Math.max(openSince, context.timeline().endTick())));
        }
        return List.copyOf(windows);
    }

    // ---- Round and record order 对局与记录顺序 ----

    /**
     * How many players the round had: the most with a role the client saw at once, or the record's opening snapshot
     * when that is larger.
     * 本局的人数：客户端同时看到有身份的最多人数；对局记录的开局快照更多时取后者。
     */
    static int roundSize(AchievementContext context) {
        return Math.max(context.facts().players(), context.timeline().startingPlayers().size());
    }

    /**
     * The record position of this very event, -1 if absent. By identity, not equality: two equal-valued events can sit
     * at different positions, so {@code List.indexOf} would find the wrong one.
     * 这条事件本身在记录中的位置，没有则为 -1。按同一对象而不是按相等比较：两条值相同的事件可能处于不同位置，
     * {@code List.indexOf} 会找错。
     */
    static int positionOf(List<MatchEvent> events, MatchEvent event) {
        for (int i = 0; i < events.size(); i++) {
            if (events.get(i) == event) {
                return i;
            }
        }
        return -1;
    }

    /** Whether {@code event} carries all three block coordinates. 事件是否带有完整的三个方块坐标。 */
    static boolean hasPos(MatchEvent event) {
        return event.has("pos.x") && event.has("pos.y") && event.has("pos.z");
    }

    /**
     * Whether both events carry a full position and it is the same block; a missing coordinate never matches, rather
     * than reading as 0.
     * 两条事件是否都带有完整坐标且是同一方块；缺少坐标时一律不匹配，而不是按 0 计算。
     */
    static boolean samePos(MatchEvent one, MatchEvent other) {
        return hasPos(one) && hasPos(other)
                && one.intValue("pos.x", 0) == other.intValue("pos.x", 0)
                && one.intValue("pos.y", 0) == other.intValue("pos.y", 0)
                && one.intValue("pos.z", 0) == other.intValue("pos.z", 0);
    }

    // ---- Traits 词条 ----

    /**
     * Whether I held all of {@code traitIds} at the same moment around record tick {@code recordTick} (within
     * {@link RoundFacts#RECORD_TICK_TOLERANCE}).
     * 在记录 tick {@code recordTick} 前后（{@link RoundFacts#RECORD_TICK_TOLERANCE} 以内）是否在同一时刻同时持有全部词条。
     */
    static boolean heldTogetherAround(AchievementContext context, int recordTick, String... traitIds) {
        TraitTimeline traits = context.facts().traits();
        long from = (long) recordTick - RoundFacts.RECORD_TICK_TOLERANCE;
        long to = (long) recordTick + RoundFacts.RECORD_TICK_TOLERANCE;
        Set<String> wanted = Set.of(traitIds);
        if (traits.at(from).containsAll(wanted)) {
            return true;
        }
        return traits.changes().stream().anyMatch(change -> change.tick() > from && change.tick() <= to
                && change.traitIds().containsAll(wanted));
    }

    /**
     * Whether I held all of {@code traitIds} at the same moment at some point this round.
     * 本局是否曾在同一时刻同时持有全部词条。
     */
    static boolean heldTogetherSometime(AchievementContext context, String... traitIds) {
        Set<String> wanted = Set.of(traitIds);
        return context.facts().traits().changes().stream().anyMatch(change -> change.traitIds().containsAll(wanted));
    }
}
