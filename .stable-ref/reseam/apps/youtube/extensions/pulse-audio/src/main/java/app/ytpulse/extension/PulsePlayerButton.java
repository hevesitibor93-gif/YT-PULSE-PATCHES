package app.ytpulse.extension;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.widget.ImageView;

/**
 * Native PULSE player shortcut. The icon is drawn in code so it needs no APK drawable resource.
 */
public final class PulsePlayerButton extends ImageView {
    public PulsePlayerButton(Context context) {
        super(context);
        initialize();
    }

    public PulsePlayerButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        initialize();
    }

    public PulsePlayerButton(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initialize();
    }

    private void initialize() {
        setImageDrawable(new PulseIcon());
        setScaleType(ScaleType.CENTER_INSIDE);
        setClickable(true);
        setFocusable(true);
        setContentDescription("PULSE Equalizer");
        setOnClickListener(view -> {
            Context context = getContext();
            while (context instanceof ContextWrapper && !(context instanceof Activity)) {
                context = ((ContextWrapper) context).getBaseContext();
            }
            if (context instanceof Activity) {
                PulseEqualizerDialog.show((Activity) context);
            }
        });
    }

    private static final class PulseIcon extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float size = Math.min(b.width(), b.height());
            float scale = size / 24f;

            canvas.save();
            canvas.translate(b.centerX() - 12f * scale, b.centerY() - 12f * scale);
            canvas.scale(scale, scale);

            paint.setColor(Color.WHITE);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.0f);
            canvas.drawCircle(12f, 12f, 10.5f, paint);

            paint.setStyle(Paint.Style.FILL);
            float[] heights = {7f, 12f, 16f, 12f, 7f};
            for (int i = 0; i < heights.length; i++) {
                float x = 4.75f + i * 3.05f;
                float h = heights[i];
                canvas.drawRoundRect(x, 12f - h / 2f, x + 2.3f, 12f + h / 2f,
                    1.1f, 1.1f, paint);
            }
            canvas.restore();
        }

        @Override public int getIntrinsicWidth() { return 40; }
        @Override public int getIntrinsicHeight() { return 40; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}
