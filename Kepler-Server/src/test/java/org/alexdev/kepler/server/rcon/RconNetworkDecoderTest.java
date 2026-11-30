package org.alexdev.kepler.server.rcon;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.alexdev.kepler.messages.outgoing.alert.ALERT;
import org.alexdev.kepler.server.netty.streams.NettyResponse;
import org.alexdev.kepler.server.rcon.codec.RconNetworkDecoder;
import org.alexdev.kepler.server.rcon.messages.RconHeader;
import org.alexdev.kepler.server.rcon.messages.RconMessage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class RconNetworkDecoderTest {
    @ParameterizedTest
    // Fixtures captured from the actual Laravel RconService::buildFrame, without a socket.
    @CsvFileSource(resources = "/rcon/cms-user-alerts.csv", delimiter = '|')
    void cmsUtf8AlertReachesLegacyGameWithoutMojibake(String text, String cmsFrameHex) {
        EmbeddedChannel channel = new EmbeddedChannel(new RconNetworkDecoder());
        ByteBuf frame = Unpooled.wrappedBuffer(HexFormat.of().parseHex(cmsFrameHex));
        ByteBuf gamePacket = Unpooled.buffer();

        try {
            // Exercise TCP fragmentation too: lengths describe UTF-8 bytes, not characters.
            assertThat(channel.writeInbound(frame.readRetainedSlice(7))).isFalse();
            assertThat(channel.writeInbound(frame)).isTrue();

            RconMessage message = channel.readInbound();
            assertThat(message.getHeader()).isEqualTo(RconHeader.USER_ALERT);
            assertThat(message.getValues().get("userId")).isEqualTo("42");
            assertThat(message.getValues().get("message")).isEqualTo(text);

            ALERT alert = new ALERT(RconConnectionHandler.cleanUserAlert(message.getValues().get("message")));
            alert.compose(new NettyResponse(alert.getHeader(), gamePacket));

            assertThat(gamePacket.readUnsignedShort()).isEqualTo(0x424b); // BK / ALERT 139
            byte[] legacyText = new byte[gamePacket.readableBytes() - 1];
            gamePacket.readBytes(legacyText);
            assertThat(legacyText).isEqualTo(text.getBytes(StandardCharsets.ISO_8859_1));
            assertThat(new String(legacyText, StandardCharsets.ISO_8859_1)).isEqualTo(text);
            assertThat((int) gamePacket.readUnsignedByte()).isEqualTo(2);
            assertThat((Object) channel.readInbound()).isNull();
        } finally {
            gamePacket.release();
            channel.finishAndReleaseAll();
        }
    }

}
