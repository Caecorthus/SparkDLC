package dev.caecorthus.sparkdlc.client.sound;

/**
 * The master gain the sound engine may hand to OpenAL. OpenAL rejects a listener gain that is negative or not finite
 * with {@code AL_INVALID_VALUE}, and vanilla does not read that error where it sets the gain: the error stays in the
 * context until vanilla's next {@code Source.create}, which then reports "Allocate new source", plays nothing for that
 * sound and never frees the source it had just generated (256 per device, gone until the sound engine restarts).
 * <p>
 * Wathe's round fade asks for such a gain: it maps the fade counter from 0–40 onto master volume–0, but the counter
 * runs to 60 (40 ticks of fade and 20 of pause), so ticks 41–60 ask for a negative gain, twice per round.
 * <p>
 * 声音引擎可以交给 OpenAL 的主增益。OpenAL 会以 {@code AL_INVALID_VALUE} 拒绝负数或非有限的监听者增益，而原版在设置
 * 增益处不读取该错误：错误留在上下文里，直到原版下一次 {@code Source.create}，届时报出 "Allocate new source"，那个
 * 声音不播放，刚生成的声源也不释放（每个设备 256 个，声音引擎重启前不会回来）。
 * <p>
 * Wathe 的回合淡出就会要求这样的增益：它把淡出计数从 0–40 映射到主音量–0，但计数会走到 60（40 刻淡出加 20 刻停顿），
 * 于是第 41–60 刻要求负增益，每回合两次。
 */
public final class ListenerGain {
    private ListenerGain() {
    }

    /**
     * A gain OpenAL accepts in place of {@code requested}. Below zero means "past silent", so it is silence. A value
     * that is not a number or not finite says nothing, so the gain stays at {@code current}, which is what OpenAL's
     * refusal left audible before.
     * 用来代替 {@code requested} 的、OpenAL 能接受的增益。小于零表示“比静音还低”，所以取静音。非数字或非有限的值不表达
     * 任何意图，所以增益保持 {@code current}，这也是此前 OpenAL 拒绝后实际听到的结果。
     */
    public static float accepted(float requested, float current) {
        if (requested >= 0.0F && Float.isFinite(requested)) {
            return requested;
        }
        if (requested < 0.0F) {
            return 0.0F;
        }
        return current >= 0.0F && Float.isFinite(current) ? current : 1.0F;
    }
}
