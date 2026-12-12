package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Motion;
import dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Snow;

/** Pure presentation decisions shared by scenery, snow, fog, ambience and camera adapters. */
public record MapEnvironmentProfile(boolean presenting, boolean moving, float speed, boolean snowing,
                                    boolean foggy, boolean ambience, boolean cameraShake) {
    public static final float TRAIN_SPEED = 130;

    /** Native facts are captured before adapters run; preview never changes those facts. */
    public record Input(Motion motion, Snow snow, boolean editor, boolean preview, boolean gameActive,
                        boolean nativeMoving, boolean nativeSnowing, boolean nativeFoggy, float nativeSpeed,
                        boolean cameraShake, boolean ambienceRequiresMoving, boolean authoredFog) { }

    public static MapEnvironmentProfile resolve(Input input) {
        boolean eligible = input.editor() ? input.preview() : input.gameActive();
        boolean authoredMotion = eligible && input.motion() != Motion.INHERIT;
        boolean moving = authoredMotion ? input.motion() == Motion.TRAIN : input.nativeMoving();
        boolean presenting = authoredMotion || input.nativeMoving();
        float speed = moving ? Float.isFinite(input.nativeSpeed()) && input.nativeSpeed() > 0
                ? input.nativeSpeed() : TRAIN_SPEED : 0;
        boolean snowing = switch (input.snow()) {
            case INHERIT -> input.nativeSnowing() && input.nativeMoving();
            case OFF -> false;
            case ON -> eligible;
        };
        boolean foggy = input.nativeFoggy() || eligible && (input.authoredFog() || authoredMotion);
        boolean ambience = eligible && (!input.ambienceRequiresMoving() || moving);
        return new MapEnvironmentProfile(presenting, moving, speed, snowing, foggy, ambience,
                input.cameraShake() && moving);
    }
}
