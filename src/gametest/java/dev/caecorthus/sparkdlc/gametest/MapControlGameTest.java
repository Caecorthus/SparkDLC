package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.component.MapControlComponent;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Administrator map control: a closed map leaves the vote list built by Wathe's {@code startVoting} and is listed as
 * unavailable with the closed reason; open maps and maps already unavailable for their player count are untouched;
 * the closed set survives a save and load. The mixin that calls the filter is applied by the boot audit.
 * 管理员地图控制：被关闭的地图离开 Wathe {@code startVoting} 建好的投票列表，并以关闭原因列为不可用；开启的地图与已因人数
 * 不可用的地图不受影响；关闭集合在保存与读取后保持不变。调用过滤的 mixin 由启动审计确认已应用。
 */
public final class MapControlGameTest implements FabricGameTest {
    private static final Identifier CLOSED = Identifier.of("sparkdlc_gametest", "closed_map");
    private static final Identifier OPEN = Identifier.of("sparkdlc_gametest", "open_map");
    private static final Identifier TOO_SMALL = Identifier.of("sparkdlc_gametest", "too_small_map");

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aClosedMapLeavesTheVoteAndIsListedAsClosed(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        MapControlComponent state = MapControl.state(server);
        Set<Identifier> before = new TreeSet<>(state.disabledMaps());
        try {
            expect(state.setDisabled(CLOSED, true), "closing an open map changes the state");
            expect(!state.setDisabled(CLOSED, true), "closing a closed map again changes nothing");

            List<MapVotingComponent.VotingMapEntry> available = new ArrayList<>(List.of(
                    new MapVotingComponent.VotingMapEntry(CLOSED, "Closed", "", 1, 16),
                    new MapVotingComponent.VotingMapEntry(OPEN, "Open", "", 1, 16)));
            List<MapVotingComponent.UnavailableMapEntry> unavailable = new ArrayList<>(List.of(
                    new MapVotingComponent.UnavailableMapEntry(TOO_SMALL, "Too small", "max_players:2")));
            MapControl.removeClosedMaps(server, available, unavailable);

            expect(available.size() == 1 && available.get(0).dimensionId().equals(OPEN),
                    "only the open map stays in the vote, found " + available);
            expect(unavailable.size() == 2, "the closed map joins the unavailable list, found " + unavailable);
            expect(unavailable.get(0).reason().equals("max_players:2"),
                    "a map unavailable for its player count keeps Wathe's reason");
            expect(unavailable.get(1).dimensionId().equals(CLOSED)
                            && unavailable.get(1).displayName().equals("Closed")
                            && unavailable.get(1).reason().equals(MapControl.CLOSED_REASON),
                    "the closed map is listed with the closed reason, found " + unavailable.get(1));
            expect(!MapControl.CLOSED_REASON.contains(":"),
                    "the closed reason must not look like Wathe's 'min_players:N' / 'max_players:N'");

            NbtCompound saved = new NbtCompound();
            state.writeToNbt(saved, server.getRegistryManager());
            MapControlComponent loaded = new MapControlComponent(server.getScoreboard());
            loaded.readFromNbt(saved, server.getRegistryManager());
            expect(loaded.isDisabled(CLOSED) && !loaded.isDisabled(OPEN), "the closed set survives a save and load");

            expect(state.setDisabled(CLOSED, false), "opening a closed map changes the state");
            List<MapVotingComponent.VotingMapEntry> reopened = new ArrayList<>(List.of(
                    new MapVotingComponent.VotingMapEntry(CLOSED, "Closed", "", 1, 16)));
            MapControl.removeClosedMaps(server, reopened, new ArrayList<>());
            expect(reopened.size() == 1, "a reopened map takes part in the vote again");
        } finally {
            for (Identifier map : new TreeSet<>(state.disabledMaps())) {
                state.setDisabled(map, false);
            }
            for (Identifier map : before) {
                state.setDisabled(map, true);
            }
        }
        context.complete();
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
