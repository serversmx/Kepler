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
}
