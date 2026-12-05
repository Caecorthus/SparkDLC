package dev.caecorthus.sparkdlc.client.hud.voice;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Fixed-size rows grow around the left-side centre in one column, bounded by the available height.
 * 固定大小的行在左侧中央单列展开，受可用高度限制。
 */
public final class SpeakerHudLayout {
    public static final int HEAD_SIZE = 8;
    public static final int ROW_HEIGHT = 14;
    public static final int MAX_NAME_CHARACTERS = 16;
    public static final int MAX_WIDTH = 112;
    public static final int ROW_PADDING = 28;
    private static final int MARGIN = 8;

    private SpeakerHudLayout() { }

    public record Layout(int x, int centerY, int width, int count) {
        public int height() {
            return count * ROW_HEIGHT;
        }

        public int rowX(int index) {
            return x;
        }

        public int rowY(int index) {
            return centerY - height() / 2 + index * ROW_HEIGHT;
        }
    }

    public static Layout fit(int screenWidth, int screenHeight, int count, int desiredWidth) {
        return fit(screenWidth, screenHeight, MARGIN, count, desiredWidth);
    }

    public static Layout fit(int screenWidth, int screenHeight, int minimumTop, int count, int desiredWidth) {
        count = Math.max(0, count);
        int top = Math.max(MARGIN, minimumTop);
        int bottom = screenHeight - 28;
        int capacity = Math.max(0, (bottom - top) / ROW_HEIGHT);
        int visible = Math.min(count, capacity);
        int availableWidth = Math.max(0, screenWidth - MARGIN * 2);
        int width = Math.min(availableWidth, Math.min(MAX_WIDTH, Math.max(44, desiredWidth)));
        int halfHeight = visible * ROW_HEIGHT / 2;
        int centerY = Math.max(top + halfHeight, Math.min(screenHeight / 2, bottom - halfHeight));
        return new Layout(MARGIN, centerY, width, visible);
    }

    public static String displayName(String name) {
        int length = name.codePointCount(0, name.length());
        return length <= MAX_NAME_CHARACTERS ? name
                : name.substring(0, name.offsetByCodePoints(0, MAX_NAME_CHARACTERS));
    }

    public static int rowWidth(int namePixels, int availableWidth) {
        return Math.min(availableWidth, Math.max(44, namePixels + ROW_PADDING));
    }

    /** Time-based presentation state. No world, identity or audio decisions are made here. */
    public static final class Animation {
        public record Target(UUID identity, float x, float y, float width) { }
        public record Frame(UUID identity, float x, float y, float width, float opacity, boolean leaving) { }
        private static final float ENTER_SECONDS = 0.26f;
        private static final float EXIT_SECONDS = 0.22f;
        private static final float SLIDE_PIXELS = 12;
        private final Map<UUID, Motion> motions = new LinkedHashMap<>();

        private static final class Motion {
            float x, y, width, targetX, targetY, targetWidth, visibility;
            Motion(Target target) {
                x = target.x() - SLIDE_PIXELS;
                y = target.y();
                width = target.width();
            }
        }

        public List<Frame> update(List<Target> targets, double seconds) {
            float elapsed = (float) Math.max(0, Math.min(0.1, seconds));
            float movement = (float) -Math.expm1(-elapsed * 14);
            Set<UUID> present = new HashSet<>();
            for (Target target : targets) {
                present.add(target.identity());
                Motion motion = motions.computeIfAbsent(target.identity(), ignored -> new Motion(target));
                motion.targetX = target.x();
                motion.targetY = target.y();
                motion.targetWidth = target.width();
            }
            List<Frame> frames = new ArrayList<>(motions.size());
            var iterator = motions.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                Motion motion = entry.getValue();
                boolean leaving = !present.contains(entry.getKey());
                motion.visibility = Math.max(0, Math.min(1,
                        motion.visibility + elapsed / (leaving ? -EXIT_SECONDS : ENTER_SECONDS)));
                if (leaving && motion.visibility <= 0) {
                    iterator.remove();
                    continue;
                }
                float targetX = motion.targetX - (leaving ? SLIDE_PIXELS : 0);
                motion.x += (targetX - motion.x) * movement;
                motion.y += (motion.targetY - motion.y) * movement;
                motion.width += (motion.targetWidth - motion.width) * movement;
                float opacity = motion.visibility * motion.visibility * (3 - 2 * motion.visibility);
                frames.add(new Frame(entry.getKey(), motion.x, motion.y, motion.width, opacity, leaving));
            }
            frames.sort(java.util.Comparator.comparing(Frame::leaving).reversed());
            return frames;
        }

        public void discard(UUID identity) {
            motions.remove(identity);
        }

        public void clear() {
            motions.clear();
        }
    }
}
