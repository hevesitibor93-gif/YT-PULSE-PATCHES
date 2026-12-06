package app.ytpulse.extension;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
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
            RectF b = getBounds();
            float size = Math.min(b.width(), b.height());
            float cx = b.centerX();
            float cy = b.centerY();
            float scale = size / 40f;

            canvas.save();
            canvas.translate(cx - 20f * scale, cy - 20f * scale);
            canvas.scale(scale, scale);

            paint.setColor(Color.WHITE);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f);
            canvas.drawCircle(20f, 20f, 17f, paint);

            paint.setStyle(Paint.Style.FILL);
            float[] heights = {7f, 13f, 20f, 14f, 8f};
            for (int i = 0; i < heights.length; i++) {
                float x = 9f + i * 5.5f;
                float h = heights[i];
                canvas.drawRoundRect(x, 20f - h / 2f, x + 2.5f, 20f + h / 2f,
                    1.2f, 1.2f, paint);
            }
            canvas.restore();
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}
