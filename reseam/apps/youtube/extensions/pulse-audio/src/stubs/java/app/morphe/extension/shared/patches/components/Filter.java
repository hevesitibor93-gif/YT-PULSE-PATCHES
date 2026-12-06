package app.morphe.extension.shared.patches.components;

/** Compile-only stand-in; the real class is supplied by the Anddea extension bundle. */
public abstract class Filter {
    public enum FilterContentType {
        IDENTIFIER,
        PATH,
        ALLVALUE,
        PROTOBUFFER
    }

    protected final void addPathCallbacks(StringFilterGroup... groups) {}

    public boolean isFiltered(
            String path,
            String identifier,
            String allValue,
            byte[] buffer,
            StringFilterGroup matchedGroup,
            FilterContentType contentType,
            int contentIndex
    ) {
        return true;
    }
}
