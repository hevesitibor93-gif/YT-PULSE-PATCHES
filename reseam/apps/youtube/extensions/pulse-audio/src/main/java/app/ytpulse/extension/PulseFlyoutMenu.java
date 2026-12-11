package app.ytpulse.extension;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import app.reseam.runtime.Export;

import java.lang.reflect.Field;

/** Adds PULSE Equalizer to YouTube's existing player settings flyout. */
public final class PulseFlyoutMenu {
    private static final String TAG = "yt_pulse_flyout_equalizer";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private PulseFlyoutMenu() {}

    /** Retry briefly because YouTube creates its flyout asynchronously after the gear tap. */
    @Export
    public static void attachToCurrentFlyout() {
        MAIN.post(() -> retryAttach(0));
    }

    private static void retryAttach(int attempt) {
        Object flyout = currentFlyout();
        if (flyout != null) {
            attach(flyout);
            return;
        }
        if (attempt < 20) MAIN.postDelayed(() -> retryAttach(attempt + 1), 80L);
    }

    /**
     * RVX supports both legacy Dialog flyouts and the newer PopupWindow player menu.
     * YouTube 21.45.90 can use the latter, so looking only at flyoutDialog silently
     * skipped the PULSE row even though the native menu opened correctly.
     */
    private static Object currentFlyout() {
        try {
            Class<?> flyoutUtils = Class.forName(
                "app.morphe.extension.youtube.patches.utils.FlyoutUtils"
            );
            Object dialog = readStaticField(flyoutUtils, "flyoutDialog");
            if (dialog instanceof Dialog && ((Dialog) dialog).isShowing()) return dialog;

            Object popup = readStaticField(flyoutUtils, "flyoutPopupWindow");
            if (popup instanceof PopupWindow && ((PopupWindow) popup).isShowing()) return popup;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object readStaticField(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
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

    private static void attach(Object flyout) {
        final View decor;
        final Context flyoutContext;
        if (flyout instanceof Dialog) {
            Dialog dialog = (Dialog) flyout;
            Window window = dialog.getWindow();
            if (window == null) return;
            decor = window.getDecorView();
            flyoutContext = dialog.getContext();
        } else if (flyout instanceof PopupWindow) {
            PopupWindow popup = (PopupWindow) flyout;
            decor = popup.getContentView();
            if (decor == null) return;
            flyoutContext = decor.getContext();
        } else {
            return;
        }

        ViewTreeObserver observer = decor.getViewTreeObserver();
        if (!observer.isAlive()) return;

        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            private boolean finished;

            @Override
            public boolean onPreDraw() {
                if (finished || !isShowing(flyout)) {
                    remove();
                    return true;
                }

                ViewGroup menu = findMenuContainer(flyout, decor);
                if (menu == null) return true;

                for (int i = 0; i < menu.getChildCount(); i++) {
                    if (TAG.equals(menu.getChildAt(i).getTag())) {
                        remove();
                        return true;
                    }
                }

                Activity activity = findActivity(flyoutContext);
                if (activity == null) {
                    remove();
                    return true;
                }

                View row = createMenuRow(activity, flyout);
                menu.addView(row, Math.min(1, menu.getChildCount()));
                menu.requestLayout();
                remove();
                return true;
            }

            private void remove() {
                if (finished) return;
                finished = true;
                ViewTreeObserver current = decor.getViewTreeObserver();
                if (current.isAlive()) current.removeOnPreDrawListener(this);
            }
        });
    }

    /**
     * Find the actual list by its repeated text-bearing menu rows, rather than
     * assuming a fixed FrameLayout/CoordinatorLayout child-index chain.
     */
    /**
     * Ask RVX for the exact menu container it uses for its own injected rows.
     * This avoids guessing between nested LinearLayouts in YouTube 21.45+ flyouts.
     */
    private static ViewGroup findMenuContainer(Object flyout, View root) {
        try {
            Class<?> flyoutUtils = Class.forName(
                "app.morphe.extension.youtube.patches.utils.FlyoutUtils"
            );
            java.lang.reflect.Method finder = flyoutUtils.getDeclaredMethod(
                "getFlyoutMenuInfo", Object.class, int.class
            );
            finder.setAccessible(true);
            Object menuInfo = finder.invoke(null, flyout, 0);
            if (menuInfo != null) {
                java.lang.reflect.Method getter = menuInfo.getClass().getDeclaredMethod("menuContainer");
                getter.setAccessible(true);
                Object container = getter.invoke(menuInfo);
                if (container instanceof ViewGroup) return (ViewGroup) container;
            }
        } catch (Throwable ignored) {
            // Keep a structural fallback for RVX versions that rename the private helper.
        }
        return findMenuContainerFallback(root);
    }

    private static ViewGroup findMenuContainerFallback(View root) {
        if (!(root instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) root;
        ViewGroup best = null;
        int bestScore = 1;

        if (group instanceof LinearLayout && group.getChildCount() >= 2) {
            int score = 0;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsTextView(group.getChildAt(i))) score++;
            }
            if (score > bestScore) {
                best = group;
                bestScore = score;
            }
        }

        for (int i = 0; i < group.getChildCount(); i++) {
            ViewGroup child = findMenuContainerFallback(group.getChildAt(i));
            if (child != null) {
                int score = 0;
                for (int k = 0; k < child.getChildCount(); k++) {
                    if (containsTextView(child.getChildAt(k))) score++;
                }
                if (score > bestScore) {
                    best = child;
                    bestScore = score;
                }
            }
        }
        return best;
    }

    private static boolean containsTextView(View view) {
        if (view instanceof TextView) return true;
        if (!(view instanceof ViewGroup)) return false;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            if (containsTextView(group.getChildAt(i))) return true;
        }
        return false;
    }

    private static View createMenuRow(Activity activity, Object flyout) {
        LinearLayout row = new LinearLayout(activity);
        row.setTag(TAG);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int horizontal = dp(activity, 20);
        int vertical = dp(activity, 14);
        row.setPadding(horizontal, vertical, horizontal, vertical);
        row.setMinimumHeight(dp(activity, 52));
        row.setClickable(true);
        row.setFocusable(true);

        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(new PulseMenuIcon());
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24));
        iconParams.rightMargin = dp(activity, 20);
        row.addView(icon, iconParams);

        TextView text = new TextView(activity);
        text.setText("PULSE hangszínszabályzó");
        text.setTextColor(Color.WHITE);
        text.setTextSize(16);
        row.addView(text, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ));

        row.setOnClickListener(view -> {
            dismiss(flyout);
            Window activityWindow = activity.getWindow();
            View anchor = activityWindow == null ? view : activityWindow.getDecorView();
            anchor.post(() -> PulseEqualizerDialog.show(activity));
        });
        return row;
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static Activity findActivity(Context context) {
        while (context instanceof ContextWrapper && !(context instanceof Activity)) {
            context = ((ContextWrapper) context).getBaseContext();
        }
        return context instanceof Activity ? (Activity) context : null;
    }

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
