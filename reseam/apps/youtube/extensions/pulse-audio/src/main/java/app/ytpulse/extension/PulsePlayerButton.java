package app.ytpulse.extension;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ImageView;

import app.reseam.runtime.Reseam;

/**
 * Small native player-overlay shortcut that opens the YT PULSE settings page.
 * Inflated directly from YouTube's player controls layout.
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
        setClickable(true);
        setFocusable(true);
        setOnClickListener(view -> Reseam.openSettings("yt-pulse"));
    }
}
