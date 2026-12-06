package app.ytpulse.extension;

import android.view.View;
import android.widget.ImageView;

import app.reseam.runtime.Export;
import app.reseam.runtime.Reseam;

/** Small player-overlay shortcut to the PULSE DSP settings. */
@SuppressWarnings("unused")
public final class PulsePlayerButton {
    private static ImageView button;
    private static View placeholder;

    private PulsePlayerButton() {}

    @Export
    public static void initializeButton(View controlsView) {
        try {
            int buttonId = controlsView.getResources().getIdentifier(
                "yt_pulse_button", "id", controlsView.getContext().getPackageName()
            );
            int placeholderId = controlsView.getResources().getIdentifier(
                "yt_pulse_button_placeholder", "id", controlsView.getContext().getPackageName()
            );
            button = controlsView.findViewById(buttonId);
            placeholder = controlsView.findViewById(placeholderId);
            if (button == null) return;
            button.setOnClickListener(view -> Reseam.openSettings("yt-pulse"));
            button.setVisibility(View.GONE);
            if (placeholder != null) placeholder.setVisibility(View.GONE);
        } catch (Throwable ignored) {
            button = null;
            placeholder = null;
        }
    }

    @Export
    public static void setVisibility(boolean visible, boolean animated) {
        updateVisibility(visible);
    }

    @Export
    public static void setVisibilityImmediate(boolean visible) {
        updateVisibility(visible);
    }

    @Export
    public static void setVisibilityNegatedImmediate() {
        updateVisibility(false);
    }

    private static void updateVisibility(boolean visible) {
        if (button == null) return;
        button.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (placeholder != null) {
            placeholder.setVisibility(visible ? View.GONE : View.VISIBLE);
        }
    }
}
