package org.alexdev.kepler.game.room;

import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.room.entities.RoomPlayer;
import org.alexdev.kepler.messages.outgoing.user.USER_OBJECT;
import org.alexdev.kepler.util.DateUtil;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RoomPlayerClubFigureTest {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void normalCmsAppearanceRefreshUsesCurrentEntitlementAndKeepsMotto(boolean activeClub) {
        var player = mock(Player.class);
        var current = new PlayerDetails();
        current.fill(7, "ClubUser", "1051918501275343000621022", "Old motto", "M");
        current.setClubExpiration(activeClub ? DateUtil.getCurrentTimeSeconds() + 3600 : 0);
        when(player.getDetails()).thenReturn(current);
        var stored = new PlayerDetails();
        stored.fill(7, "ClubUser", "9011918501275343000621022", "Nueva mision", "M");
        try (var dao = mockStatic(PlayerDao.class)) {
            dao.when(() -> PlayerDao.getDetails(7)).thenReturn(stored);
            new RoomPlayer(player).refreshAppearance();
            assertThat(current.getFigure()).isEqualTo(activeClub
                    ? "9011918501275343000621022" : "1051918501275343000621022");
            assertThat(current.getMotto()).isEqualTo("Nueva mision");
            dao.verify(() -> PlayerDao.saveDetails(current), times(activeClub ? 0 : 1));
            verify(player).send(isA(USER_OBJECT.class));
        }
    }
}
