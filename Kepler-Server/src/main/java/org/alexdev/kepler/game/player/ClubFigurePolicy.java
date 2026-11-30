package org.alexdev.kepler.game.player;

import java.util.regex.Pattern;

/** The additive Club hair sets require an active Club subscription, regardless of rank. */
public final class ClubFigurePolicy {
    private static final Pattern V14 = Pattern.compile("[0-9]{25}");
    private static final Pattern LOOK_HAIR = Pattern.compile("(?i)(^|\\.)hr-0*(901|903|909|91[0-9]|92[0-5])(?=-|$)");
    private static final Pattern LEGACY_HAIR = Pattern.compile("(?i)(^|&)hr=0*(901|903|90[5-9]|91[0-5])(?=/|&|$)");

    private ClubFigurePolicy() { }

    /** Preserve every other part and the colour: each VIP set inherits its fallback's palette. */
    public static String normalise(String figure, boolean activeClub) {
        return normalise(figure, activeClub, 'M');
    }

    public static String normalise(String figure, boolean activeClub, char sex) {
        if (figure == null || activeClub) {
            return figure;
        }

        if (V14.matcher(figure).matches()) {
            StringBuilder result = new StringBuilder(figure);
            for (int offset = 0; offset < figure.length(); offset += 5) {
                String set = figure.substring(offset, offset + 3);
                String replacement = fallback(set);
                if (!replacement.equals(set)) {
                    result.replace(offset, offset + 3, replacement);
                }
            }
            return result.toString();
        }

        String look = LOOK_HAIR.matcher(figure).replaceAll(match ->
                match.group(1) + "hr-" + fallback(match.group(2)));
        // The ampersand/RGB format stores cast models, rather than figuredata set IDs.
        return LEGACY_HAIR.matcher(look).replaceAll(match ->
                match.group(1) + "hr=" + fallbackModel(match.group(2), sex));
    }

    private static String fallback(String set) {
        return switch (set) {
            case "901" -> "105";
            case "903" -> "165";
            case "922" -> "500";
            case "923" -> "540";
            case "924" -> "545";
            case "925" -> "550";
            case "909" -> "170";
            case "916" -> "575";
            case "910" -> "155";
            case "911" -> "105";
            case "912" -> "105";
            case "913" -> "105";
            case "914" -> "105";
            case "915" -> "105";
            case "917" -> "500";
            case "918" -> "500";
            case "919" -> "500";
            case "920" -> "500";
            case "921" -> "500";
            default -> set;
        };
    }

    private static String fallbackModel(String model, char sex) {
        return switch (model) {
            case "901" -> "002";
            case "903" -> "024";
            case "905" -> "003";
            case "906" -> "011";
            case "907" -> "017";
            case "908" -> "018";
            case "909" -> "023";
            case "910" -> "010";
            case "911", "912", "913", "914", "915" -> Character.toUpperCase(sex) == 'F' ? "003" : "002";
            default -> model;
        };
    }
}
