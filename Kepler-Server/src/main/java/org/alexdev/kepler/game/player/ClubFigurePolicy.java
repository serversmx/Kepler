package org.alexdev.kepler.game.player;

import java.util.regex.Pattern;

/** The two additive VIP hair sets require an active Club subscription, regardless of rank. */
public final class ClubFigurePolicy {
    private static final Pattern V14 = Pattern.compile("[0-9]{25}");
    private static final Pattern LOOK_HAIR = Pattern.compile("(?i)(^|\\.)hr-0*(901|903)(?=-|$)");
    private static final Pattern LEGACY_HAIR = Pattern.compile("(?i)(^|&)hr=0*(901|903)(?=/|&|$)");

    private ClubFigurePolicy() { }

    /** Preserve every other part and the colour: each VIP set inherits its fallback's palette. */
    public static String normalise(String figure, boolean activeClub) {
        if (figure == null || activeClub) {
            return figure;
        }

        if (V14.matcher(figure).matches()) {
            StringBuilder result = new StringBuilder(figure);
            for (int offset = 0; offset < figure.length(); offset += 5) {
                String set = figure.substring(offset, offset + 3);
                if (set.equals("901") || set.equals("903")) {
                    result.replace(offset, offset + 3, fallback(set));
                }
            }
            return result.toString();
        }

        String look = LOOK_HAIR.matcher(figure).replaceAll(match ->
                match.group(1) + "hr-" + fallback(match.group(2)));
        // The ampersand/RGB format stores cast models, rather than figuredata set IDs.
        return LEGACY_HAIR.matcher(look).replaceAll(match ->
                match.group(1) + "hr=" + (match.group(2).equals("901") ? "002" : "024"));
    }

    private static String fallback(String set) {
        return set.equals("901") ? "105" : "165";
    }
}
