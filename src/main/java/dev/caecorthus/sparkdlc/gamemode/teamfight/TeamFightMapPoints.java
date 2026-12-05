package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Where a point an administrator names is during a round (owner 2026-12-05). A Wathe map has three places that show
 * the same rooms: the play area, where rounds run; the reset template, which Wathe pastes over the play area
 * ({@code resetPasteOffset}) before a round; and the ready area, whose players Wathe moves into the play area
 * ({@code playAreaOffset}). Administrators mostly stand in the template when they set a map up, so a team spawn point
 * or a zone centre given there would lie outside the play area. Every such point is therefore stored in play-area
 * coordinates: one inside the play area as it is, one inside the template or the ready area moved by that area's
 * offset, and anything else, or anything that does not end up inside the play area, is refused.
 * <p>
 * 管理员指定的点在对局中位于何处（所有者 2026-12-05）。一张 Wathe 地图有三处呈现相同房间的地方：对局进行的游玩区域；重置模板，
 * Wathe 在对局前把它粘贴到游玩区域上（{@code resetPasteOffset}）；以及准备区域，Wathe 把其中的玩家移入游玩区域
 * （{@code playAreaOffset}）。管理员布置地图时多半站在模板里，在那里给出的团队出生点或缩圈圆心会落在游玩区域之外。因此这类点一律
 * 以游玩区域坐标保存：位于游玩区域内的原样保存，位于模板或准备区域内的按该区域的偏移平移，其余的点、或平移后不在游玩区域内的点
 * 一概拒绝。
 */
public final class TeamFightMapPoints {
    // A player standing on the top or the edge of an area is still in it. / 站在区域顶面或边缘的玩家仍算在区域内。
    private static final double EDGE = 1.0E-3;

    /** Where the administrator's point was. / 管理员给出的点原本所在的区域。 */
    public enum Origin {
        PLAY_AREA,
        TEMPLATE,
        READY_AREA
    }

    /** The point in play-area coordinates, and where it came from. / 游玩区域坐标下的点及其来源。 */
    public record Resolved(Vec3d point, Origin origin) {
    }

    private TeamFightMapPoints() {
    }

    /**
     * The play-area point of {@code point}, or null when it belongs to none of the three areas or does not end up
     * inside the play area. {@code horizontalOnly} ignores the height (a zone centre has none).
     * {@code point} 对应的游玩区域内的点；不属于三个区域中的任何一个、或换算后不在游玩区域内时为 null。
     * {@code horizontalOnly} 忽略高度（缩圈圆心没有高度）。
     */
    public static @Nullable Resolved resolve(World world, Vec3d point, boolean horizontalOnly) {
        MapVariablesWorldComponent map = MapVariablesWorldComponent.KEY.get(world);
        Box playArea = map.getPlayArea();
        if (playArea == null) {
            return null;
        }
        if (inside(playArea, point, horizontalOnly)) {
            return new Resolved(point, Origin.PLAY_AREA);
        }
        Resolved fromTemplate = moved(playArea, map.getResetTemplateArea(), map.getResetPasteOffset(), point,
                horizontalOnly, Origin.TEMPLATE);
        if (fromTemplate != null) {
            return fromTemplate;
        }
        return moved(playArea, map.getReadyArea(), map.getPlayAreaOffset(), point, horizontalOnly,
                Origin.READY_AREA);
    }

    /** Whether a stored point is inside the map's play area as it is now. / 已保存的点是否位于地图当前的游玩区域内。 */
    public static boolean inPlayArea(World world, double x, double y, double z) {
        Box playArea = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        return playArea != null && inside(playArea, new Vec3d(x, y, z), false);
    }

    private static @Nullable Resolved moved(Box playArea, @Nullable Box area, @Nullable Vec3i offset, Vec3d point,
                                            boolean horizontalOnly, Origin origin) {
        if (area == null || offset == null || !inside(area, point, horizontalOnly)) {
            return null;
        }
        Vec3d moved = point.add(offset.getX(), horizontalOnly ? 0 : offset.getY(), offset.getZ());
        return inside(playArea, moved, horizontalOnly) ? new Resolved(moved, origin) : null;
    }

    private static boolean inside(Box box, Vec3d point, boolean horizontalOnly) {
        return point.x >= box.minX - EDGE && point.x <= box.maxX + EDGE
                && point.z >= box.minZ - EDGE && point.z <= box.maxZ + EDGE
                && (horizontalOnly || (point.y >= box.minY - EDGE && point.y <= box.maxY + EDGE));
    }
}
