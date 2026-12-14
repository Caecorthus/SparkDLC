package dev.caecorthus.sparkdlc.client.mixin.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.client.role.neutral.pathogen.PathogenMomentTargetClient;
import net.minecraft.text.TranslatableTextContent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Client only: while {@link PathogenMomentTargetClient#promptsDetonation()} holds, NoellesRoles' Pathogen prompt key
 * {@code tip.pathogen.infect} is built as {@code tip.sparkdlc.pathogen.detonate} instead, so the prompt says the key
 * detonates the carrier it names. NoellesRoles builds that line inside its own {@code InGameHud} mixin, which no
 * selector here can reach, so the key is swapped where every translatable text is made; any other key, and this one
 * outside a detonation prompt, passes through untouched (one flag read and one string compare). Only the key argument
 * changes; the arguments (key name, target name) keep their order in both texts.
 * 仅客户端：当 {@link PathogenMomentTargetClient#promptsDetonation()} 成立时，NoellesRoles 的病原体提示键
 * {@code tip.pathogen.infect} 改为以 {@code tip.sparkdlc.pathogen.detonate} 构建，提示便说明按键会引爆它所指的带毒者。NoellesRoles
 * 在它自己的 {@code InGameHud} mixin 中构建这一行，这里的选择器够不到，因此在所有可翻译文本的构造处替换键；其他键，以及不在引爆提示时的
 * 这个键，原样通过（一次标记读取与一次字符串比较）。只改键参数；两段文字的参数（按键名、目标名）顺序相同。
 */
@Mixin(TranslatableTextContent.class)
public abstract class TranslatableTextContentPathogenDetonateMixin {
    @ModifyVariable(
            method = "<init>(Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            require = 1,
            allow = 1
    )
    private static String sparkdlc$detonationPrompt(String key) {
        if (PathogenMomentTargetClient.promptsDetonation() && PathogenMomentTargetClient.INFECT_KEY.equals(key)) {
            return PathogenMomentTargetClient.DETONATE_KEY;
        }
        return key;
    }
}
