package pl.panszelescik.proxy_protocol_support.shared;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.haproxy.HAProxyMessage;
import io.netty.handler.codec.haproxy.HAProxyMessageDecoder;
import io.netty.handler.codec.haproxy.HAProxyTLV;
import io.netty.util.ReferenceCounted;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pl.panszelescik.proxy_protocol_support.shared.mixin.ProxyProtocolAddressSetter;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Also runs with the Netty of Minecraft 1.14-1.17.1, see testOldNetty in fabric/1.14-1.21.11/build.gradle.
 */
class ProxyProtocolHandlerTest {

    private static final byte[] SIGNATURE = {0x0D, 0x0A, 0x0D, 0x0A, 0x00, 0x0D, 0x0A, 0x51, 0x55, 0x49, 0x54, 0x0A};
    private static final byte[] IPV4_ADDRESSES = {(byte) 203, 0, 113, 7, 127, 0, 0, 1, 0x30, 0x39, 0x63, (byte) 0xDD};
    private static final byte[] AUTHORITY_TLV = {0x02, 0, 4, 'h', 'o', 's', 't'};
    // Contains a TLV of its own (the TLS version)
    private static final byte[] SSL_TLV = {0x20, 0, 12, 1, 0, 0, 0, 0, 0x21, 0, 4, 'v', '1', '.', '3'};
    private static final byte[] PAYLOAD = {0x10, 0x00, 0x01, 0x02};

    private static final InetSocketAddress PLAYER = new InetSocketAddress("203.0.113.7", 12345);

    @BeforeAll
    static void setUpLoggers() {
        ProxyProtocolSupport.debugLogger = msg -> {};
        ProxyProtocolSupport.warnLogger = msg -> {};
    }

    /** Stands in for the accessor mixin, which is not applied in unit tests. */
    private static class FakeConnection extends Connection implements ProxyProtocolAddressSetter {

        private SocketAddress playerAddress;

        FakeConnection() {
            super(PacketFlow.SERVERBOUND);
        }

        @Override
        public void setAddress(SocketAddress address) {
            this.playerAddress = address;
        }

        // Only used as a holder for the address, so none of Minecraft's networking runs
        @Override
        public void channelActive(ChannelHandlerContext ctx) {
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            ctx.fireChannelRead(msg);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.fireExceptionCaught(cause);
        }
    }

    /** Remembers the decoded TLVs, to check their buffers after the handler is done. */
    private static class TlvRecorder extends ChannelInboundHandlerAdapter {

        private final List<HAProxyTLV> tlvs = new ArrayList<>();

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (msg instanceof HAProxyMessage) {
                tlvs.addAll(((HAProxyMessage) msg).tlvs());
                tlvs.forEach(tlv -> assertTrue(tlv.refCnt() > 0));
            }
            ctx.fireChannelRead(msg);
        }
    }

    private static void writeV2Header(ByteBuf buf, byte[]... tlvs) {
        int length = IPV4_ADDRESSES.length;
        for (byte[] tlv : tlvs) {
            length += tlv.length;
        }
        // Version 2 + PROXY command, TCP over IPv4
        buf.writeBytes(SIGNATURE).writeByte(0x21).writeByte(0x11).writeShort(length).writeBytes(IPV4_ADDRESSES);
        for (byte[] tlv : tlvs) {
            buf.writeBytes(tlv);
        }
    }

    /** Sends the bytes in one packet and checks the address, the payload and that no buffer is left over. */
    private static void assertHandled(ByteBuf in, int expectedTlvs) {
        FakeConnection connection = new FakeConnection();
        TlvRecorder recorder = new TlvRecorder();
        EmbeddedChannel channel = new EmbeddedChannel();
        channel.pipeline()
                .addLast("haproxy-decoder", new HAProxyMessageDecoder())
                .addLast("recorder", recorder)
                .addLast("haproxy-handler", new ProxyProtocolHandler())
                .addLast("packet_handler", connection);

        // An extra reference, so that a double release cannot hide behind a buffer that is already freed
        in.retain();
        in.writeBytes(PAYLOAD);
        // Rethrows what the handler throws, such as NoSuchMethodError
        channel.writeInbound(in);

        assertEquals(PLAYER, connection.playerAddress);
        assertTrue(channel.isOpen());

        ByteBuf payload = channel.readInbound();
        byte[] bytes = new byte[payload.readableBytes()];
        payload.readBytes(bytes);
        assertArrayEquals(PAYLOAD, bytes);
        payload.release();
        assertNull(channel.readInbound());
        channel.finishAndReleaseAll();

        assertEquals(expectedTlvs, recorder.tlvs.size());
        assertEquals(1, in.refCnt(), "only the reference of the test should be left");
        in.release();
        recorder.tlvs.forEach(tlv -> assertEquals(0, tlv.refCnt()));
    }

    @Test
    void runsWithTheExpectedNetty() {
        boolean oldNetty = Boolean.getBoolean("proxy_protocol_support.oldNetty");
        assertEquals(!oldNetty, ReferenceCounted.class.isAssignableFrom(HAProxyMessage.class));
    }

    @Test
    void v1HeaderSetsAddress() {
        ByteBuf in = Unpooled.buffer();
        in.writeBytes("PROXY TCP4 203.0.113.7 127.0.0.1 12345 25565\r\n".getBytes(StandardCharsets.US_ASCII));
        assertHandled(in, 0);
    }

    @Test
    void v2HeaderSetsAddress() {
        ByteBuf in = Unpooled.buffer();
        writeV2Header(in);
        assertHandled(in, 0);
    }

    // Slices of pooled buffers count their own references, those of unpooled buffers share the count of the buffer
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void v2HeaderWithTlvsReleasesEveryBuffer(boolean pooled) {
        ByteBuf in = pooled ? PooledByteBufAllocator.DEFAULT.directBuffer(256) : Unpooled.buffer(256);
        writeV2Header(in, AUTHORITY_TLV, SSL_TLV);
        // The authority, the SSL TLV and the TLS version inside of it
        assertHandled(in, 3);
    }
}
