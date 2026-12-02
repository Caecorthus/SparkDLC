package dev.caecorthus.sparkdlc.client.sabotage.linesight;

/**
 * Pure rules of the blackout line vision (owner 2026-12-02): who draws it on this client, how far it reaches, how the
 * terrain fog is lifted for it and how a failed pipeline backs off. The server decides who is granted the view; these
 * rules only add the client-side gates that the server cannot see (camera, shader pack, the Blind's own view).
 * 熄灯线条视野（所有者 2026-12-02）的纯规则：本客户端是否绘制、可见距离、为它抬高地形雾的方式，以及管线失败后的退避。
 * 由服务端决定谁获得该视野；这些规则只补充服务端看不到的客户端条件（镜头、光影包、盲人自己的视图）。
 */
public final class BlackoutLineSightClientRules {
    /** Lines are drawn on blocks up to this distance from the camera. / 只为距镜头这么远以内的方块画线。 */
    public static final float RADIUS = 8.0f;
    /** Line brightness up to {@link #FULL_BRIGHTNESS_RADIUS}. / {@link #FULL_BRIGHTNESS_RADIUS} 以内的线条亮度。 */
    public static final float PEAK_BRIGHTNESS = 0.7f;
    /** Lines keep {@link #PEAK_BRIGHTNESS} up to here, then fade to 0 at {@link #RADIUS}. / 此距离内保持峰值亮度，之后到 {@link #RADIUS} 渐隐为 0。 */
    public static final float FULL_BRIGHTNESS_RADIUS = 2.0f;
    /**
     * Block entities (Wathe doors, chests, beds) within this distance of the camera are drawn again into the captured
     * depth: a little more than {@link #RADIUS}, because a door's entity sits at its foot.
     * 距镜头这么远以内的方块实体（Wathe 门、箱子、床）会再画进捕获的深度：比 {@link #RADIUS} 略大，因为门的方块实体在门脚。
     */
    public static final double BLOCK_ENTITY_REACH = 10.0;
    /** Extra fog reach beyond {@link #RADIUS} so no section with a visible block is culled. / 超出 {@link #RADIUS} 的额外雾距离，保证含可见方块的区块段不被剔除。 */
    public static final float FOG_MARGIN = 16.0f;
    /** Rebuild backoff after a pipeline failure. / 管线失败后重建的退避时间。 */
    public static final int FIRST_RETRY_SECONDS = 2;
    public static final int MAX_RETRY_SECONDS = 30;

    private BlackoutLineSightClientRules() {
    }

    /**
     * Whether this client draws the lines this frame: the server granted them, a round runs, the local player is
     * playing, alive and no spectator, the camera is that player (not a Seeker device, a possession or the crow), the
     * Blind's own view is off, the player has no Night Vision, and no Iris shader pack is in use (or Iris cannot be
     * asked). Anything else draws nothing, so the frame stays the normal dark one.
     * 本帧本客户端是否画线：服务端已给予、对局进行中、本地玩家参与且存活且非旁观者、镜头就是该玩家（不是搜寻者设备、附身或乌鸦）、
     * 盲人自己的视图未开启、玩家没有夜视，且没有使用 Iris 光影包（或无法询问 Iris）。其他情况一律不画，画面保持普通的黑暗。
     */
    public static boolean draws(boolean granted, boolean roundRunning, boolean playingAndAlive, boolean spectator,
                                boolean cameraOnSelf, boolean blindViewActive, boolean nightVision,
                                boolean shaderPackInUse) {
        return granted && roundRunning && playingAndAlive && !spectator && cameraOnSelf && !blindViewActive
                && !nightVision && !shaderPackInUse;
    }

    /**
     * The terrain fog end handed to {@code setupTerrain} while the view is active: at least {@link #RADIUS} +
     * {@link #FOG_MARGIN}, so Sodium's fog occlusion (which searches sections only up to {@code fogEnd + 0.5}) keeps every
     * section with a block in reach; never lowers a longer fog and never returns NaN.
     * 视图生效时交给 {@code setupTerrain} 的地形雾终点：至少为 {@link #RADIUS} + {@link #FOG_MARGIN}，使 Sodium 的雾遮挡
     * （只搜索 {@code 雾终点 + 0.5} 以内的区块段）保留含可达方块的每个区块段；不会降低更远的雾，也不会返回 NaN。
     */
    public static float liftedFogEnd(float currentEnd) {
        float floor = RADIUS + FOG_MARGIN;
        return Float.isNaN(currentEnd) ? floor : Math.max(currentEnd, floor);
    }

    /**
     * After {@code setupTerrain}: put the saved fog end back only when the value is still the one this view wrote, so a
     * change made by someone else in between is kept.
     * {@code setupTerrain} 之后：只有当前值仍是本视图写入的值时才恢复保存的雾终点，期间别人做的改动保持不变。
     */
    public static boolean restoresFogEnd(float currentEnd, float liftedEnd) {
        return Float.compare(currentEnd, liftedEnd) == 0;
    }

    /**
     * Whether a block entity whose block centre is at {@code (dx, dy, dz)} from the camera is drawn into the depth.
     * 方块中心相对镜头为 {@code (dx, dy, dz)} 的方块实体是否画进深度。
     */
    public static boolean blockEntityInReach(double dx, double dy, double dz) {
        return dx * dx + dy * dy + dz * dz <= BLOCK_ENTITY_REACH * BLOCK_ENTITY_REACH;
    }

    /**
     * Seconds the view stays off after its {@code failures}-th pipeline failure: 2, 4, 8, 16, then
     * {@link #MAX_RETRY_SECONDS}, like the Blind's echo view.
     * 第 {@code failures} 次管线失败后视图保持关闭的秒数：2、4、8、16，之后为 {@link #MAX_RETRY_SECONDS}，与盲人回声视图相同。
     */
    public static int retryDelaySeconds(int failures) {
        int doublings = Math.min(Math.max(failures, 1) - 1, 5);
        return Math.min(FIRST_RETRY_SECONDS << doublings, MAX_RETRY_SECONDS);
    }
}
