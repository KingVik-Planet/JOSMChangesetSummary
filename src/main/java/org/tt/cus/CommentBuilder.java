package org.tt.cus;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides what the final comment looks like.
 * - keeps whatever text the mapper wrote
 * - removes summary sentences written by this plugin for earlier uploads (JOSM restores the
 *   last comment in the box, so they would otherwise stay stale), then writes a fresh one
 * - appends a summary only when the remaining text is just hashtags / very short
 * - makes sure #tt_event and #CUS_TT are present (never duplicated)
 */
public final class CommentBuilder {

    static final String EVENT_TAG = "#tt_event";
    static final String USAGE_TAG = "#CUS_TT";
    static final int MAX_LENGTH = 255; // OSM changeset comment limit

    private static final Pattern HASHTAG = Pattern.compile("#\\S+");

    // A sentence in exactly the format ChangeSummary writes, for example:
    // "Added 12 buildings, modified 3 highways and 2 waterways, deleted 1 POI."
    private static final String ITEM = "\\d+ (?:buildings?|highways?|waterways?|POIs?|features?)";
    private static final String PART = "(?:[Aa]dded|[Mm]odified|[Dd]eleted) " + ITEM + "(?: and " + ITEM + ")*";
    private static final Pattern OWN_SUMMARY =
            Pattern.compile("(?<!\\w)" + PART + "(?:, " + PART + ")*(?:\\.\\.\\.|\\.)(?=\\s|$)");

    private CommentBuilder() {
    }

    /**
     * @param existing comment currently in the box
     * @param summary  summary of the current upload, without trailing dot (may be empty)
     */
    public static String build(String existing, String summary) {
        String base = existing == null ? "" : existing.trim();

        // Remove our own summaries from earlier uploads, so a fresh one is written.
        Matcher own = OWN_SUMMARY.matcher(base);
        if (own.find()) {
            base = own.replaceAll(" ");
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
        // Cut only between parts (", ") so the shortened sentence is still recognizable later.
        if (result.length() > MAX_LENGTH && !inserted.isEmpty()) {
            int room = MAX_LENGTH - base.length() - tagPart.length() - 2 /* spaces */ - 3 /* "..." */;
            inserted = "";
            if (room > 0 && summary.length() > room) {
                int idx = summary.substring(0, room).lastIndexOf(", ");
                if (idx > 0) {
                    inserted = summary.substring(0, idx) + "...";
                }
            }
            result = join(base, inserted, tagPart);
        }
        if (result.length() > MAX_LENGTH) {
            result = result.substring(0, MAX_LENGTH);
        }
        return result;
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
