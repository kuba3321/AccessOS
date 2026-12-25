package pl.test.atlas;

final class AtlasModel {
    static final String[] NAMES = {"Pod Jaworem", "Na Stoku", "Nad Potokiem"};
    private static final String[] TIMES = {"07:15", "08:40", "06:25"};
    private int selected = -1;
    private int pressed = -1;

    float rowTop(int i) { return .255f + i * .17f; }
    float rowBottom(int i) { return rowTop(i) + .145f; }
    String opening(int row) { return selected == row ? TIMES[row] : ""; }

    private int hit(float x, float y) {
        if (x < .055f || x > .945f) return -1;
        for (int i = 0; i < NAMES.length; i++) {
            if (y >= rowTop(i) && y <= rowBottom(i)) return i;
        }
        return -1;
    }

    void press(float x, float y) { pressed = hit(x, y); }
    boolean release(float x, float y) {
        int original = pressed;
        cancel();
        if (original < 0 || hit(x, y) != original || original == selected) return false;
        selected = original;
        return true;
    }
    void cancel() { pressed = -1; }
}
