package org.alexdev.kepler.game.club;

import org.alexdev.kepler.dao.mysql.CurrencyDao;
import org.alexdev.kepler.game.player.*;
import org.alexdev.kepler.messages.outgoing.alert.ALERT;
import org.alexdev.kepler.server.netty.streams.NettyResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.alexdev.kepler.dao.mysql.PlayerDao;
import org.alexdev.kepler.game.room.Room;
import org.alexdev.kepler.game.room.entities.RoomPlayer;
import org.alexdev.kepler.messages.outgoing.user.USER_OBJECT;
import org.alexdev.kepler.messages.outgoing.rooms.user.FIGURE_CHANGE;
import org.alexdev.kepler.messages.outgoing.handshake.AVAILABLE_SETS;
import org.alexdev.kepler.util.DateUtil;
import org.alexdev.kepler.util.config.GameConfiguration;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.ArrayList;
import java.util.List;

import static org.mockito.Mockito.*;

class ClubSubscriptionTest {
    @Test void insufficientCreditsSendAlertWithoutChangingSubscriptionOrBalance() throws Exception {
        Player player = mock(Player.class);
        PlayerDetails details = mock(PlayerDetails.class);
        when(player.getDetails()).thenReturn(details);
        when(details.getCredits()).thenReturn(24);
        try (var currency = mockStatic(CurrencyDao.class)) {
            ClubSubscription.subscribeClub(player, 31, 25);
            ArgumentCaptor<ALERT> alert = ArgumentCaptor.forClass(ALERT.class);
            verify(player).send(alert.capture());
            NettyResponse response = mock(NettyResponse.class);
            alert.getValue().compose(response);
            verify(response).writeString("No tienes suficientes creditos para comprar Habbo Club.");
            verify(details, never()).setClubExpiration(anyLong());
            verify(player, never()).refreshClub();
            currency.verifyNoInteractions();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"9011918501275343000621022", "9030818501275343000621022"})
    void loginOrRefreshReplacesExpiredHairOnceAndUpdatesTheRoom(String figure) {
        var player = mock(Player.class);
        var details = new PlayerDetails();
        details.setFigure(figure);
        details.setMotto("Mision intacta");
        details.setClubExpiration(DateUtil.getCurrentTimeSeconds() - 1);
        var roomUser = mock(RoomPlayer.class);
        var room = mock(Room.class);
        when(player.getDetails()).thenReturn(details);
        when(player.getRoomUser()).thenReturn(roomUser);
        when(roomUser.getRoom()).thenReturn(room);
        try (var dao = mockStatic(PlayerDao.class)) {
            Assertions.assertThat(ClubSubscription.refreshFigure(player)).isTrue();
            Assertions.assertThat(details.getFigure()).isEqualTo(
                    figure.startsWith("901") ? "1051918501275343000621022" : "1650818501275343000621022");
            Assertions.assertThat(details.getMotto()).isEqualTo("Mision intacta");
            Assertions.assertThat(ClubSubscription.refreshFigure(player)).isFalse();
            dao.verify(() -> PlayerDao.saveDetails(details), times(1));
            verify(player).send(isA(USER_OBJECT.class));
            verify(room).send(isA(FIGURE_CHANGE.class));
        }
    }

    @Test
    void activeClubHairSurvivesLoginRefreshWithoutWriting() {
        var player = mock(Player.class);
        var details = new PlayerDetails();
        details.setFigure("9030818501275343000621022");
        details.setClubExpiration(DateUtil.getCurrentTimeSeconds() + 3600);
        when(player.getDetails()).thenReturn(details);
        try (var dao = mockStatic(PlayerDao.class)) {
            Assertions.assertThat(ClubSubscription.refreshFigure(player)).isFalse();
            dao.verifyNoInteractions();
            verify(player, never()).send(any());
        }
    }

    @Test
    void existingGameTickRefreshesClubOnlyWhenItExpiresIncludingOutsideRooms() {
        var player = mock(Player.class);
        var details = new PlayerDetails();
        details.setBadges(new ArrayList<>());
        when(player.getDetails()).thenReturn(details);
        details.setClubExpiration(DateUtil.getCurrentTimeSeconds() + 3600);
        ClubSubscription.refreshExpiredSubscription(player);
        verify(player, never()).refreshClub();
        details.setClubExpiration(DateUtil.getCurrentTimeSeconds() - 1);
        ClubSubscription.refreshExpiredSubscription(player);
        verify(player).refreshClub();
        details.setClubExpiration(0);
        ClubSubscription.refreshExpiredSubscription(player);
        verify(player, times(1)).refreshClub();
    }

    @Test
    void reconnectAfterExpirationPersistsFallbackOutsideRoomsBeforeNextLoginInfo() {
        var player = mock(Player.class);
        var persisted = new PlayerDetails();
        persisted.fill(7, "ClubUser", "9030818501275343000621022", "Mision intacta", "M");
        persisted.setClubExpiration(DateUtil.getCurrentTimeSeconds() - 1);
        when(player.getDetails()).thenReturn(persisted);
        when(player.getRoomUser()).thenReturn(mock(RoomPlayer.class));
        try (var dao = mockStatic(PlayerDao.class)) {
            Assertions.assertThat(ClubSubscription.refreshFigure(player)).isTrue();
            Assertions.assertThat(persisted.getFigure()).isEqualTo("1650818501275343000621022");
            Assertions.assertThat(persisted.getMotto()).isEqualTo("Mision intacta");
            dao.verify(() -> PlayerDao.saveDetails(persisted));
            verify(player).send(isA(USER_OBJECT.class));
        }
    }

    @Test
    void expirationPersistsHistoricalHairRemovalAndDoesNotWriteAgainOnTheNextTick() {
        var player = spy(new Player(mock(org.alexdev.kepler.server.netty.NettyPlayerNetwork.class)));
        doNothing().when(player).send(any());
        doNothing().when(player).refreshFuserights();
        var details = player.getDetails();
        details.setFigure("9011918501275343000621022");
        details.setClubExpiration(DateUtil.getCurrentTimeSeconds() - 1);
        details.setBadges(new ArrayList<>(List.of("HC1")));
        when(player.getDetails()).thenReturn(details);
        when(player.getRoomUser()).thenReturn(mock(RoomPlayer.class));
        doCallRealMethod().when(player).refreshClub();
        var config = mock(GameConfiguration.class);
        when(config.getString("users.figure.parts.default")).thenReturn("105,165");
        try (var dao = mockStatic(PlayerDao.class);
             var configs = mockStatic(GameConfiguration.class)) {
            configs.when(GameConfiguration::getInstance).thenReturn(config);
            ClubSubscription.refreshExpiredSubscription(player);
            ClubSubscription.refreshExpiredSubscription(player);
            Assertions.assertThat(details.getFigure()).isEqualTo("1051918501275343000621022");
            Assertions.assertThat(details.getClubExpiration()).isZero();
            Assertions.assertThat(details.getBadges()).doesNotContain("HC1");
            dao.verify(() -> PlayerDao.saveDetails(details), times(1));
            dao.verify(() -> PlayerDao.saveSubscription(details), times(1));
            dao.verifyNoMoreInteractions();
            verify(player, times(1)).refreshClub();
            var sets = ArgumentCaptor.forClass(AVAILABLE_SETS.class);
            verify(player).send(sets.capture());
            var response = mock(NettyResponse.class);
            sets.getValue().compose(response);
            verify(response).write("[105,165]");
        }
    }

    @Test
    void onlineListEntryStillLoadingLoginBadgesIsNotRefreshedByTheGameLoop() {
        var player = mock(Player.class);
        var details = new PlayerDetails();
        details.setClubExpiration(DateUtil.getCurrentTimeSeconds() - 1);
        when(player.getDetails()).thenReturn(details);
        ClubSubscription.refreshExpiredSubscription(player);
        verify(player, never()).refreshClub();
    }
}
