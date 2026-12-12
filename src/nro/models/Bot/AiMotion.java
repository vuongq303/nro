package nro.models.Bot;

/** Optional presentation metadata appended to native position frames for AI locomotion. */
public final class AiMotion {

    public static final byte LEGACY = -1;
    public static final byte MARKER = 0x41;
    public static final byte WALK = 0;
    public static final byte JUMP = 1;
    public static final byte FALL = 2;
    public static final byte FLY = 3;
    public static final byte STOP = 4;

    private AiMotion() {
    }
}
