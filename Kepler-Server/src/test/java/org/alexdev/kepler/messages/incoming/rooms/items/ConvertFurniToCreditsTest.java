package org.alexdev.kepler.messages.incoming.rooms.items;

import org.alexdev.kepler.dao.mysql.ItemDao;
import org.alexdev.kepler.game.fuserights.Fuseright;
import org.alexdev.kepler.game.item.Item;
import org.alexdev.kepler.game.item.base.ItemBehaviour;
import org.alexdev.kepler.game.item.base.ItemDefinition;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.player.PlayerDetails;
import org.alexdev.kepler.game.room.Room;
import org.alexdev.kepler.game.room.entities.RoomPlayer;
import org.alexdev.kepler.game.room.managers.RoomItemManager;
import org.alexdev.kepler.game.room.mapping.RoomMapping;
import org.alexdev.kepler.messages.outgoing.alert.ALERT;
import org.alexdev.kepler.messages.outgoing.user.currencies.CREDIT_BALANCE;
import org.alexdev.kepler.server.netty.streams.NettyRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.mockito.Mockito.*;

class ConvertFurniToCreditsTest {
    private final Player player = mock(Player.class);
    private final PlayerDetails details = mock(PlayerDetails.class);
    private final Room room = mock(Room.class);
    private final RoomMapping mapping = mock(RoomMapping.class);
    private final Item item = mock(Item.class);
    private final RoomItemManager items = mock(RoomItemManager.class);
    private final NettyRequest request = mock(NettyRequest.class);

    @BeforeEach
    void setUp() {
        RoomPlayer roomPlayer = mock(RoomPlayer.class);
        ItemDefinition definition = mock(ItemDefinition.class);
        when(player.getRoomUser()).thenReturn(roomPlayer);
        when(player.getDetails()).thenReturn(details);
        when(details.getId()).thenReturn(7);
        when(roomPlayer.getRoom()).thenReturn(room);
        when(room.isOwner(7)).thenReturn(true);
        when(room.getItemManager()).thenReturn(items);
        when(room.getMapping()).thenReturn(mapping);
        when(request.readInt()).thenReturn(11);
        when(items.getById(11)).thenReturn(item);
        when(item.getOwnerId()).thenReturn(7);
        when(item.hasBehaviour(ItemBehaviour.REDEEMABLE)).thenReturn(true);
        when(item.getDefinition()).thenReturn(definition);
        when(definition.getId()).thenReturn(3);
    }

    @ParameterizedTest
    @ValueSource(ints = {50, 600})
    void committedRedemptionUpdatesRoomAndWalletOnlyAfterDaoReturns(int amount) {
        try (var dao = mockStatic(ItemDao.class)) {
            dao.when(() -> ItemDao.redeemCreditItem(11, 7, 3)).thenAnswer(call -> {
                verifyNoInteractions(mapping);
                verify(details, never()).setCredits(anyInt());
                return 100 + amount;
            });
            new CONVERT_FURNI_TO_CREDITS().handle(player, request);
            dao.verify(() -> ItemDao.redeemCreditItem(11, 7, 3));
        }
        verify(mapping).removeItem(item);
        verify(details).setCredits(100 + amount);
        verify(player).send(isA(CREDIT_BALANCE.class));
    }

    @Test
    void rejectedRedemptionLeavesRoomAndWalletUntouched() {
        try (var dao = mockStatic(ItemDao.class)) {
            dao.when(() -> ItemDao.redeemCreditItem(11, 7, 3)).thenReturn(-1);
            new CONVERT_FURNI_TO_CREDITS().handle(player, request);
        }
        verifyNoInteractions(mapping);
        verify(details, never()).setCredits(anyInt());
        verify(player, never()).send(isA(CREDIT_BALANCE.class));
        verify(player).send(isA(ALERT.class));
    }

    @Test
    void itemAbsentFromCurrentRoomCannotBeRedeemed() {
        when(items.getById(11)).thenReturn(null);
        try (var dao = mockStatic(ItemDao.class)) {
            new CONVERT_FURNI_TO_CREDITS().handle(player, request);
            dao.verifyNoInteractions();
        }
        verifyNoInteractions(mapping);
        verify(details, never()).setCredits(anyInt());
        verify(player, never()).send(isA(CREDIT_BALANCE.class));
    }

    @Test
    void staffCannotCashAnotherPlayersFurniture() {
        when(room.isOwner(7)).thenReturn(false);
        when(player.hasFuse(Fuseright.ANY_ROOM_CONTROLLER)).thenReturn(true);
        when(item.getOwnerId()).thenReturn(8);
        try (var dao = mockStatic(ItemDao.class)) {
            new CONVERT_FURNI_TO_CREDITS().handle(player, request);
            dao.verifyNoInteractions();
        }
        verifyNoInteractions(mapping);
        verify(details, never()).setCredits(anyInt());
        verify(player, never()).send(isA(CREDIT_BALANCE.class));
    }
}
