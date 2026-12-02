package org.tt.cus;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Decides what the final comment looks like.
 * - keeps whatever text is already there
 * - replaces the summary this plugin wrote for the PREVIOUS upload (JOSM restores the
 *   last comment in the box, so it would otherwise stay stale)
 * - appends a summary only when the existing text is just hashtags / very short
 * - makes sure #tt_event and #CUS_TT are present (never duplicated)
 */
public final class CommentBuilder {

    static final String EVENT_TAG = "#tt_event";
    static final String USAGE_TAG = "#CUS_TT";
    static final int MAX_LENGTH = 255; // OSM changeset comment limit

    private static final Pattern HASHTAG = Pattern.compile("#\\S+");

    /** comment = the full text for the box; inserted = the summary text we added (may be empty). */
    public record Result(String comment, String inserted) {
    }

    private CommentBuilder() {
    }

    /**
     * @param existing         comment currently in the box
     * @param summary          summary of the current upload, without trailing dot
     * @param previousInserted summary text this plugin inserted last time (may be null or empty)
     */
    public static Result build(String existing, String summary, String previousInserted) {
        String base = existing == null ? "" : existing.trim();

        // Remove our own summary from the previous upload, so it is rewritten for this one.
        if (previousInserted != null && !previousInserted.isEmpty() && base.contains(previousInserted)) {
            base = base.replace(previousInserted, " ");
            base = removeToken(base, EVENT_TAG);
            base = removeToken(base, USAGE_TAG);
            base = base.replaceAll("\\s+", " ").trim();
        }

        // "Enough" = has at least a few real words besides hashtags
        String withoutTags = HASHTAG.matcher(base).replaceAll("").trim();
        boolean descriptive = !withoutTags.isEmpty() && withoutTags.split("\\s+").length >= 4;

        StringBuilder tags = new StringBuilder();
        appendIfMissing(tags, base, EVENT_TAG);
        appendIfMissing(tags, base, USAGE_TAG);
        String tagPart = tags.toString().trim();

        String inserted = "";
        if (!descriptive && summary != null && !summary.isEmpty()) {
            inserted = summary + ".";
        }
        String result = join(base, inserted, tagPart);

        // Respect the 255-char limit: shorten the summary, never the hashtags.
        if (result.length() > MAX_LENGTH && !inserted.isEmpty()) {
            int room = MAX_LENGTH - base.length() - tagPart.length() - 2 /* spaces */ - 3 /* "..." */;
            inserted = "";
            if (room >= 10) {
                String cut = summary.substring(0, Math.min(summary.length(), room));
                if (summary.length() > room) {
                    int idx = Math.max(cut.lastIndexOf(','), cut.lastIndexOf(' '));
                    if (idx >= 10) {
                        cut = cut.substring(0, idx);
                    }
                }
                inserted = cut.trim() + "...";
            }
            result = join(base, inserted, tagPart);
        }
        if (result.length() > MAX_LENGTH) {
            result = result.substring(0, MAX_LENGTH);
            if (!result.contains(inserted)) {
                inserted = "";
            }
        }
        return new Result(result, inserted);
    }

    private static String join(String... parts) {
        List<String> nonEmpty = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.isEmpty()) {
                nonEmpty.add(p);
            }
        }
        return String.join(" ", nonEmpty);
    }

    private static String removeToken(String text, String token) {
        List<String> kept = new ArrayList<>();
        for (String t : text.split("\\s+")) {
            if (!t.isEmpty() && !t.equalsIgnoreCase(token)) {
                kept.add(t);
            }
        }
        return String.join(" ", kept);
    }

    private static void appendIfMissing(StringBuilder sb, String text, String tag) {
        if (!text.toLowerCase().contains(tag.toLowerCase())) {
            sb.append(' ').append(tag);
        }
    }
}
