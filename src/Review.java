package app.swipeup;

/** Persisted backup values are compatible with the original Swipeup builds. */
final class Review {
    static final int NEW=0, LEFT=1, RIGHT=2, EXPORTED=3;
    static String key(String id, boolean organize) { return organize ? "organize:"+id : id; }
    static String last(boolean organize) { return key("last",organize); }
    static int pending(boolean organize) { return organize ? LEFT : RIGHT; }

    static int release(float dx, int width, boolean released) {
        if (!released || width<=0 || Math.abs(dx)<width*.32f) return NEW;
        return dx<0 ? LEFT : RIGHT;
    }
    static float reveal(float dx, int width) {
        return Math.min(1, Math.abs(dx)/Math.max(1,width*.16f));
    }
    // Choose a single representative of identical bytes. Existing decisions win.
    static int priority(boolean inFolder,int decision) {
        if(inFolder)return 4;
        if(decision==EXPORTED)return 3;
        if(decision==RIGHT)return 2;
        return decision==LEFT?1:0;
    }
}
