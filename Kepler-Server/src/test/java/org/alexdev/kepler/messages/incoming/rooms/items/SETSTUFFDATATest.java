package org.alexdev.kepler.messages.incoming.rooms.items;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.alexdev.kepler.game.fuserights.Fuseright;
import org.alexdev.kepler.game.item.Item;
import org.alexdev.kepler.game.item.base.ItemBehaviour;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.game.room.Room;
import org.alexdev.kepler.game.room.mapping.RoomTile;
import org.alexdev.kepler.server.netty.streams.NettyRequest;
import org.alexdev.kepler.util.encoding.Base64Encoding;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SETSTUFFDATATest {
    private final Player player = mock(Player.class, RETURNS_DEEP_STUBS);
    private final Room room = mock(Room.class, RETURNS_DEEP_STUBS);
    private final RoomTile tile = mock(RoomTile.class);
    private final Item item = spy(new Item());

    private void gate(String sprite, String state) {
        item.setId(66);
        item.getDefinition().setSprite(sprite);
        item.getDefinition().addBehaviour(ItemBehaviour.GATE);
        item.getDefinition().addBehaviour(ItemBehaviour.REQUIRES_RIGHTS_FOR_INTERACTION);
        item.setCustomData(state);
        doReturn(tile).when(item).getTile();
        doNothing().when(item).updateStatus();
        doNothing().when(item).save();
        when(tile.getEntities()).thenReturn(List.of());
        when(player.getRoomUser().getRoom()).thenReturn(room);
        when(player.getDetails().getId()).thenReturn(7);
        when(room.hasRights(7)).thenReturn(true);
        when(room.getItemManager().getById(66)).thenReturn(item);
    }

    /** v14 client framing: command 74 followed by B64-length strings. */
    private void interact(String state) {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeBytes(Base64Encoding.encode(74, 2));
        for (String part : List.of("66", state)) {
            byte[] bytes = part.getBytes(StandardCharsets.ISO_8859_1);
            buffer.writeBytes(Base64Encoding.encode(bytes.length, 2));
            buffer.writeBytes(bytes);
        }
        NettyRequest request = new NettyRequest(buffer);
        try {
            new SETSTUFFDATA().handle(player, request);
            assertThat(buffer.readableBytes()).isZero();
        } finally {
            request.dispose();
        }
    }

    @ParameterizedTest
    @CsvSource({"C,2,O", "O,1,C", "C,O,O", "O,C,C"})
    void executiveGateAcceptsNumericAndLegacyStatesWithoutChangingStoredFormat(String before, String input, String after) {
        gate("exe_gate", before);
        interact(input);

        assertThat(item.getCustomData()).isEqualTo(after);
        assertThat(item.isGateOpen()).isEqualTo("O".equals(after));
        verify(item).updateStatus();
        verify(item).save();
        verify(player.getRoomUser()).setLastItemInteraction(item);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "2", "0", "3", "-1"})
    void ordinaryGateRejectsNumericStates(String input) {
        gate("country_gate", "C");
        interact(input);
        assertUnchanged("C");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "3", "-1", "TRUE", "ON"})
    void executiveGateRejectsInvalidStates(String input) {
        gate("exe_gate", "C");
        interact(input);
        assertUnchanged("C");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "C"})
    void occupiedGateCannotCloseWithNumericOrLegacyInput(String input) {
        gate("exe_gate", "O");
        when(tile.getEntities()).thenReturn(List.of(player));
        interact(input);
        assertUnchanged("O");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2", "O"})
    void gateRequiresRoomRightsWithNumericOrLegacyInput(String input) {
        gate("exe_gate", "C");
        when(room.hasRights(7)).thenReturn(false);
        interact(input);
        assertUnchanged("C");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2", "O"})
    void staffCanStillOpenGateWithoutRoomRights(String input) {
        gate("exe_gate", "C");
        when(room.hasRights(7)).thenReturn(false);
        when(player.hasFuse(Fuseright.ANY_ROOM_CONTROLLER)).thenReturn(true);
        interact(input);
        assertThat(item.getCustomData()).isEqualTo("O");
        verify(item).save();
    }

    @ParameterizedTest
    @CsvSource({"C,O,O", "O,C,C"})
    void ordinaryGateStillAcceptsLegacyStates(String before, String input, String after) {
        gate("country_gate", before);
        interact(input);
        assertThat(item.getCustomData()).isEqualTo(after);
        verify(item).save();
    }

    private void assertUnchanged(String state) {
        assertThat(item.getCustomData()).isEqualTo(state);
        verify(item, never()).save();
        verify(item, never()).updateStatus();
        verify(player.getRoomUser(), never()).setLastItemInteraction(item);
    }
}
