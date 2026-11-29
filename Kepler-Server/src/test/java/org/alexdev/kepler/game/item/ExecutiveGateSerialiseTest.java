package org.alexdev.kepler.game.item;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.alexdev.kepler.game.inventory.Inventory;
import org.alexdev.kepler.game.item.base.ItemBehaviour;
import org.alexdev.kepler.messages.outgoing.rooms.ACTIVE_OBJECTS;
import org.alexdev.kepler.messages.outgoing.rooms.items.MOVE_FLOORITEM;
import org.alexdev.kepler.messages.outgoing.rooms.items.PLACE_FLOORITEM;
import org.alexdev.kepler.messages.outgoing.rooms.items.STUFFDATAUPDATE;
import org.alexdev.kepler.messages.types.MessageComposer;
import org.alexdev.kepler.server.netty.streams.NettyResponse;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ExecutiveGateSerialiseTest {
    private static Item gate(String sprite, String state) {
        Item item = new Item();
        item.setId(66);
        item.getDefinition().setSprite(sprite);
        item.getDefinition().addBehaviour(ItemBehaviour.GATE);
        item.setCustomData(state);
        return item;
    }

    private static String packet(MessageComposer message) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            message.compose(new NettyResponse(message.getHeader(), buffer));
            return buffer.toString(StandardCharsets.ISO_8859_1);
        } finally {
            buffer.release();
        }
    }

    @ParameterizedTest
    @CsvSource({"C,1", "O,2"})
    void executiveGateUsesNumericRoomStateWhenEnteringPlacingMovingAndUpdating(String stored, String wire) {
        Item item = gate("exe_gate", stored);
        assertRoomPackets(item, wire);
        assertThat(item.getCustomData()).isEqualTo(stored);
        assertThat(item.isGateOpen()).isEqualTo("O".equals(stored));
    }

    @ParameterizedTest
    @CsvSource({"C", "O"})
    void ordinaryGateKeepsLegacyStateInEveryRoomPacket(String state) {
        assertRoomPackets(gate("country_gate", state), state);
    }

    private static void assertRoomPackets(Item item, String state) {
        for (MessageComposer message : List.of(
                new ACTIVE_OBJECTS(List.of(item)), new PLACE_FLOORITEM(item),
                new MOVE_FLOORITEM(item))) {
            assertThat(packet(message)).as(message.getClass().getSimpleName())
                    .endsWith("H" + state + "\u0002"); // VL64 roller flag 0, followed by stuffdata.
        }
        assertThat(packet(new STUFFDATAUPDATE(item))).isEqualTo("AX66\u0002" + state + "\u0002");
    }

    @ParameterizedTest
    @CsvSource({"C", "O"})
    void executiveGateInventoryStillOmitsState(String state) {
        Item item = gate("exe_gate", state);
        ByteBuf buffer = Unpooled.buffer();
        try {
            Inventory.serialise(new NettyResponse((short) 140, buffer), item, 0);
            String separator = Character.toString((char) 30);
            assertThat(buffer.toString(StandardCharsets.ISO_8859_1))
                    .contains("exe_gate" + separator + "1" + separator + "1" + separator + separator)
                    .doesNotContain(separator + state + separator);
            assertThat(item.getCustomData()).isEqualTo(state);
        } finally {
            buffer.release();
        }
    }

    @ParameterizedTest
    @CsvSource({"C", "O"})
    void executiveSpriteWithoutGateBehaviourDoesNotUseGateTranslation(String state) {
        Item item = new Item();
        item.setId(66);
        item.getDefinition().setSprite("exe_gate");
        item.setCustomData(state);
        assertThat(item.getDefinition().getRoomCustomData(state)).isEqualTo(state);
        assertThat(item.getDefinition().getInteractionCustomData("1")).isEqualTo("1");
        assertThat(item.getDefinition().getInteractionCustomData("2")).isEqualTo("2");
        assertRoomPackets(item, state);
    }
}
