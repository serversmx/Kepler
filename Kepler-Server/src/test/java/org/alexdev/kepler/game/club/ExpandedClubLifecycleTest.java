package org.alexdev.kepler.game.club;

import com.google.gson.JsonParser;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.room.entities.RoomPlayer;
import org.alexdev.kepler.messages.outgoing.user.USER_OBJECT;
import org.alexdev.kepler.util.DateUtil;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ExpandedClubLifecycleTest {
    @Test
    void everyGenderAndSetSurvivesActiveClubAndExpiresToItsFreeSameColourHair() throws Exception {
        try (var stream = getClass().getResourceAsStream("/figures/club-hair-mapping.json");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            for (var value : JsonParser.parseReader(reader).getAsJsonArray()) {
                var row = value.getAsJsonObject();
                char sex = row.get("sex").getAsString().charAt(0);
                String set = row.get("set").getAsString();
                String fallback = row.get("fallback_set").getAsString();
                int color = row.getAsJsonArray("colors").size();
                String body = sex == 'F' ? "60001695017250163003" : "18001270012900121003";
                String figure = set + String.format("%02d", color) + body;
                var player = mock(Player.class);
                var details = new PlayerDetails();
                details.setSex(sex);
                details.setFigure(figure);
                details.setMotto("Intacta");
                details.setClubExpiration(DateUtil.getCurrentTimeSeconds() + 3600);
                when(player.getDetails()).thenReturn(details);
                when(player.getRoomUser()).thenReturn(mock(RoomPlayer.class));
                try (var dao = mockStatic(PlayerDao.class)) {
                    assertThat(ClubSubscription.refreshFigure(player)).isFalse();
                    assertThat(details.getFigure()).isEqualTo(figure);
                    dao.verifyNoInteractions();
                    details.setClubExpiration(DateUtil.getCurrentTimeSeconds() - 1);
                    assertThat(ClubSubscription.refreshFigure(player)).isTrue();
                    assertThat(details.getFigure()).isEqualTo(fallback + String.format("%02d", color) + body);
                    assertThat(details.getSex()).isEqualTo(sex);
                    assertThat(details.getMotto()).isEqualTo("Intacta");
                    assertThat(ClubSubscription.refreshFigure(player)).isFalse();
                    dao.verify(() -> PlayerDao.saveDetails(details), times(1));
                    verify(player).send(isA(USER_OBJECT.class));
                }
            }
        }
    }
}
