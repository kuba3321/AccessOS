package pl.test.atlas;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;

/** Deliberately opaque test surface, kept outside the AccessOS application. */
public final class Atlas extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new Board());
    }

    private final class Board extends View {
        private final AtlasModel data = new AtlasModel();
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Typeface bold = Typeface.create("sans-serif", Typeface.BOLD);
        private final String[] areas = {"Polana Cisowa", "Zielony Grzbiet", "Dolina Świerków"};
        private final int pine = 0xff143f36, cream = 0xfff7f6ec, white = 0xffffffff;
        private final int gold = 0xffffce66, sage = 0xffb7d6bf;

        Board() {
            super(Atlas.this);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }

        private void label(Canvas c, String text, float x, float centerY, float size,
                           float width, int color, boolean heavy, boolean center) {
            brush.setColor(color);
            brush.setTypeface(heavy ? bold : Typeface.DEFAULT);
            brush.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
            brush.setTextSize(size);
            float measured = brush.measureText(text);
            if (measured > width) brush.setTextSize(size * width / measured);
            c.drawText(text, x, centerY - (brush.ascent() + brush.descent()) / 2, brush);
        }

        private void peak(Canvas c, float x, float y, float side, int color) {
            Path outline = new Path();
            outline.moveTo(x - side, y);
            outline.lineTo(x, y - side);
            outline.lineTo(x + side, y);
            outline.close();
            brush.setColor(color);
            c.drawPath(outline, brush);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), unit = Math.min(w, h * .65f);
            float radius = unit * .043f;
            c.drawColor(cream);
            label(c, "Atlas", .072f*w, .124f*h, .111f*unit, .52f*w, pine, true, false);
            label(c, "Schroniska górskie", .077f*w, .189f*h, .051f*unit, .59f*w, pine, false, false);
            brush.setColor(gold);
            c.drawCircle(.843f*w, .118f*h, .059f*unit, brush);
            peak(c, .825f*w, .201f*h, .117f*unit, sage);
            peak(c, .741f*w, .201f*h, .091f*unit, pine);
            for (int i = 0; i < AtlasModel.NAMES.length; i++) {
                float top = data.rowTop(i)*h, bottom = data.rowBottom(i)*h;
                float mid = (top + bottom) / 2;
                String time = data.opening(i);
                boolean selected = !time.isEmpty();
                brush.setColor(0xffe6e9dc);
                c.drawRoundRect(.055f*w, top + .006f*h, .945f*w, bottom + .006f*h, radius, radius, brush);
                brush.setColor(selected ? pine : white);
                c.drawRoundRect(.055f*w, top, .945f*w, bottom, radius, radius, brush);
                label(c, AtlasModel.NAMES[i], .097f*w, mid-.017f*h, .056f*unit,
                        .414f*w, selected ? white : pine, true, false);
                label(c, areas[i], .097f*w, mid+.018f*h, .038f*unit,
                        .409f*w, selected ? sage : 0xff4a665a, false, false);
                brush.setColor(selected ? gold : pine);
                c.drawRoundRect(.544f*w, mid-.042f*h, .904f*w, mid+.042f*h, radius, radius, brush);
                if (selected) {
                    label(c, "Otwarcie", .724f*w, mid-.020f*h, .034f*unit, .32f*w, pine, true, true);
                    label(c, time, .724f*w, mid+.012f*h, .068f*unit, .32f*w, pine, true, true);
                } else {
                    label(c, "Szczegóły", .724f*w, mid, .045f*unit, .31f*w, white, true, true);
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX() / getWidth(), y = event.getY() / getHeight();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: data.press(x, y); break;
                case MotionEvent.ACTION_UP: if (data.release(x, y)) invalidate(); break;
                case MotionEvent.ACTION_CANCEL:
                case MotionEvent.ACTION_POINTER_DOWN: data.cancel(); break;
            }
            return true;
        }
    }
}
