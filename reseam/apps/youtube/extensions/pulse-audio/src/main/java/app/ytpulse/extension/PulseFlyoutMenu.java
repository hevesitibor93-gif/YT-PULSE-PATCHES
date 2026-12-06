package app.ytpulse.extension;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Field;

/**
 * Adds PULSE Equalizer as a native-looking first item in YouTube's existing player flyout.
 * The original YouTube rows are left intact.
 */
public final class PulseFlyoutMenu {
    private static final String TAG = "yt_pulse_flyout_equalizer";

    private PulseFlyoutMenu() {}

    /** Called immediately after Morphe attaches the native player flyout dialog. */
    public static void attachToCurrentFlyout() {
        try {
            Class<?> flyoutUtils = Class.forName(
                "app.morphe.extension.youtube.patches.utils.FlyoutUtils"
            );
            Field dialogField = flyoutUtils.getDeclaredField("flyoutDialog");
            dialogField.setAccessible(true);
            Object value = dialogField.get(null);
            if (!(value instanceof Dialog)) return;
            attach((Dialog) value);
        } catch (Throwable ignored) {
            // Keep the native YouTube flyout fully functional if its internal structure changes.
        }
    }

    private static void attach(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        View decor = window.getDecorView();
        ViewTreeObserver observer = decor.getViewTreeObserver();
        if (!observer.isAlive()) return;

        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            private boolean finished;

            @Override
            public boolean onPreDraw() {
                if (finished || !dialog.isShowing()) {
                    remove();
                    return true;
                }

                LinearLayout menu = findMenuContainer(decor);
                if (menu == null) return true;

                for (int i = 0; i < menu.getChildCount(); i++) {
                    if (TAG.equals(menu.getChildAt(i).getTag())) {
                        remove();
                        return true;
                    }
                }

                Activity activity = findActivity(dialog.getContext());
                if (activity == null) {
                    remove();
                    return true;
                }

                View row = createMenuRow(activity, menu);
                if (row == null) {
                    remove();
                    return true;
                }

                // Index 0 is the bottom-sheet handle; put PULSE immediately after it.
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

    private static LinearLayout findMenuContainer(View decor) {
        Context context = decor.getContext();
        int containerId = id(context, "container");
        if (containerId == 0) return null;
        View container = decor.findViewById(containerId);
        if (!(container instanceof FrameLayout frame) || frame.getChildCount() == 0) return null;
        View first = frame.getChildAt(0);
        if (!(first instanceof ViewGroup coordinator) || coordinator.getChildCount() < 2) return null;
        View second = coordinator.getChildAt(1);
        if (!(second instanceof ViewGroup nested) || nested.getChildCount() == 0) return null;
        View root = nested.getChildAt(0);
        if (!(root instanceof ViewGroup group) || group.getChildCount() == 0) return null;
        View list = group.getChildAt(0);
        return list instanceof LinearLayout ? (LinearLayout) list : null;
    }

    private static View createMenuRow(Activity activity, ViewGroup parent) {
        int layout = id(activity, "modern_bottom_sheet_enableable_list_item");
        if (layout == 0) layout = id(activity, "bottom_sheet_enableable_list_item");

        View row;
        try {
            if (layout != 0) {
                row = LayoutInflater.from(activity).inflate(layout, parent, false);
            } else {
                LinearLayout fallback = new LinearLayout(activity);
                fallback.setOrientation(LinearLayout.HORIZONTAL);
                fallback.setGravity(android.view.Gravity.CENTER_VERTICAL);
                fallback.setPadding(dp(activity, 20), dp(activity, 14), dp(activity, 20), dp(activity, 14));
                row = fallback;
                TextView text = new TextView(activity);
                text.setTextColor(Color.WHITE);
                text.setTextSize(16);
                fallback.addView(text, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ));
            }
        } catch (Throwable error) {
            return null;
        }

        int textId = id(activity, "list_item_text");
        TextView text = textId == 0 ? null : row.findViewById(textId);
        if (text == null && row instanceof ViewGroup group && group.getChildCount() > 0
            && group.getChildAt(0) instanceof TextView) {
            text = (TextView) group.getChildAt(0);
        }
        if (text != null) {
            text.setText("PULSE Equalizer");
        }

        int iconId = id(activity, "list_item_icon_primary");
        ImageView icon = iconId == 0 ? null : row.findViewById(iconId);
        if (icon != null) {
            icon.setImageDrawable(new PulseMenuIcon());
            if (text != null) icon.setImageTintList(ColorStateList.valueOf(text.getCurrentTextColor()));
        }

        int secondaryId = id(activity, "list_item_secondary_container");
        View secondary = secondaryId == 0 ? null : row.findViewById(secondaryId);
        if (secondary != null) secondary.setVisibility(View.GONE);

        row.setTag(TAG);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(view -> {
            Window window = activity.getWindow();
            View anchor = window == null ? view : window.getDecorView();
            anchor.post(() -> {
                if (dialogShowingSafe(activity)) {
                    // The native flyout is dismissed by its own item click handling.
                    // Dismiss any visible dialog overlay before opening the PULSE editor.
                }
                PulseEqualizerDialog.show(activity);
            });
        });
        return row;
    }

    private static boolean dialogShowingSafe(Activity activity) {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    private static int id(Context context, String name) {
        return context.getResources().getIdentifier(name, "id", context.getPackageName());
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
