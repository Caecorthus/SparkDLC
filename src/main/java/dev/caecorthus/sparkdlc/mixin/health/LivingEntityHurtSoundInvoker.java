package dev.caecorthus.sparkdlc.mixin.health;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * The two protected pieces of vanilla's {@code LivingEntity.playHurtSound(DamageSource)}, the hurt sound
 * {@code LivingEntity.damage} plays for a hit it shows: which sound ({@code getHurtSound}, so whatever replaces a
 * player's hurt sound, the Pig trait, still does) and how loud ({@code getSoundVolume}). Called by
 * {@code health.BodyHurt}, which plays them as vanilla does for a hit that lands on the body-health pool without
 * going through {@code damage}, its pitch drawn from the world's random rather than the victim's own.
 * 原版 {@code LivingEntity.playHurtSound(DamageSource)} 中受保护的两部分（{@code LivingEntity.damage} 为其表现的受击播放的
 * 受击音）：播放哪个音效（{@code getHurtSound}，因此替换玩家受击音的东西，即猪特质，照样生效）与音量（{@code getSoundVolume}）。
 * 由 {@code health.BodyHurt} 调用：它为不经过 {@code damage} 而落到部位血量池上的受击像原版一样播放它们，只是音调取自世界的随机数，
 * 而非受害者自己的随机数。
 */
@Mixin(LivingEntity.class)
public interface LivingEntityHurtSoundInvoker {
    @Invoker("getHurtSound")
    @Nullable SoundEvent sparkdlc$getHurtSound(DamageSource source);

    @Invoker("getSoundVolume")
    float sparkdlc$getSoundVolume();
}
