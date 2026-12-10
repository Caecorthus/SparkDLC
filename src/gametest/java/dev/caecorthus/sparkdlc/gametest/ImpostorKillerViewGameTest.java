package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.client.trait.instinct.ImpostorKillerView;
import dev.doctor4t.wathe.api.WatheRoles;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * The Impostor's killer view ({@link ImpostorKillerView}) as a pure rule (no client class is loaded: this runs on the
 * test server). Wathe's outline check is asked from the client thread and from other threads at once, so the scope
 * must end with the dispatch that opened it on every thread. When it did not, the client thread kept reading the
 * Impostor as a killer after the round: an Impostor Medium, dead and back in the lobby, still had the whole killer
 * shop in the inventory.
 * 内鬼的杀手视角（{@link ImpostorKillerView}），以纯规则测试（不加载任何客户端类：运行在测试服务端上）。Wathe 的描边判定会同时在
 * 客户端线程和其他线程上被询问，因此作用域在每个线程上都必须随开启它的那次分发结束。否则客户端线程在对局结束后仍把内鬼读作杀手：
 * 带内鬼的通灵师死后回到大厅，背包里仍有整排杀手商店。
 */
public final class ImpostorKillerViewGameTest implements FabricGameTest {
    private static final long WAIT_SECONDS = 10L;

    /**
     * Two threads, the second entering while the first is inside and leaving after it: nothing stays open on either.
     * 两个线程，第二个在第一个进行中进入、在它之后离开：两个线程上都不留下作用域。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void overlappingDispatchesLeaveNoScopeBehind(TestContext context) {
        UUID viewer = UUID.randomUUID();
        ExecutorService first = Executors.newSingleThreadExecutor();
        ExecutorService second = Executors.newSingleThreadExecutor();
        try {
            CountDownLatch firstInside = new CountDownLatch(1);
            CountDownLatch secondInside = new CountDownLatch(1);
            CountDownLatch firstLeft = new CountDownLatch(1);

            Future<Boolean> firstDispatch = first.submit(() -> {
                boolean inside = ImpostorKillerView.during(viewer, () -> {
                    firstInside.countDown();
                    await(secondInside, "the second dispatch never started");
                    return ImpostorKillerView.readsAsKiller(viewer);
                });
                firstLeft.countDown();
                return inside;
            });
            Future<Boolean> secondDispatch = second.submit(() -> {
                await(firstInside, "the first dispatch never started");
                return ImpostorKillerView.during(viewer, () -> {
                    secondInside.countDown();
                    await(firstLeft, "the first dispatch never ended");
                    return ImpostorKillerView.readsAsKiller(viewer);
                });
            });

            check(get(firstDispatch), "the first thread reads the viewer as a killer inside its dispatch");
            check(get(secondDispatch), "the second thread still does after the first one left");
            check(!get(first.submit(() -> ImpostorKillerView.readsAsKiller(viewer))),
                    "the first thread reads the raw role once both dispatches ended");
            check(!get(second.submit(() -> ImpostorKillerView.readsAsKiller(viewer))),
                    "so does the second thread");
            check(!ImpostorKillerView.readsAsKiller(viewer), "and a thread that never dispatched");

            // The view still works afterwards, and still ends. / 之后视角仍然生效，也仍然会结束。
            check(get(first.submit(() -> ImpostorKillerView.during(viewer,
                            () -> ImpostorKillerView.readsAsKiller(viewer)))),
                    "a later dispatch reads the viewer as a killer again");
            check(!get(first.submit(() -> ImpostorKillerView.readsAsKiller(viewer))),
                    "and ends like the first");
        } finally {
            first.shutdownNow();
            second.shutdownNow();
        }
        context.complete();
    }

    /**
     * Only the thread that dispatches reads the killer; every other thread reads the raw role meanwhile.
     * 只有进行分发的线程读到杀手；其间其他线程读到的都是原始职业。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anotherThreadReadsTheRawRoleDuringADispatch(TestContext context) {
        UUID viewer = UUID.randomUUID();
        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            boolean otherReadsKiller = ImpostorKillerView.during(viewer,
                    () -> get(other.submit(() -> ImpostorKillerView.readsAsKiller(viewer))));
            check(!otherReadsKiller, "a thread outside the dispatch reads the raw role");
        } finally {
            other.shutdownNow();
        }
        context.complete();
    }

    /**
     * Inside a dispatch only the viewer reads as Wathe's plain killer; a nested dispatch gives the outer one back.
     * 分发期间只有观察者读作 Wathe 普通杀手；嵌套分发结束后恢复外层分发。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theViewCoversOnlyTheViewerAndNestedDispatchesUnwind(TestContext context) {
        UUID viewer = UUID.randomUUID();
        UUID bystander = UUID.randomUUID();
        check(ImpostorKillerView.role(viewer, WatheRoles.CIVILIAN) == WatheRoles.CIVILIAN,
                "no dispatch, the raw role");
        ImpostorKillerView.during(viewer, () -> {
            check(ImpostorKillerView.role(viewer, WatheRoles.CIVILIAN) == WatheRoles.KILLER,
                    "the viewer reads as the plain killer");
            check(ImpostorKillerView.isRole(viewer, WatheRoles.KILLER, false)
                            && !ImpostorKillerView.isRole(viewer, WatheRoles.CIVILIAN, true),
                    "and as nothing else");
            check(ImpostorKillerView.role(bystander, WatheRoles.CIVILIAN) == WatheRoles.CIVILIAN
                            && !ImpostorKillerView.readsAsKiller(null),
                    "everyone else keeps the raw role");
            ImpostorKillerView.during(bystander, () -> {
                check(ImpostorKillerView.readsAsKiller(bystander) && !ImpostorKillerView.readsAsKiller(viewer),
                        "a nested dispatch reads its own viewer");
                return null;
            });
            check(ImpostorKillerView.readsAsKiller(viewer) && !ImpostorKillerView.readsAsKiller(bystander),
                    "and gives the outer dispatch back");
            return null;
        });
        check(!ImpostorKillerView.readsAsKiller(viewer), "the scope ends with the dispatch");
        context.complete();
    }

    private static void await(CountDownLatch latch, String what) {
        try {
            if (!latch.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new GameTestException(what);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new GameTestException(what + " (interrupted)");
        }
    }

    private static <T> T get(Future<T> future) {
        try {
            return future.get(WAIT_SECONDS * 3L, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new GameTestException("interrupted while waiting for a dispatch");
        } catch (ExecutionException exception) {
            throw new GameTestException("a dispatch failed: " + exception.getCause());
        } catch (TimeoutException exception) {
            throw new GameTestException("a dispatch never finished");
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
