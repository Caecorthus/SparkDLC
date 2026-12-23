package dev.caecorthus.sparkdlc.cooldown.provider;

import dev.caecorthus.sparkdlc.cooldown.api.FunctionRoleSkillCooldownStore;
import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.OptionalInt;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.ObjIntConsumer;
import java.util.function.ObjLongConsumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/**
 * Adapts a role's counter to the default raise and extend operations. Both end in the same owner setter.
 * The nominal and state stay lazy: registering a store must not initialize the player's component.
 * 将职业计时器接入默认的抬高和延长操作，两者都通过所属职业的同一 setter 写入。
 * 标准冷却和状态按需读取，注册存储时不得提前初始化玩家组件。
 */
final class RoleSkillCounters {
    private RoleSkillCounters() {
    }

    /** Raw role only, never the Black Raven's acting overlay. / 只查真实职业，不含黑羽鸦扮演的职业。 */
    static Predicate<ServerPlayerEntity> activeRole(Predicate<@Nullable Role> matches) {
        return whileActive((game, player) -> matches.test(game.getRole(player)));
    }

    /** The holder check runs only in an ACTIVE round. / 仅在 ACTIVE 回合内运行持有者判定。 */
    static Predicate<ServerPlayerEntity> whileActive(BiPredicate<GameWorldComponent, ServerPlayerEntity> holder) {
        return player -> {
            GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
            return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && holder.test(game, player);
        };
    }

    /** The counter's setter receives ticks as given. / 计数 setter 原样接收 ticks。 */
    static <S> RoleSkillCooldownStore exact(
            Identifier id, Predicate<ServerPlayerEntity> holder, IntSupplier nominal,
            Function<ServerPlayerEntity, S> state, ToIntFunction<S> remaining, ObjIntConsumer<S> setter
    ) {
        return new FunctionRoleSkillCooldownStore(id, holder,
                player -> remaining.applyAsInt(state.apply(player)), player -> OptionalInt.of(nominal.getAsInt()),
                (player, ticks) -> setter.accept(state.apply(player), ticks));
    }

    /** The counter's setter receives max(0, ticks). / 计数 setter 接收 max(0, ticks)。 */
    static <S> RoleSkillCooldownStore clampedAtZero(
            Identifier id, Predicate<ServerPlayerEntity> holder, IntSupplier nominal,
            Function<ServerPlayerEntity, S> state, ToIntFunction<S> remaining, ObjIntConsumer<S> setter
    ) {
        return exact(id, holder, nominal, state, remaining,
                (current, ticks) -> setter.accept(current, Math.max(0, ticks)));
    }

    /**
     * Read and raise the same absolute deadline on the server world clock. A write reads state once and only
     * moves the deadline later, so a covered floor neither shortens the cooldown nor syncs it.
     * 按服务端世界时间读取和推后同一个绝对就绪刻。写入时只取一次状态，且仅在就绪刻更晚时更新，
     * 因而已有冷却覆盖下限时既不缩短，也不同步。
     */
    static <S> RoleSkillCooldownStore raisedReadyTick(
            Identifier id, Predicate<ServerPlayerEntity> holder, IntSupplier nominal,
            Function<ServerPlayerEntity, S> state, ToLongFunction<S> readyTick, ObjLongConsumer<S> setReadyTick
    ) {
        return new FunctionRoleSkillCooldownStore(id, holder, player -> {
            long ready = readyTick.applyAsLong(state.apply(player));
            return RoleSkillCooldownStore.remainingUntil(ready, player.getServerWorld().getTime());
        }, player -> OptionalInt.of(nominal.getAsInt()), (player, ticks) -> {
            S current = state.apply(player);
            ForcedCooldownMath.raiseReadyTick(readyTick.applyAsLong(current), player.getServerWorld().getTime(), ticks)
                    .ifPresent(ready -> setReadyTick.accept(current, ready));
        });
    }
}
