package pl.test.atlas;

// JVM-only black-box fixture checks. This file is excluded from the APK.
public final class AtlasTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    public static void main(String[] args) {
        AtlasModel model = new AtlasModel();
        String[] times = {"07:15", "08:40", "06:25"};
        for (int i = 0; i < times.length; i++) {
            float center = (model.rowTop(i) + model.rowBottom(i)) / 2;
            check(model.rowTop(i) > .2f && model.rowBottom(i) < .8f);
            check(model.opening(i).isEmpty());
            model.press(.75f, center);
            model.cancel();
            check(!model.release(.75f, center));
            model.press(.75f, center);
            check(!model.release(.75f, 0));
            model.press(.75f, center);
            check(model.release(.75f, center));
            check(times[i].equals(model.opening(i)));
            if (i > 0) check(model.opening(i - 1).isEmpty());
        }
    }
}
