package app.ytpulse.extension;

import app.morphe.extension.shared.patches.components.Filter;
import app.morphe.extension.shared.patches.components.StringFilterGroup;
import app.reseam.runtime.Export;

/** Adds a fail-open, home-only filter to Anddea's existing Litho filter pipeline. */
@Export
public final class PulseSmartRecommendationsFilter extends Filter {
    public PulseSmartRecommendationsFilter() {
        addPathCallbacks(new StringFilterGroup(null, "video_lockup_with_attachment."));
    }

    @Override
    public boolean isFiltered(
            String path,
            String identifier,
            String allValue,
            byte[] buffer,
            StringFilterGroup matchedGroup,
            FilterContentType contentType,
            int contentIndex
    ) {
        return PulseSmartRecommendations.shouldHide(path, buffer);
    }
}
