package app.ytpulse.extension;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.View;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import app.ytpulse.settings.PulseSettings;

/** Compact single-row ten-band graphic equalizer for the player flyout. */
public final class PulseEqualizerDialog {
    private PulseEqualizerDialog() {}

    public static void show(Activity activity) {
        if (activity == null || activity.isFinishing()) return;

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(activity, 8);
        content.setPadding(padding, padding, padding, padding);
        content.setBackgroundColor(0xFF10151D);

        PulseNativeProfile.ensureInitialized();

        LinearLayout engineRow = new LinearLayout(activity);
        engineRow.setOrientation(LinearLayout.HORIZONTAL);
        engineRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView engineStatus = new TextView(activity);
        engineStatus.setTextSize(12f);
        engineStatus.setTextColor(0xFF55E6A5);
        engineStatus.setText(PulseSettings.nativeEngineEnabled.getValue()
            ? "PULSE NATÍV DSP" : "ANDROID HANG");
        Switch nativeSwitch = new Switch(activity);
        nativeSwitch.setText("Natív DSP");
        nativeSwitch.setChecked(PulseSettings.nativeEngineEnabled.getValue());
        engineRow.addView(engineStatus, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ));
        engineRow.addView(nativeSwitch);
        content.addView(engineRow);

        EqualizerView equalizer = new EqualizerView(activity);
        content.addView(equalizer, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(activity, 190)
        ));

        LinearLayout subBassRow = new LinearLayout(activity);
        subBassRow.setOrientation(LinearLayout.HORIZONTAL);
        subBassRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView subBassLabel = new TextView(activity);
        subBassLabel.setTextColor(Color.WHITE);
        subBassLabel.setTextSize(12f);
        SeekBar subBassSlider = new SeekBar(activity);
        subBassSlider.setMax(48);
        subBassSlider.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFFFB74D));
        subBassSlider.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFFFB74D));
        subBassSlider.setProgress(Math.round(
            (PulseSettings.nativeEngineEnabled.getValue()
                ? PulseSettings.subBassDb.getValue().floatValue()
                : PulseSettings.androidSubBassLevel.getValue().floatValue()) * 2f
        ));
        TextView subBassValue = new TextView(activity);
        subBassValue.setTextColor(0xFFFFB74D);
        subBassValue.setTextSize(12f);
        subBassValue.setMinWidth(dp(activity, 48));
        subBassValue.setGravity(Gravity.END);
        subBassRow.addView(subBassLabel, new LinearLayout.LayoutParams(
            dp(activity, 78), LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        subBassRow.addView(subBassSlider, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ));
        subBassRow.addView(subBassValue);
        addSliderRow(content, subBassRow, activity);

        LinearLayout widthRow = new LinearLayout(activity);
        widthRow.setOrientation(LinearLayout.HORIZONTAL);
        widthRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView widthLabel = new TextView(activity);
        widthLabel.setText("TÉRSZÉLESSÉG");
        widthLabel.setTextColor(Color.WHITE);
        widthLabel.setTextSize(12f);
        SeekBar widthSlider = new SeekBar(activity);
        widthSlider.setMax(200);
        widthSlider.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF55E6A5));
        widthSlider.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFF55E6A5));
        widthSlider.setProgress(Math.round(PulseSettings.nativeStereoWidth.getValue().floatValue()));
        TextView widthValue = new TextView(activity);
        widthValue.setTextColor(0xFF55E6A5);
        widthValue.setTextSize(12f);
        widthValue.setMinWidth(dp(activity, 48));
        widthValue.setGravity(Gravity.END);
        widthRow.addView(widthLabel, new LinearLayout.LayoutParams(dp(activity, 92), LinearLayout.LayoutParams.WRAP_CONTENT));
        widthRow.addView(widthSlider, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        widthRow.addView(widthValue);
        addSliderRow(content, widthRow, activity);
        widthSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                PulseSettings.nativeStereoWidth.setValue((double) progress);
                widthValue.setText(progress + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        LinearLayout reverbRow = new LinearLayout(activity);
        reverbRow.setOrientation(LinearLayout.HORIZONTAL);
        reverbRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView reverbLabel = new TextView(activity);
        reverbLabel.setText("VISSZHANG");
        reverbLabel.setTextColor(Color.WHITE);
        reverbLabel.setTextSize(12f);
        Switch reverbSwitch = new Switch(activity);
        reverbSwitch.setChecked(PulseSettings.nativeReverbEnabled.getValue());
        reverbRow.addView(reverbLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        reverbRow.addView(reverbSwitch);
        content.addView(reverbRow);

        LinearLayout reverbMixRow = new LinearLayout(activity);
        reverbMixRow.setOrientation(LinearLayout.HORIZONTAL);
        reverbMixRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView reverbMixLabel = new TextView(activity);
        reverbMixLabel.setText("VISSZHANG ARÁNYA");
        reverbMixLabel.setTextColor(Color.WHITE);
        reverbMixLabel.setTextSize(12f);
        SeekBar reverbMixSlider = new SeekBar(activity);
        reverbMixSlider.setMax(40);
        reverbMixSlider.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFB58CFF));
        reverbMixSlider.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFB58CFF));
        reverbMixSlider.setProgress(Math.round(PulseSettings.nativeReverbMix.getValue().floatValue()));
        TextView reverbMixValue = new TextView(activity);
        reverbMixValue.setTextColor(0xFFB58CFF);
        reverbMixValue.setTextSize(12f);
        reverbMixValue.setMinWidth(dp(activity, 48));
        reverbMixValue.setGravity(Gravity.END);
        reverbMixRow.addView(reverbMixLabel, new LinearLayout.LayoutParams(dp(activity, 92), LinearLayout.LayoutParams.WRAP_CONTENT));
        reverbMixRow.addView(reverbMixSlider, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        reverbMixRow.addView(reverbMixValue);
        addSliderRow(content, reverbMixRow, activity);
        reverbSwitch.setOnCheckedChangeListener((button, checked) ->
            PulseSettings.nativeReverbEnabled.setValue(checked));
        reverbMixSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                PulseSettings.nativeReverbMix.setValue((double) progress);
                reverbMixValue.setText(progress + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        widthValue.setText(Math.round(PulseSettings.nativeStereoWidth.getValue().floatValue()) + "%");
        reverbMixValue.setText(Math.round(PulseSettings.nativeReverbMix.getValue().floatValue()) + "%");

        LinearLayout reverbRoomRow = new LinearLayout(activity);
        reverbRoomRow.setOrientation(LinearLayout.HORIZONTAL);
        reverbRoomRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView reverbRoomLabel = new TextView(activity);
        reverbRoomLabel.setText("TÉRMÉRET");
        reverbRoomLabel.setTextColor(Color.WHITE);
        reverbRoomLabel.setTextSize(12f);
        SeekBar reverbRoomSlider = new SeekBar(activity);
        reverbRoomSlider.setMax(90);
        reverbRoomSlider.setProgress(Math.round(PulseSettings.nativeReverbRoom.getValue().floatValue()) - 10);
        reverbRoomSlider.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF7C9CFF));
        reverbRoomSlider.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFF7C9CFF));
        TextView reverbRoomValue = new TextView(activity);
        reverbRoomValue.setTextColor(0xFF7C9CFF);
        reverbRoomValue.setTextSize(12f);
        reverbRoomValue.setMinWidth(dp(activity, 48));
        reverbRoomValue.setGravity(Gravity.END);
        reverbRoomRow.addView(reverbRoomLabel, new LinearLayout.LayoutParams(dp(activity, 92), LinearLayout.LayoutParams.WRAP_CONTENT));
        reverbRoomRow.addView(reverbRoomSlider, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        reverbRoomRow.addView(reverbRoomValue);
        addSliderRow(content, reverbRoomRow, activity);
        reverbRoomValue.setText(Math.round(PulseSettings.nativeReverbRoom.getValue().floatValue()) + "%");
        reverbRoomSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int value = progress + 10;
                PulseSettings.nativeReverbRoom.setValue((double) value);
                reverbRoomValue.setText(value + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        Runnable updateEngineUi = () -> {
            boolean nativeMode = PulseSettings.nativeEngineEnabled.getValue();
            engineStatus.setText(nativeMode ? "PULSE NATÍV DSP" : "ANDROID HANG");
            subBassRow.setVisibility(View.VISIBLE);
            widthRow.setVisibility(nativeMode ? View.VISIBLE : View.GONE);
            reverbRow.setVisibility(nativeMode ? View.VISIBLE : View.GONE);
            reverbMixRow.setVisibility(nativeMode ? View.VISIBLE : View.GONE);
            reverbRoomRow.setVisibility(nativeMode ? View.VISIBLE : View.GONE);
            subBassLabel.setText("MÉLYHANG");
            float subValue = nativeMode
                ? PulseSettings.subBassDb.getValue().floatValue()
                : PulseSettings.androidSubBassLevel.getValue().floatValue();
            subBassValue.setText(nativeMode
                ? String.format(java.util.Locale.US, "%.1f dB", subValue)
                : String.format(java.util.Locale.US, "%.1f / 24", subValue));
            subBassSlider.setProgress(Math.round(subValue * 2f));
            equalizer.invalidate();
        };
        nativeSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (checked) PulseNativeProfile.ensureInitialized();
            PulseSettings.nativeEngineEnabled.setValue(checked);
            updateEngineUi.run();
        });
        subBassSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float value = progress / 2f;
                if (PulseSettings.nativeEngineEnabled.getValue()) {
                    PulseSettings.subBassDb.setValue((double) value);
                    subBassValue.setText(String.format(java.util.Locale.US, "%.1f dB", value));
                } else {
                    PulseSettings.androidSubBassLevel.setValue((double) value);
                    subBassValue.setText(String.format(java.util.Locale.US, "%.1f / 24", value));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        updateEngineUi.run();

        Button reset = new Button(activity);
        reset.setText("Hangszínszabályzó visszaállítása");
        reset.setOnClickListener(view -> {
            for (int i = 0; i < 10; i++) setBand(i, 0.0);
            equalizer.invalidate();
        });

        Button pulseSettings = new Button(activity);
        pulseSettings.setText("PULSE beállítások");
        pulseSettings.setOnClickListener(view -> {
            dialogSettings(activity);
        });

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        actions.addView(pulseSettings);
        actions.addView(reset);
        content.addView(actions);

        AlertDialog dialog = new AlertDialog.Builder(activity)
            .setTitle("PULSE 10 sávos hangszínszabályzó")
            .setView(content)
            .setPositiveButton("Bezárás", (d, which) -> d.dismiss())
            .create();
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            int dialogWidth = activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 24);
            window.setLayout(
                Math.max(dp(activity, 220), dialogWidth),
                WindowManager.LayoutParams.WRAP_CONTENT
            );
        }
    }

    private static void addSliderRow(LinearLayout parent, LinearLayout row, Activity activity) {
        int spacing = dp(activity, 7);
        row.setPadding(0, dp(activity, 5), 0, dp(activity, 5));
        row.setMinimumHeight(dp(activity, 56));
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child instanceof SeekBar) {
                child.setMinimumHeight(dp(activity, 48));
            }
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = spacing;
        params.bottomMargin = spacing;
        parent.addView(row, params);
    }

    private static void dialogSettings(Activity activity) {
        try {
            app.reseam.runtime.Reseam.openSettings("yt-pulse");
        } catch (Throwable ignored) {
            // Keep the EQ dialog usable if the settings runtime is unavailable.
        }
    }

    private static int dp(Activity activity, float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static double getBand(int index) {
        switch (index) {
            case 0: return currentEq(0);
            case 1: return currentEq(1);
            case 2: return currentEq(2);
            case 3: return currentEq(3);
            case 4: return currentEq(4);
            case 5: return currentEq(5);
            case 6: return currentEq(6);
            case 7: return currentEq(7);
            case 8: return currentEq(8);
            default: return currentEq(9);
        }
    }

    private static double currentEq(int index) {
        boolean nativeMode = PulseSettings.nativeEngineEnabled.getValue();
        switch (index) {
            case 0: return (nativeMode ? PulseSettings.nativeEq31 : PulseSettings.eq31).getValue().doubleValue();
            case 1: return (nativeMode ? PulseSettings.nativeEq63 : PulseSettings.eq63).getValue().doubleValue();
            case 2: return (nativeMode ? PulseSettings.nativeEq125 : PulseSettings.eq125).getValue().doubleValue();
            case 3: return (nativeMode ? PulseSettings.nativeEq250 : PulseSettings.eq250).getValue().doubleValue();
            case 4: return (nativeMode ? PulseSettings.nativeEq500 : PulseSettings.eq500).getValue().doubleValue();
            case 5: return (nativeMode ? PulseSettings.nativeEq1k : PulseSettings.eq1k).getValue().doubleValue();
            case 6: return (nativeMode ? PulseSettings.nativeEq2k : PulseSettings.eq2k).getValue().doubleValue();
            case 7: return (nativeMode ? PulseSettings.nativeEq4k : PulseSettings.eq4k).getValue().doubleValue();
            case 8: return (nativeMode ? PulseSettings.nativeEq8k : PulseSettings.eq8k).getValue().doubleValue();
            default: return (nativeMode ? PulseSettings.nativeEq16k : PulseSettings.eq16k).getValue().doubleValue();
        }
    }

    private static void setBand(int index, double value) {
        boolean nativeMode = PulseSettings.nativeEngineEnabled.getValue();
        switch (index) {
            case 0: (nativeMode ? PulseSettings.nativeEq31 : PulseSettings.eq31).setValue(value); break;
            case 1: (nativeMode ? PulseSettings.nativeEq63 : PulseSettings.eq63).setValue(value); break;
            case 2: (nativeMode ? PulseSettings.nativeEq125 : PulseSettings.eq125).setValue(value); break;
            case 3: (nativeMode ? PulseSettings.nativeEq250 : PulseSettings.eq250).setValue(value); break;
            case 4: (nativeMode ? PulseSettings.nativeEq500 : PulseSettings.eq500).setValue(value); break;
            case 5: (nativeMode ? PulseSettings.nativeEq1k : PulseSettings.eq1k).setValue(value); break;
            case 6: (nativeMode ? PulseSettings.nativeEq2k : PulseSettings.eq2k).setValue(value); break;
            case 7: (nativeMode ? PulseSettings.nativeEq4k : PulseSettings.eq4k).setValue(value); break;
            case 8: (nativeMode ? PulseSettings.nativeEq8k : PulseSettings.eq8k).setValue(value); break;
            default: (nativeMode ? PulseSettings.nativeEq16k : PulseSettings.eq16k).setValue(value); break;
        }
    }

    private static final class EqualizerView extends View {
        private static final String[] LABELS = {
            "31", "63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"
        };
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private static final int[] SPECTRUM = {
            0xFFFF5C7A, 0xFFFF9F43, 0xFFFFD166, 0xFFB8E986, 0xFF55E6A5,
            0xFF43D9D9, 0xFF4DB6FF, 0xFF7C9CFF, 0xFFB58CFF, 0xFFFF7BD5
        };
        private final float density;

        EqualizerView(Activity activity) {
            super(activity);
            density = activity.getResources().getDisplayMetrics().density;
            setMinimumHeight(dp(activity, 180));
            setContentDescription("Tízsávos grafikus hangszínszabályzó. A függőleges csúszkákkal állítható az egyes frekvenciasávok erősítése.");
        }

        private float d(float value) { return value * density; }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = d(22);
            float right = getWidth() - d(6);
            float cell = (right - left) / 10f;
            float top = d(34);
            float bottom = getHeight() - d(34);
            float center = (top + bottom) / 2f;

            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(d(8));
            paint.setColor(0xFFB8C0CC);
            canvas.drawText("+12", d(1), top + d(3), paint);
            canvas.drawText("0", d(8), center + d(3), paint);
            canvas.drawText("-12", d(1), bottom, paint);

            for (int i = 0; i < 10; i++) {
                float x = left + cell * (i + 0.5f);
                float value = (float) getBand(i);
                float y = center - (value / 12f) * ((bottom - top) / 2f);

                paint.setStrokeWidth(d(2.5f));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(0xFF39414D);
                canvas.drawLine(x, top, x, bottom, paint);

                paint.setStrokeWidth(d(3.5f));
                paint.setColor(SPECTRUM[i]);
                canvas.drawLine(x, center, x, y, paint);

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(SPECTRUM[i]);
                canvas.drawCircle(x, y, d(5), paint);

                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(d(7.5f));
                paint.setColor(Color.WHITE);
                String valueText = (value > 0 ? "+" : "") + Math.round(value * 10f) / 10f;
                canvas.drawText(valueText, x, top - d(10), paint);

                paint.setTextSize(d(8));
                paint.setColor(0xFFB8C0CC);
                canvas.drawText(LABELS[i], x, getHeight() - d(10), paint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN ||
                event.getAction() == MotionEvent.ACTION_MOVE) {
                float left = d(22);
                float right = getWidth() - d(6);
                float cell = (right - left) / 10f;
                float top = d(34);
                float bottom = getHeight() - d(34);
                int band = Math.max(0, Math.min(9, (int) ((event.getX() - left) / cell)));
                float clampedY = Math.max(top, Math.min(bottom, event.getY()));
                float center = (top + bottom) / 2f;
                double value = ((center - clampedY) / ((bottom - top) / 2f)) * 12.0;
                value = Math.max(-12.0, Math.min(12.0, Math.round(value * 2.0) / 2.0));
                setBand(band, value);
                invalidate();
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP ||
                event.getAction() == MotionEvent.ACTION_CANCEL) {
                performClick();
                return true;
            }
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}
