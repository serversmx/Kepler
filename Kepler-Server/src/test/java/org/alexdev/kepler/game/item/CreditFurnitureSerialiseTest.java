package org.alexdev.kepler.game.item;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.alexdev.kepler.game.item.base.ItemBehaviour;
import org.alexdev.kepler.game.item.base.ItemDefinition;
import org.alexdev.kepler.messages.outgoing.rooms.ACTIVE_OBJECTS;
import org.alexdev.kepler.messages.outgoing.rooms.items.MOVE_FLOORITEM;
import org.alexdev.kepler.messages.outgoing.rooms.items.PLACE_FLOORITEM;
import org.alexdev.kepler.messages.outgoing.rooms.items.STUFFDATAUPDATE;
import org.alexdev.kepler.messages.types.MessageComposer;
import org.alexdev.kepler.server.netty.streams.NettyResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CreditFurnitureSerialiseTest {
    private static ItemDefinition definition(String sprite, boolean redeemable) {
        ItemDefinition definition = new ItemDefinition();
        definition.setSprite(sprite);
        if (redeemable) {
            definition.addBehaviour(ItemBehaviour.REDEEMABLE);
        }
        return definition;
    }

    @ParameterizedTest
    @CsvSource({"CF_1_coin_bronze,1", "CF_50_goldbar,50", "CF_600_goldbar,600", "CF_2147483647_coin,2147483647"})
    void purchaseAndRoomStateUseDefinitionFaceValue(String sprite, int value) {
        ItemDefinition definition = definition(sprite, true);
        assertThat(definition.getRedeemCreditValue()).isEqualTo(value);
        for (String oldData : new String[] {null, "", "0", "999999", "injected"}) {
            assertThat(definition.normaliseCustomData(oldData)).isEqualTo(Integer.toString(value));
            assertThat(definition.getRoomCustomData(oldData)).isEqualTo(Integer.toString(value));
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"CF_0_coin", "CF_-1_coin", "CF_01_coin", "CF_2147483648_coin", "CF_600_", "CF_600", "CF_bad_coin", "CFC_500_goldbar", "s_CF_600_goldbar", "CF_50_coin\n"})
    void invalidAndDecorativeSpritesNeverBecomeCreditFurniture(String sprite) {
        ItemDefinition definition = definition(sprite, true);
        assertThat(definition.getRedeemCreditValue()).isZero();
        assertThat(definition.normaliseCustomData("existing")).isEqualTo("existing");
        assertThat(definition.getRoomCustomData("existing")).isEqualTo("existing");
    }

    @Test
    void matchingSpriteStillRequiresRedeemableBehaviour() {
        ItemDefinition definition = definition("CF_600_goldbar", false);
        assertThat(definition.getRedeemCreditValue()).isZero();
        assertThat(definition.normaliseCustomData("")).isEmpty();
        assertThat(definition.getRoomCustomData("")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "999999"})
    void everyRoomPacketShowsCorrectValueForExistingBarsWithoutMutatingStoredData(String stored) {
        Item item = new Item();
        item.setId(66);
        item.getDefinition().setSprite("CF_600_goldbar");
        item.getDefinition().addBehaviour(ItemBehaviour.REDEEMABLE);
        item.setCustomData(stored);

        for (MessageComposer message : List.of(
                new ACTIVE_OBJECTS(List.of(item)), new PLACE_FLOORITEM(item), new MOVE_FLOORITEM(item))) {
            assertThat(packet(message)).as(message.getClass().getSimpleName()).endsWith("H600\u0002");
        }
        assertThat(packet(new STUFFDATAUPDATE(item))).isEqualTo("AX66\u0002600\u0002");
        assertThat(item.getCustomData()).isEqualTo(stored);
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
}
