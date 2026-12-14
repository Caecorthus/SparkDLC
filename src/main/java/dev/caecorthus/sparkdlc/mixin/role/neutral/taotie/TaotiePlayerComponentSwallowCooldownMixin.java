package dev.caecorthus.sparkdlc.mixin.role.neutral.taotie;

import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieRules;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.agmas.noellesroles.taotie.TaotiePlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}), owner request 2026-12-13: the Taotie's swallow
 * cooldown is a fixed 45 s that loses 7 s per successful swallow this round, down to 5 s
 * ({@link TaotieRules#swallowCooldownTicks}); the 60 s opening cooldown NoellesRoles writes at role assignment stays.
 * It replaces NoellesRoles' player-count formula by owning the private {@code calculatedSwallowCooldown} itself, so
 * every reader keeps working unchanged: the successful swallow's own {@code swallowCooldown = calculatedSwallowCooldown},
 * the Iron Man, whiskey and Bodyguard refusals and the Democracy Shield refusal ({@code TaotieSwallowBodyguardMixin}),
 * which all reuse it, and {@code TaotiePlayerComponentAccessor}'s readers (the Seeker car and Partygoer swallows and the
 * forced-cooldown nominal), which now see the current step.
 * <ul>
 *   <li>{@code initializeForGame} TAIL (after NoellesRoles' {@code clamp(60 - players, 20, 50)} write) and {@code reset}
 *   TAIL: the count goes back to 0 and the cooldown to 45 s.</li>
 *   <li>{@code swallowPlayer}: right before its single {@code SwallowedPlayerComponent.setSwallowed} call, which only the
 *   successful path reaches (after every distance, sight, target and protection check), the count goes up and the
 *   cooldown is recomputed, so the write a few instructions later already uses it. Only real player swallows count:
 *   the Seeker car and the Partygoer never go through {@code swallowPlayer}.</li>
 *   <li>The count is saved next to NoellesRoles' own NBT ({@code SparkdlcSwallows}).</li>
 * </ul>
 * The count lives here, a {@code @Unique} field of the Taotie's own component, because it has exactly that component's
 * lifecycle (round init, reset, save) and only the server reads it; no extra component or sync is needed. Server only in
 * practice (all three entry points run on the server). Class-level {@code remap = false} (NoellesRoles members); the
 * methods whose descriptors hold Minecraft types are selected by their unique names, as in
 * {@code TaotieSwallowBodyguardMixin}, so no Minecraft name needs remapping.
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}），所有者 2026-12-13 要求：饕餮的吞噬冷却固定为 45 秒，本局每成功
 * 吞下一人减少 7 秒，最低 5 秒（{@link TaotieRules#swallowCooldownTicks}）；NoellesRoles 在分配身份时写入的 60 秒开局冷却不变。
 * 做法是由本模组接管私有字段 {@code calculatedSwallowCooldown}，取代 NoellesRoles 按人数计算的公式，所有读取方因此原样生效：
 * 成功吞噬自身的 {@code swallowCooldown = calculatedSwallowCooldown}、铁人药水、威士忌与保镖的拒绝分支以及民主盾牌的拒绝
 * （{@code TaotieSwallowBodyguardMixin}）都复用它；{@code TaotiePlayerComponentAccessor} 的读取方（吞搜寻小车、吞派对客与强制
 * 冷却的标准值）现在读到的是当前档位。
 * <ul>
 *   <li>{@code initializeForGame} TAIL（在 NoellesRoles 写入 {@code clamp(60 - 人数, 20, 50)} 之后）与 {@code reset} TAIL：
 *   计数归零，冷却回到 45 秒。</li>
 *   <li>{@code swallowPlayer}：在它唯一一次 {@code SwallowedPlayerComponent.setSwallowed} 调用之前（只有成功路径会到达，位于所有
 *   距离、视线、目标与保护检查之后）计数加一并重算冷却，于是几条指令之后的写入已使用新值。只有真正吞人才计数：吞搜寻小车与
 *   吞派对客都不经过 {@code swallowPlayer}。</li>
 *   <li>计数与 NoellesRoles 自己的 NBT 一同保存（{@code SparkdlcSwallows}）。</li>
 * </ul>
 * 计数放在这里，作为饕餮自身组件的 {@code @Unique} 字段，因为它的生命周期（开局初始化、重置、存档）与该组件完全一致，且只有
 * 服务端读取；不需要额外的组件或同步。实际仅在服务端运行（三个入口都在服务端）。类级 {@code remap = false}（NoellesRoles
 * 成员）；描述符含 Minecraft 类型的方法按其唯一名称选择，与 {@code TaotieSwallowBodyguardMixin} 相同，因此不需要重映射任何
 * Minecraft 名称。
 */
@Mixin(value = TaotiePlayerComponent.class, remap = false)
public abstract class TaotiePlayerComponentSwallowCooldownMixin {
    @Unique
    private static final String SPARKDLC$SWALLOWS_KEY = "SparkdlcSwallows";

    @Shadow
    private int calculatedSwallowCooldown;

    /** Successful swallows this round. / 本局成功吞噬的次数。 */
    @Unique
    private int sparkdlc$swallows;

    @Inject(method = "initializeForGame(I)V", at = @At("TAIL"), require = 1, allow = 1)
    private void sparkdlc$fixedRoundCooldown(int totalPlayers, CallbackInfo ci) {
        sparkdlc$setSwallows(0);
    }

    @Inject(method = "reset()V", at = @At("TAIL"), require = 1, allow = 1)
    private void sparkdlc$resetSwallows(CallbackInfo ci) {
        sparkdlc$setSwallows(0);
    }

    @Inject(
            method = "swallowPlayer",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/agmas/noellesroles/taotie/SwallowedPlayerComponent;setSwallowed(Ljava/util/UUID;)V"
            ),
            require = 1,
            allow = 1
    )
    private void sparkdlc$countSwallow(ServerPlayerEntity target, CallbackInfoReturnable<Boolean> cir) {
        sparkdlc$setSwallows(sparkdlc$swallows + 1);
    }

    @Inject(method = "writeToNbt", at = @At("TAIL"), require = 1, allow = 1)
    private void sparkdlc$writeSwallows(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup, CallbackInfo ci) {
        if (sparkdlc$swallows > 0) {
            tag.putInt(SPARKDLC$SWALLOWS_KEY, sparkdlc$swallows);
        }
    }

    /**
     * Restores the count only; NoellesRoles restores {@code calculatedSwallowCooldown} from its own key.
     * 只恢复计数；{@code calculatedSwallowCooldown} 由 NoellesRoles 从它自己的键恢复。
     */
    @Inject(method = "readFromNbt", at = @At("TAIL"), require = 1, allow = 1)
    private void sparkdlc$readSwallows(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup, CallbackInfo ci) {
        sparkdlc$swallows = tag.contains(SPARKDLC$SWALLOWS_KEY, NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt(SPARKDLC$SWALLOWS_KEY)) : 0;
    }

    @Unique
    private void sparkdlc$setSwallows(int swallows) {
        sparkdlc$swallows = Math.max(0, swallows);
        calculatedSwallowCooldown = TaotieRules.swallowCooldownTicks(sparkdlc$swallows);
    }
}
