package pl.panszelescik.proxy_protocol_support.shared;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pl.panszelescik.proxy_protocol_support.shared.config.CIDRMatcher;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProxyProtocolChannelInitializerTest {

    private static final String PROXY_IP = "203.0.113.10";

    /** Stands in for the anonymous ChannelInitializer of Minecraft's ServerConnectionListener. */
    private static final ChannelHandler MINECRAFT = new ChannelInitializer<Channel>() {
        @Override
        protected void initChannel(Channel channel) {
            channel.pipeline()
                    .addLast("timeout", new ChannelInboundHandlerAdapter())
                    .addLast("packet_handler", new ChannelInboundHandlerAdapter());
        }
    };

    /** EmbeddedChannel has no IP address of its own. */
    private static class RemoteChannel extends EmbeddedChannel {

        RemoteChannel() {
            super(new ProxyProtocolChannelInitializer(MINECRAFT));
        }

        @Override
        public SocketAddress remoteAddress() {
            return new InetSocketAddress(PROXY_IP, 12345);
        }
    }

    @BeforeEach
    void setUp() {
        ProxyProtocolSupport.debugLogger = msg -> {};
        ProxyProtocolSupport.warnLogger = msg -> {};
        ProxyProtocolSupport.enableProxyProtocol = true;
    }

    @AfterEach
    void tearDown() {
        ProxyProtocolSupport.enableProxyProtocol = false;
        allow(false, false);
    }

    private static void allow(boolean proxy, boolean direct) {
        ProxyProtocolSupport.proxyServerIPs = matchers(proxy);
        ProxyProtocolSupport.directAccessIPs = matchers(direct);
    }

    private static Collection<CIDRMatcher> matchers(boolean allowed) {
        return allowed ? Collections.singleton(new CIDRMatcher(PROXY_IP)) : Collections.emptySet();
    }

    /** Connects and checks the handlers, without the one Netty adds to the end of every pipeline. */
    private static void assertPipeline(boolean open, String... expected) {
        EmbeddedChannel channel = new RemoteChannel();
        assertEquals(open, channel.isOpen());
        if (open) {
            List<String> names = channel.pipeline().names();
            assertEquals(Arrays.asList(expected), names.subList(0, expected.length));
            assertEquals(expected.length + 1, names.size(), names.toString());
        }
        channel.finishAndReleaseAll();
    }

    @Test
    void proxyGetsDecoderBeforeMinecraftHandlers() {
        allow(true, false);
        assertPipeline(true, "timeout", "haproxy-decoder", "haproxy-handler", "packet_handler");
    }

    @Test
    void addressOnBothListsGetsDetector() {
        allow(true, true);
        assertPipeline(true, "timeout", "haproxy-detector", "packet_handler");
    }

    @Test
    void directConnectionKeepsMinecraftPipeline() {
        allow(false, true);
        assertPipeline(true, "timeout", "packet_handler");
    }

    @Test
    void disabledModKeepsMinecraftPipeline() {
        ProxyProtocolSupport.enableProxyProtocol = false;
        assertPipeline(true, "timeout", "packet_handler");
    }

    @Test
    void unlistedAddressIsClosed() {
        allow(false, false);
        assertPipeline(false);
    }
}
