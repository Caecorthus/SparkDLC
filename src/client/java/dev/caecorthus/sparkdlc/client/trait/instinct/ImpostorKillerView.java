package dev.caecorthus.sparkdlc.client.trait.instinct;

import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Impostor instinct takes the killer's path. While Wathe dispatches {@code GetInstinctHighlight} for a living Impostor
 * viewer holding the instinct key, that viewer's raw role reads as Wathe's plain killer
 * ({@code GameWorldComponent#getRole(UUID)} / {@code #isRole(UUID, Role)}), so every listener answers exactly as for a
 * real killer: killer-gated reveals (NoellesRoles' Undercover cohort, the Coroner disguise) apply, every
 * hide (Survival Master, the Stowaway, the Jester Moment) applies, and the Impostor's own civilian-role
 * highlights stay off while the key is held. Nothing else changes: the scope covers only that dispatch on the thread
 * that opened it and only the local viewer's UUID; without the key, and on every server or other thread, roles are raw.
 * <p>The scope is kept per thread. Wathe's outline check ({@code MinecraftClient#hasOutline}) is also asked off the
 * client thread (Entity Culling's CullThread asks it for every rendered entity, T-0017), so two dispatches overlap.
 * One shared scope let the second thread save the first one's scope as its "outer" and put it back after the first
 * had left: the client thread then read the Impostor as a killer for good, and the whole killer shop stood in the
 * inventory, back in the lobby too.
 * 内鬼本能走杀手的路径。Wathe 为按住本能键的存活内鬼观察者分发 {@code GetInstinctHighlight} 期间，该观察者的原始职业
 * 读作 Wathe 普通杀手（{@code GameWorldComponent#getRole(UUID)} / {@code #isRole(UUID, Role)}），因此每个监听器的结果
 * 都与真杀手完全相同：只给杀手看的结果（NoellesRoles 卧底同伙、验尸官伪装）生效，所有隐藏（生存大师、
 * 偷渡客、小丑时刻）生效，按住本能键时内鬼自身平民职业的高亮不显示。其余一律不变：作用域只覆盖开启它的线程上
 * 的这一次分发，且只针对本地观察者的 UUID；不按键时，以及在服务端或其他线程上，职业都保持原始值。
 * <p>作用域按线程保存。Wathe 的描边判定（{@code MinecraftClient#hasOutline}）也会在客户端线程之外被询问（Entity Culling 的
 * CullThread 会对每个渲染实体询问，T-0017），因此两次分发会重叠。原先共用一个作用域时，第二个线程会把第一个线程的作用域当作
 * 自己的“外层”保存，并在第一个线程离开之后再放回去：客户端线程从此一直把内鬼读作杀手，背包里出现整排杀手商店，回到大厅后也在。
 */
public final class ImpostorKillerView {
    /**
     * The viewer whose dispatch is open on this thread; unset outside one. / 本线程上正在分发的观察者；分发之外不设值。
     */
    private static final ThreadLocal<UUID> SCOPE_VIEWER = new ThreadLocal<>();
    /**
     * Dispatches open on any thread: the hot path's one cheap read, zero nearly always.
     * 所有线程上正在进行的分发数：热路径上唯一一次廉价读取，几乎总是 0。
     */
    private static final AtomicInteger OPEN_SCOPES = new AtomicInteger();

    private ImpostorKillerView() {
    }

    /** Runs the event dispatch with the viewer read as a plain killer; restores any outer scope. / 以普通杀手身份运行事件分发，并恢复外层作用域。 */
    public static <T> T during(UUID viewer, Supplier<T> dispatch) {
        UUID outerViewer = SCOPE_VIEWER.get();
        // The viewer first, the count second: a reader that sees the count always finds its own thread's viewer.
        // 先设观察者再计数：读到计数的读取方一定能读到本线程的观察者。
        SCOPE_VIEWER.set(viewer);
        OPEN_SCOPES.incrementAndGet();
        try {
            return dispatch.get();
        } finally {
            OPEN_SCOPES.decrementAndGet();
            if (outerViewer == null) {
                SCOPE_VIEWER.remove();
            } else {
                SCOPE_VIEWER.set(outerViewer);
            }
        }
    }

    /**
     * Hot path (every {@code getRole}/{@code isRole} on the client JVM, the integrated server included): one counter
     * read while no dispatch is open anywhere, the thread's own scope only while one is.
     * 热路径（客户端 JVM 上的每次 {@code getRole}/{@code isRole}，含集成服务端）：没有任何分发进行时只读一次计数，
     * 有分发进行时才读取本线程自己的作用域。
     */
    public static boolean readsAsKiller(@Nullable UUID uuid) {
        return uuid != null && OPEN_SCOPES.get() != 0 && uuid.equals(SCOPE_VIEWER.get());
    }

    public static @Nullable Role role(@Nullable UUID uuid, @Nullable Role raw) {
        return readsAsKiller(uuid) ? WatheRoles.KILLER : raw;
    }

    public static boolean isRole(@Nullable UUID uuid, @Nullable Role role, boolean raw) {
        return readsAsKiller(uuid) ? role == WatheRoles.KILLER : raw;
    }
}
