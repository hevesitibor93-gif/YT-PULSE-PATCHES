package app.ytpulse.extension;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.widget.PopupWindow;

import app.reseam.runtime.Export;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/**
 * Adds PULSE to the existing RVX player flyout through RVX's own menu-item API.
 * This deliberately avoids assumptions about YouTube's changing player layout IDs.
 */
public final class PulseFlyoutMenu {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Object, Boolean> ATTACHED = new WeakHashMap<>();
    private static final String FLYOUT_UTILS =
        "app.morphe.extension.youtube.patches.utils.FlyoutUtils";

    private PulseFlyoutMenu() {}

    @Export
    public static void attachToCurrentFlyout() {
        MAIN.postDelayed(() -> retryAttach(0), 80L);
    }

    private static void retryAttach(int attempt) {
        Object flyout = currentFlyout();
        if (flyout == null || !isShowing(flyout)) {
            retryLater(attempt);
            return;
        }

        synchronized (ATTACHED) {
            if (ATTACHED.containsKey(flyout)) return;
        }

        Context context = flyoutContext(flyout);
        Activity activity = findActivity(context);
        if (activity == null || activity.isFinishing()) {
            retryLater(attempt);
            return;
        }

        try {
            Class<?> utils = Class.forName(FLYOUT_UTILS);
            // This is the same public helper RVX uses for its own injected menu rows.
            // It handles Dialog and PopupWindow layouts, correct row styling, insertion
            // position, and PopupWindow.update() without touching YouTube's player XML.
            Method addFlyoutButton = utils.getMethod(
                "addFlyoutButton",
                Object.class,
                Drawable.class,
                String.class,
                View.OnClickListener.class,
                int.class
            );

            View.OnClickListener clickListener = view -> {
                dismiss(flyout);
                Window window = activity.getWindow();
                View decor = window == null ? null : window.getDecorView();
                if (decor != null) {
                    decor.post(() -> {
                        if (!activity.isFinishing()) PulseEqualizerDialog.show(activity);
                    });
                } else if (!activity.isFinishing()) {
                    PulseEqualizerDialog.show(activity);
                }
            };

            Object result = addFlyoutButton.invoke(
                null,
                flyout,
                new PulseMenuIcon(),
                "PULSE hangszínszabályzó",
                clickListener,
                0
            );

            if (result instanceof Integer && ((Integer) result) >= 0) {
                synchronized (ATTACHED) {
                    ATTACHED.put(flyout, Boolean.TRUE);
                }
                return;
            }
        } catch (Throwable ignored) {
            // The menu can still be inflating; retry while this flyout remains active.
        }

        retryLater(attempt);
    }

    private static void retryLater(int attempt) {
        if (attempt < 20) {
            MAIN.postDelayed(() -> retryAttach(attempt + 1), 80L);
        }
    }

    private static Object currentFlyout() {
        try {
            Class<?> utils = Class.forName(FLYOUT_UTILS);
            // Prefer the newer player PopupWindow when both RVX flyout references exist.
            Object popup = readStaticField(utils, "flyoutPopupWindow");
            if (popup instanceof PopupWindow && ((PopupWindow) popup).isShowing()) return popup;

            Object dialog = readStaticField(utils, "flyoutDialog");
            if (dialog instanceof Dialog && ((Dialog) dialog).isShowing()) return dialog;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object readStaticField(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    private static Context flyoutContext(Object flyout) {
        if (flyout instanceof Dialog) return ((Dialog) flyout).getContext();
        if (flyout instanceof PopupWindow) {
            View content = ((PopupWindow) flyout).getContentView();
            return content == null ? null : content.getContext();
        }
        return null;
    }

    private static boolean isShowing(Object flyout) {
        if (flyout instanceof Dialog) return ((Dialog) flyout).isShowing();
        if (flyout instanceof PopupWindow) return ((PopupWindow) flyout).isShowing();
        return false;
    }

    private static void dismiss(Object flyout) {
        if (flyout instanceof Dialog) ((Dialog) flyout).dismiss();
        else if (flyout instanceof PopupWindow) ((PopupWindow) flyout).dismiss();
    }

    private static Activity findActivity(Context context) {
        while (context instanceof ContextWrapper && !(context instanceof Activity)) {
            context = ((ContextWrapper) context).getBaseContext();
        }
        return context instanceof Activity ? (Activity) context : null;
    }

    /** RVX applies its native item tint to this drawable when adding the row. */
    private static final class PulseMenuIcon extends Drawable {
        private final android.graphics.Paint paint =
            new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect bounds = getBounds();
            float size = Math.min(bounds.width(), bounds.height());
            float scale = size / 24f;
            canvas.save();
            canvas.translate(bounds.centerX() - 12f * scale, bounds.centerY() - 12f * scale);
            canvas.scale(scale, scale);
            paint.setColor(Color.WHITE);
            paint.setStrokeWidth(1.7f);
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            float[] heights = {7f, 13f, 17f, 11f, 6f};
            for (int i = 0; i < heights.length; i++) {
                float x = 5f + i * 3.5f;
                canvas.drawLine(x, 12f - heights[i] / 2f, x, 12f + heights[i] / 2f, paint);
            }
            canvas.restore();
        }

        @Override public int getIntrinsicWidth() { return 24; }
        @Override public int getIntrinsicHeight() { return 24; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}
