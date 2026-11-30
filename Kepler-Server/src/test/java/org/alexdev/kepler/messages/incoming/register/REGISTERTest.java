package org.alexdev.kepler.messages.incoming.register;

import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerManager;
import org.alexdev.kepler.server.netty.streams.NettyRequest;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class REGISTERTest {
    @Test
    void normalRegistrationStartsWithFreeHairPreservingTheRestOfTheFigure() throws Exception {
        var manager = spy(new PlayerManager());
        doReturn("hashed-password").when(manager).createPassword("testpass");
        var reader = mock(NettyRequest.class);
        when(reader.remainingBytes()).thenReturn(new byte[]{1}, new byte[]{1}, new byte[]{1},
                new byte[]{1}, new byte[]{1}, new byte[]{1}, new byte[]{1}, new byte[0]);
        when(reader.readBase64()).thenReturn(2, 4, 5, 7, 8, 3, 6);
        when(reader.readString()).thenReturn("NewPlayer", "9030818501275343000621022", "M",
                "new@example.test", "01.01.2000", "testpass", "Hello");
        try (var managers = mockStatic(PlayerManager.class); var dao = mockStatic(PlayerDao.class)) {
            managers.when(PlayerManager::getInstance).thenReturn(manager);
            new REGISTER().handle(mock(Player.class), reader);
            dao.verify(() -> PlayerDao.register("NewPlayer", "hashed-password",
                    "1650818501275343000621022", "M", "new@example.test", "01.01.2000"));
        }
    }
}
