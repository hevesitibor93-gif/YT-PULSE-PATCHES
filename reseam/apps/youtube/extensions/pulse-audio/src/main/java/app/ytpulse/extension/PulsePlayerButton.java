package app.ytpulse.extension;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.util.AttributeSet;
import android.widget.ImageView;

/**
 * Small native player-overlay shortcut that opens the YT PULSE graphic equalizer.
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
}
