/*
 * Derived from StarRailExpress DIORoleData (hasSunlightCover and the daylight check of serverTick) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.effect.PotionShellBurn;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

/**
 * Dio burns in daylight (白天自燃, owner 2026-12-09). Once a second (server ticks, so nothing here depends on world
 * time), for a living Dio of an ACTIVE round and never while a time stop runs: day ({@code World#isDay}) and nothing
 * but air and barriers anywhere above his head means exposed (any other block, glass included, is cover; sky light,
 * weather and the map are not read, as in StarRailExpress).
 * <ul>
 *   <li>Exposed: harmless visible fire ({@link PotionShellBurn#ignite}; a round has no vanilla fire damage) and the
 *   exposure counter +1. In shade or at night the counter falls 1 a second down to 0.</li>
 *   <li>The harm is one attack with no killer and its own reason {@code sparkdlc:dio_sunlight}, built the Incendiary
 *   Grenade's way: {@link Attacks#landsOnPool} is the one mode gate; on the pool every exposed second lands
 *   {@link DioRules#sunPoints} unarmoured on each part (20 s empty a fresh pool), elsewhere the same strike is the kill
 *   call once the counter reaches 20, and the counter starts again. It meets the protections and every death-saver,
 *   the Final Carnival included, like any attack.</li>
 * </ul>
 * 迪奥在白天自燃（所有者 2026-12-09）。每秒一次（按服务器刻计数，因此这里的一切都不依赖世界时间），只针对 ACTIVE 回合中存活的迪奥，
 * 且时停进行期间从不执行：白天（{@code World#isDay}）且头顶之上只有空气与屏障即为暴露（其他任何方块——包括玻璃——都算遮挡；与
 * StarRailExpress 一样，不读取天空光照、天气与地图）。
 * <ul>
 *   <li>暴露时：无害的可见火焰（{@link PotionShellBurn#ignite}；对局中没有原版火焰伤害），暴露计数 +1。在阴影中或夜晚，计数每秒
 *   减 1，直到 0。</li>
 *   <li>伤害是一次没有凶手、带有自身死因 {@code sparkdlc:dio_sunlight} 的攻击，按燃烧手雷的方式构造：{@link Attacks#landsOnPool}
 *   是唯一的模式关口；在血量池上，暴露的每一秒在每个部位落下 {@link DioRules#sunPoints} 的无护甲伤害（20 秒耗尽一个完整血量池），
 *   否则同一次攻击在计数到 20 时作为击杀调用落下，计数重新开始。它与任何攻击一样会遇到各项保护与所有保命效果，包括最后的狂欢。</li>
 * </ul>
 */
public final class DioSunlightService {
    private static boolean registered;

    private DioSunlightService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(DioSunlightService::tick);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTicks() % DioRules.SUN_CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            ServerWorld world = player.getServerWorld();
            // The role check comes first: no other role is asked anything else.
            // 先判职业：其他职业不会被询问任何别的事。
            if (DioRules.isDio(GameWorldComponent.KEY.get(world).getRole(player))) {
                second(player, world.isDay());
            }
        }
    }

    /**
     * One second of {@code dio}'s day or night. {@code day} is the world's answer ({@code World#isDay}); everything
     * else is read here.
     * {@code dio} 的白天或夜晚的一秒。{@code day} 是世界给出的答案（{@code World#isDay}）；其余一切都在这里读取。
     */
    public static void second(ServerPlayerEntity dio, boolean day) {
        ServerWorld world = dio.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!DioRules.isDio(game.getRole(dio))) {
            return;
        }
        DioComponent state = DioComponent.KEY.get(dio);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || !GameFunctions.isPlayerPlayingAndAlive(dio)
                || dio.isSpectator()) {
            state.setSunExposure(0);
            return;
        }
        // A time stop holds the sun as it holds everything else: the counter neither rises nor falls.
        // 时停像定住其他一切那样定住太阳：计数既不升也不降。
        if (TimeStops.isActive(dio)) {
            return;
        }
        if (!DioRules.sunBurns(day, day && isCovered(dio), false)) {
            state.setSunExposure(state.sunExposure() - 1);
            return;
        }
        int exposure = state.sunExposure() + 1;
        state.setSunExposure(exposure);
        PotionShellBurn.ignite(dio, DioRules.SUN_IGNITE_TICKS);
        Identifier reason = SparkDlcDeathReasons.DIO_SUNLIGHT;
        if (Attacks.landsOnPool(dio, null, reason)) {
            if (strike(dio, DioRules.sunPoints(exposure)).victimDied(dio)) {
                state.setSunExposure(0);
            }
        } else if (exposure >= DioRules.SUN_LETHAL_SECONDS) {
            state.setSunExposure(0);
            strike(dio, DioRules.sunPoints(DioRules.SUN_LETHAL_SECONDS));
        }
    }

    /**
     * Cover: any block that is neither air nor a barrier, anywhere above the block his eyes are in.
     * 遮挡：眼睛所在方块之上任何既不是空气也不是屏障的方块。
     */
    static boolean isCovered(ServerPlayerEntity dio) {
        ServerWorld world = dio.getServerWorld();
        BlockPos eyes = BlockPos.ofFloored(dio.getEyePos());
        // The surface heightmap is the first air block above the highest non-air block of the column.
        // 地表高度图给出该列最高非空气方块之上的第一个空气方块。
        int top = world.getTopY(Heightmap.Type.WORLD_SURFACE, eyes.getX(), eyes.getZ());
        BlockPos.Mutable pos = new BlockPos.Mutable(eyes.getX(), eyes.getY() + 1, eyes.getZ());
        for (int y = eyes.getY() + 1; y < top; y++) {
            pos.setY(y);
            BlockState block = world.getBlockState(pos);
            if (!block.isAir() && !block.isOf(Blocks.BARRIER)) {
                return true;
            }
        }
        return false;
    }

    /** The burn as one attack (see the class comment): nobody is the killer. / 把灼烧作为一次攻击（见类注释）：没有凶手。 */
    private static AttackOutcome strike(ServerPlayerEntity dio, int[] points) {
        Identifier reason = SparkDlcDeathReasons.DIO_SUNLIGHT;
        BodyHit hit = BodyHit.of(dio, dio.getServerWorld().getDamageSources().generic(), null, reason)
                .unarmoredOnEachPart(points)
                .build();
        return Attacks.strike(hit, () -> GameFunctions.killPlayer(dio, true, null, reason));
    }
}
