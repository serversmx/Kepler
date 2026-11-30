package org.alexdev.kepler.game.player;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ClubFigurePolicyTest {
    @ParameterizedTest
    @CsvSource({
            "9011918501275343000621022,1051918501275343000621022",
            "9030818501275343000621022,1650818501275343000621022",
            "1850190308275343000621022,1850116508275343000621022",
            "hd-180-1.hr-901-19.ch-255-70,hd-180-1.hr-105-19.ch-255-70",
            "hr-903-8.hd-180-1.ch-255-70,hr-165-8.hd-180-1.ch-255-70",
            "hr=901/19&hd=180/1&ch=255/70,hr=002/19&hd=180/1&ch=255/70",
            "hd=180/1&hr=903/8&ch=255/70,hd=180/1&hr=024/8&ch=255/70"
    })
    void freeAccountsKeepTheMatchingOriginalHairPaletteAndEveryOtherPart(String figure, String fallback) {
        assertThat(ClubFigurePolicy.normalise(figure, false)).isEqualTo(fallback);
        assertThat(ClubFigurePolicy.normalise(figure, true)).isEqualTo(figure);
    }

    @Test
    void existingFreeLooksAndOtherPartsAreUnchanged() {
        for (String figure : new String[]{"1051918501275343000621022", "1650818501275343000621022",
                "hr-105-19.ch-901-1", "hr=165/8&ch=903/70", "10001180012700129001", ""}) {
            assertThat(ClubFigurePolicy.normalise(figure, false)).isEqualTo(figure);
        }
        assertThat(ClubFigurePolicy.normalise(null, false)).isNull();
    }

    @Test
    void expandedSetsPreserveEveryPaletteIndexAndUseModelsOnlyInLegacyFormat() throws Exception {
        try (var stream = getClass().getResourceAsStream("/figures/club-hair-mapping.json");
             var reader = new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)) {
            for (var value : com.google.gson.JsonParser.parseReader(reader).getAsJsonArray()) {
                var row = value.getAsJsonObject();
                String set = row.get("set").getAsString();
                String fallback = row.get("fallback_set").getAsString();
                String model = row.get("model").getAsString();
                String fallbackModel = String.format("%03d", row.get("fallback_model").getAsInt());
                char sex = row.get("sex").getAsString().charAt(0);
                for (int color = 1; color <= row.getAsJsonArray("colors").size(); color++) {
                    String tail = String.format("%02d18001270012900121003", color);
                    assertThat(ClubFigurePolicy.normalise(set + tail, false, sex)).isEqualTo(fallback + tail);
                    assertThat(ClubFigurePolicy.normalise(set + tail, true, sex)).isEqualTo(set + tail);
                    String lookTail = "-" + color + ".ch-210-3";
                    assertThat(ClubFigurePolicy.normalise("hr-0" + set + lookTail, false, sex))
                            .isEqualTo("hr-" + fallback + lookTail);
                }
                String rgbTail = "/103,78,59&ch=202/139,24,32";
                assertThat(ClubFigurePolicy.normalise("hr=0" + model + rgbTail, false, sex))
                        .isEqualTo("hr=" + fallbackModel + rgbTail);
            }
        }
        for (String figure : new String[]{"hr=916/103,78,59", "hr=921/103,78,59", "hr-904-1.ch-911-1", "hr-926-1.ch-917-1", "hr-905-45.sh-905-68", "hr-906-45.sh-906-68", "hr-907-45.sh-907-68", "hr-908-45.sh-908-68", "1050118001270019050121003", "1050118001270019060121003", "1050118001270019070121003", "1050118001270019080121003", "hr-500-45.sh-905-68", "hr-540-45.sh-906-68", "hr-545-45.sh-907-68", "hr-550-45.sh-908-68"}) {
            assertThat(ClubFigurePolicy.normalise(figure, false, 'F')).isEqualTo(figure);
        }
    }

}
