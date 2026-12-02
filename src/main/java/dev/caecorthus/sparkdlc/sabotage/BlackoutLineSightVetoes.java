package dev.caecorthus.sparkdlc.sabotage;

import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Blinding that is not vanilla Blindness and still keeps a player fully blind during a blackout. Vanilla Blindness
 * from any source other than the blackout is noticed on its own ({@link BlackoutBlindnessLedger}); a feature that
 * blacks the screen out some other way (a full-screen overlay driven by its own state) registers here, from its own
 * wiring, a question "is my blinding on this player right now". The sabotage feature names no role.
 * 不是原版失明、但在熄灯中仍应让玩家保持完全失明的致盲。熄灯以外任何来源的原版失明会被自动察觉（见
 * BlackoutBlindnessLedger）；以其他方式让屏幕变黑的功能（由自身状态驱动的全屏遮罩）在自己的装配中向此处注册一个问题：
 * “我的致盲此刻是否作用在该玩家身上”。破坏功能不引用任何职业。
 *
 * <p>Server thread only; asked for each player every tick of a blackout, so a registrant answers from state it
 * already holds (a component flag), never by scanning.
 * 仅限服务端线程；熄灯期间每刻都会为每名玩家询问，因此注册方应直接用已持有的状态（组件标志）回答，不得扫描。</p>
 */
public final class BlackoutLineSightVetoes {
    private static final List<Predicate<ServerPlayerEntity>> VETOES = new CopyOnWriteArrayList<>();

    private BlackoutLineSightVetoes() {
    }

    /** Adds a blinding source; true withholds line vision from that player. / 添加一个致盲来源；返回 true 即不给该玩家线条视野。 */
    public static void register(Predicate<ServerPlayerEntity> blindedNow) {
        VETOES.add(blindedNow);
    }

    static boolean vetoed(ServerPlayerEntity player) {
        for (Predicate<ServerPlayerEntity> veto : VETOES) {
            if (veto.test(player)) {
                return true;
            }
        }
        return false;
    }
}
