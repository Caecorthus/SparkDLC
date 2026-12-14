package dev.caecorthus.sparkdlc.mixin.role.neutral.pathogen;

import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.pathogen.InfectedPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exact Adapter for NoellesRoles' private pending-sneeze countdown ({@code sneezeSoundDelay}). {@code setInfected}
 * schedules a 10-30 s sneeze and "you feel unwell" line on a first infection; an infection that must stay silent (the
 * Pathogen's ability, owner 2026-12-13) or tell at once (the Virus used on a player) reads the countdown before and puts
 * it back after with the public {@code scheduleSneezeSound}, so only that one call loses its notice.
 * NoellesRoles 私有的待播喷嚏倒计时（{@code sneezeSoundDelay}）的精确 Adapter。{@code setInfected} 会在首次感染时安排 10～30
 * 秒后的喷嚏与“身体不太舒服”提示；必须无声的感染（病原体技能，所有者 2026-12-13）或立即告知的感染（对玩家使用病毒）在调用前读取
 * 该倒计时，调用后用公开的 {@code scheduleSneezeSound} 恢复原值，因此只有这一次调用失去其提示。
 */
@Mixin(value = InfectedPlayerComponent.class, remap = false)
public interface InfectedPlayerComponentAccessor {
    @Accessor(value = "sneezeSoundDelay", remap = false)
    int sparkdlc$getSneezeSoundDelay();

    /**
     * The player this component belongs to, for the two seams that replace "is infected" with "carries the Virus" (the
     * Pathogen's win and its compass in the Pathogen Moment, owner 2026-12-14).
     * 该组件所属的玩家，供把“是否已感染”换成“是否携带病毒”的两处接缝使用（病原体的胜利及其在病原时刻中的指针，所有者 2026-12-14）。
     */
    @Accessor(value = "player", remap = false)
    PlayerEntity sparkdlc$getPlayer();
}
