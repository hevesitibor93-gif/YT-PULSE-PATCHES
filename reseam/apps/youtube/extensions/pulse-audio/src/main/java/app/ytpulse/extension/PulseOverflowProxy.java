package app.ytpulse.extension;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.util.AttributeSet;
import android.view.View;

/**
 * Transparent tap proxy over YouTube's original player settings gear.
 * It forwards the tap to the native gear, then adds the PULSE row to the opened flyout.
 */
public final class PulseOverflowProxy extends View {
    public PulseOverflowProxy(Context context) {
        super(context);
        initialize();
    }

    public PulseOverflowProxy(Context context, AttributeSet attrs) {
        super(context, attrs);
        initialize();
    }

    public PulseOverflowProxy(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initialize();
    }

    private void initialize() {
        setClickable(true);
        setFocusable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setBackgroundColor(android.graphics.Color.TRANSPARENT);
        setOnClickListener(view -> {
            View gear = findActivityView("new_player_overflow_button");
            if (gear == null) gear = findActivityView("player_overflow_button");
            if (gear != null) gear.performClick();
            postDelayed(PulseFlyoutMenu::attachToCurrentFlyout, 220L);
        });
    }

    private View findActivityView(String resourceName) {
        Context context = getContext();
        while (context instanceof ContextWrapper && !(context instanceof Activity)) {
            context = ((ContextWrapper) context).getBaseContext();
        }
        if (!(context instanceof Activity)) return null;
        int id = context.getResources().getIdentifier(
            resourceName, "id", context.getPackageName()
        );
        return id == 0 ? null : ((Activity) context).findViewById(id);
    }
}
