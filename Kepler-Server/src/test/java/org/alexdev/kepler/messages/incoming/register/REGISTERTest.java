package org.alexdev.kepler.messages.incoming.register;

import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerManager;
import org.alexdev.kepler.server.netty.streams.NettyRequest;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class REGISTERTest {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("hairCases")
    void normalRegistrationStartsWithFreeHairPreservingTheRestOfTheFigure(String figure, String fallback, String sex) throws Exception {
        var manager = spy(new PlayerManager());
        doReturn("hashed-password").when(manager).createPassword("testpass");
        var reader = mock(NettyRequest.class);
        when(reader.remainingBytes()).thenReturn(new byte[]{1}, new byte[]{1}, new byte[]{1},
                new byte[]{1}, new byte[]{1}, new byte[]{1}, new byte[]{1}, new byte[0]);
        when(reader.readBase64()).thenReturn(2, 4, 5, 7, 8, 3, 6);
        when(reader.readString()).thenReturn("NewPlayer", figure, sex,
                "new@example.test", "01.01.2000", "testpass", "Hello");
        try (var managers = mockStatic(PlayerManager.class); var dao = mockStatic(PlayerDao.class)) {
            managers.when(PlayerManager::getInstance).thenReturn(manager);
            new REGISTER().handle(mock(Player.class), reader);
            dao.verify(() -> PlayerDao.register("NewPlayer", "hashed-password",
                    fallback, sex, "new@example.test", "01.01.2000"));
        }
    }

    static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> hairCases() throws Exception {
        try (var stream = REGISTERTest.class.getResourceAsStream("/figures/club-hair-mapping.json");
             var reader = new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)) {
            var cases = new java.util.ArrayList<org.junit.jupiter.params.provider.Arguments>();
            for (var value : com.google.gson.JsonParser.parseReader(reader).getAsJsonArray()) {
                var row = value.getAsJsonObject();
                String sex = row.get("sex").getAsString();
                String tail = sex.equals("F") ? "0160001695017250163003" : "0118001270012900121003";
                cases.add(org.junit.jupiter.params.provider.Arguments.of(row.get("set").getAsString() + tail,
                        row.get("fallback_set").getAsString() + tail, sex));
            }
            return cases.stream();
        }
    }

}
