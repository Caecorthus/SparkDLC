package dev.caecorthus.sparkdlc.guidebook;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

public final class GuidebookSessionState {
    private final Set<String> observedRoleIds = new LinkedHashSet<>();
    private final Set<String> observedTraitIds = new LinkedHashSet<>();
    private final Set<String> expandedNodeIds = new LinkedHashSet<>();

    private boolean roundActive;
    private String currentRoleId;
    private GuidebookTab selectedTab;
    private String selectedEntryId;
    private @Nullable String selectedGroup;
    private int selectedPage;
    private int leftScroll;
    private int rightScroll;
    private int observationRevision;
    // Independent of selectedEntryId: the player may dismiss the entry, so the round's first-open auto-location
    // must be its own flag. 独立于 selectedEntryId：玩家可能关闭正文，因此每局的首次打开自动定位必须是独立的标记。
    private boolean firstOpenConsumed;
    // Survives clear(): the lobby and title screen keep showing the last round's decorations.
    // 不随 clear() 重置：大厅与标题界面沿用上一局的点缀。
    private long roundSeed = 0x5EED;

    public void startRound() {
        startRound(System.nanoTime() ^ (System.currentTimeMillis() << 20));
    }

    /** A round with a known seed (tests, replays). 指定种子的一局。 */
    public void startRound(long seed) {
        clear();
        roundActive = true;
        roundSeed = seed;
    }

    /** Seed that picks this round's decoration variants; kept after the round ends. 本局点缀的种子，局后保留。 */
    public long roundSeed() {
        return roundSeed;
    }

    public void endRound() {
        clear();
    }

    public void disconnect() {
        clear();
    }

    public boolean roundActive() {
        return roundActive;
    }

    public void observe(String roleId, Collection<String> ownerVisibleOrRevealedTraitIds) {
        if (!roundActive) {
            return;
        }

        // Empty death/sync observations never erase discoveries from this round.
        // 死亡或同步空档中的空观察不会抹去本局已经发现的内容。
        if (isPresent(roleId)) {
            if (observedRoleIds.add(roleId)) {
                observationRevision++;
            }
            currentRoleId = roleId;
        }
        if (ownerVisibleOrRevealedTraitIds != null) {
            for (String traitId : ownerVisibleOrRevealedTraitIds) {
                if (isPresent(traitId) && observedTraitIds.add(traitId)) {
                    observationRevision++;
                }
            }
        }
    }

    /**
     * Changes whenever the observed role or trait sets change, so per-frame readers can skip copying them.
     * 已观察的身份或词条集合发生变化时随之改变，逐帧读取方可据此跳过集合复制。
     */
    public int observationRevision() {
        return observationRevision;
    }

    public Set<String> observedRoleIds() {
        return immutableSnapshot(observedRoleIds);
    }

    public Set<String> observedTraitIds() {
        return immutableSnapshot(observedTraitIds);
    }

    public Optional<String> currentRoleId() {
        return Optional.ofNullable(currentRoleId);
    }

    /**
     * Consumes this round's first full-guide opening and points it at the player's current role entry: the entry
     * (also remembered as the round's selection, so closing and reopening keeps it), the directory group whose row
     * the reader should reveal, and that group's root. Empty once the first opening is consumed, when the entry is
     * not in the catalog, or while no role is observed — opening the guide before the role sync arrives does not
     * spend the flag, so the opening right after the role arrives still locates it.
     * 消费本局第一次完整指南打开并指向玩家当前身份条目：条目本身（同时记为本局选中项，关闭后重开仍保留）、正文应
     * 滚动显示的目录分组及其根目录。首次打开已消费、条目不在目录中或尚未观察到身份时返回空——在身份同步到达前
     * 打开指南不会消耗该标记，因此身份到达后的下一次打开仍会定位。
     */
    public Optional<FirstOpenTarget> consumeFirstOpenTarget(GuidebookCatalog catalog) {
        if (!roundActive || firstOpenConsumed || currentRoleId == null) {
            return Optional.empty();
        }
        return catalog.find(currentRoleId).map(entry -> {
            firstOpenConsumed = true;
            rememberSelection(entry.tab(), entry.id());
            String group = null;
            String root = null;
            for (String candidate : GuidebookNavigation.groupsFor(entry)) {
                if (candidate.startsWith("roles.")) {
                    group = candidate;
                    break;
                }
                if (group == null) {
                    group = candidate;
                }
            }
            if (group != null) {
                int dot = group.indexOf('.');
                root = dot > 0 ? group.substring(0, dot) : group;
            }
            return new FirstOpenTarget(entry, group, root);
        });
    }

    public void rememberSelection(GuidebookTab tab, String entryId) {
        rememberSelection(tab, entryId, null);
    }

    public void rememberSelection(GuidebookTab tab, String entryId, @Nullable String group) {
        if (!roundActive) {
            return;
        }
        selectedTab = Objects.requireNonNull(tab, "tab");
        String nextEntryId = Objects.requireNonNull(entryId, "entryId");
        if (!nextEntryId.equals(selectedEntryId)) {
            selectedPage = 0;
            rightScroll = 0;
        }
        selectedEntryId = nextEntryId;
        selectedGroup = group;
    }

    public Optional<String> selectedGroup() {
        return Optional.ofNullable(selectedGroup);
    }

    public void rememberViewPosition(int page, int left, int right) {
        if (!roundActive) {
            return;
        }
        selectedPage = Math.max(0, page);
        leftScroll = Math.max(0, left);
        rightScroll = Math.max(0, right);
    }

    public Optional<GuidebookTab> selectedTab() {
        return Optional.ofNullable(selectedTab);
    }

    public Set<String> expandedNodeIds() {
        return immutableSnapshot(expandedNodeIds);
    }

    public void rememberExpandedNodes(Collection<String> ids) {
        if (roundActive) {
            Set<String> snapshot = Set.copyOf(ids);
            expandedNodeIds.clear();
            expandedNodeIds.addAll(snapshot);
        }
    }

    /** Dismiss the article without resetting the directory. 关闭正文但保留目录位置。 */
    public void dismissEntry() {
        selectedTab = null;
        selectedEntryId = null;
        selectedGroup = null;
        selectedPage = 0;
        rightScroll = 0;
    }

    public Optional<String> selectedEntryId() {
        return Optional.ofNullable(selectedEntryId);
    }

    public int selectedPage() {
        return selectedPage;
    }

    public int leftScroll() {
        return leftScroll;
    }

    public int rightScroll() {
        return rightScroll;
    }

    private void clear() {
        roundActive = false;
        if (!observedRoleIds.isEmpty() || !observedTraitIds.isEmpty()) {
            observationRevision++;
        }
        observedRoleIds.clear();
        observedTraitIds.clear();
        expandedNodeIds.clear();
        currentRoleId = null;
        dismissEntry();
        leftScroll = 0;
        firstOpenConsumed = false;
    }

    /**
     * Where the round's first full-guide opening lands. {@code group} and {@code root} are the directory ids to
     * expand ({@code null} when the entry files under no group); the screen owns how those ids become tree keys.
     * 本局第一次完整指南打开的落点。{@code group} 与 {@code root} 是需要展开的目录 id（条目不属于任何分组时为
     * {@code null}）；这些 id 如何变成目录树键由界面决定。
     */
    public record FirstOpenTarget(GuidebookEntry entry, String group, String root) {
    }

    private static boolean isPresent(String id) {
        return id != null && !id.isBlank();
    }

    private static Set<String> immutableSnapshot(Set<String> values) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(values));
    }
}
