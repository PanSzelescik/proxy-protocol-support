package pl.panszelescik.proxy_protocol_support.shared;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.haproxy.HAProxyCommand;
import io.netty.handler.codec.haproxy.HAProxyMessage;
import io.netty.handler.codec.haproxy.HAProxyTLV;
import io.netty.util.ReferenceCountUtil;
import io.netty.util.ReferenceCounted;
import net.minecraft.network.Connection;
import pl.panszelescik.proxy_protocol_support.shared.mixin.ProxyProtocolAddressSetter;
import java.net.InetSocketAddress;

/**
 * Reads a decoded HAProxyMessage to set the player's real IP address.
 * This handler is only added to the pipeline for connections from trusted proxies.
 *
 * @author PanSzelescik
 * @see io.netty.handler.codec.haproxy.HAProxyMessage
 */
public class ProxyProtocolHandler extends ChannelInboundHandlerAdapter {

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof HAProxyMessage) {
            final HAProxyMessage message = (HAProxyMessage) msg;
            try {
                // We only care about PROXY commands. Other commands are ignored.
                if (message.command() == HAProxyCommand.PROXY) {
                    final String realAddress = message.sourceAddress();
                    final int realPort = message.sourcePort();

                    // A valid PROXY header must contain a source address.
                    if (realAddress == null) {
                        ProxyProtocolSupport.warnLogger.accept("Received valid PROXY header from " + ctx.channel().remoteAddress() + " but source address was null. Closing connection.");
                        ctx.close();
                        return;
                    }

                    final InetSocketAddress playerAddress = new InetSocketAddress(realAddress, realPort);

                    // Get the Minecraft Connection object from the pipeline.
                    final Connection connection = (Connection) ctx.channel().pipeline().get("packet_handler");

                    // Use the mixin to set the player's real address.
                    ((ProxyProtocolAddressSetter) connection).setAddress(playerAddress);
                }
            } finally {
                // It is crucial to release the HAProxyMessage to prevent memory leaks.
                release(message);
            }
        } else {
            // Pass any other messages (like the initial Minecraft handshake) down the pipeline.
            super.channelRead(ctx, msg);
        }
    }

    /**
     * Minecraft 1.14-1.17.1 ships netty-all 4.1.25, whose HAProxyMessage is used instead of the bundled one.
     * It is not reference-counted yet, so calling {@code message.release()} throws NoSuchMethodError there,
     * and the buffers retained by its TLVs have to be released one by one. Newer versions release them with the message.
     */
    private static void release(Object message) {
        if (message instanceof ReferenceCounted) {
            ReferenceCountUtil.release(message);
        } else {
            for (HAProxyTLV tlv : ((HAProxyMessage) message).tlvs()) {
                ReferenceCountUtil.release(tlv);
            }
        }
    }
}
