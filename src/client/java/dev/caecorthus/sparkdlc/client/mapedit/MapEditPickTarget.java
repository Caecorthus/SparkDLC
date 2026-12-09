package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;

/**
 * What a pick in the world will write into when it completes. Area targets consume the two clicked corners (pos1
 * and pos2); position targets are captured by standing still — the player's feet and the direction they face.
 * 世界里的一次取点完成时写入的目标。区域目标消费两次点击的角（pos1 与 pos2）；位置目标以站定取点捕获——玩家的脚下位置与其朝向。
 */
public sealed interface MapEditPickTarget {

    /** A box field of a map config tree ({@code playArea}) or of the lobby ({@code readyArea}). / 地图配置树（{@code playArea}）或大厅（{@code readyArea}）的一个盒子字段。 */
    record Area(Scope scope, String variablesKey) implements MapEditPickTarget {
    }

    /** An oriented position field of a map config tree ({@code spawnPos}/{@code spectatorSpawnPos}). / 地图配置树的带朝向位置字段。 */
    record Pos(String variablesKey) implements MapEditPickTarget {
    }

    /** One spawn point of one room; {@code spawnIndex} of {@link #ADD_SPAWN} appends instead of replacing. / 某房间的某个落点；{@code spawnIndex} 为 {@link #ADD_SPAWN} 时是追加而非替换。 */
    record RoomSpawn(int roomIndex, int spawnIndex) implements MapEditPickTarget {
        public static final int ADD_SPAWN = -1;
    }

    enum Scope {
        MAP,
        LOBBY
    }

    /** The translation key suffix of the field this target writes, for the pick hint. / 该目标写入字段的翻译键后缀，供取点提示使用。 */
    default String fieldKey() {
        return switch (this) {
            case Area area -> area.variablesKey();
            case Pos pos -> pos.variablesKey();
            case RoomSpawn roomSpawn -> "roomSpawn";
        };
    }

    /** True for the two-corner capture; false for the stand-still capture. / 两角捕获为真；站定捕获为假。 */
    default boolean areaPick() {
        return this instanceof Area;
    }

    /** The world the capture belongs to: the lobby for its area, the editing copy for everything else. / 捕获所属的世界：大厅区域属于大厅，其余一切属于编辑副本。 */
    default Scope scope() {
        return this instanceof Area area ? area.scope() : Scope.MAP;
    }

    static Area playArea() {
        return new Area(Scope.MAP, MapEditConfig.Field.PLAY_AREA.variablesKey());
    }

    static Area lobbyReadyArea() {
        return new Area(Scope.LOBBY, "readyArea");
    }

    static Pos spawnPos() {
        return new Pos(MapEditConfig.Field.SPAWN_POS.variablesKey());
    }

    static Pos spectatorSpawnPos() {
        return new Pos(MapEditConfig.Field.SPECTATOR_SPAWN_POS.variablesKey());
    }
}
