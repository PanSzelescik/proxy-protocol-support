package pl.panszelescik.proxy_protocol_support.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import pl.panszelescik.proxy_protocol_support.shared.ProxyProtocolSupport;
import pl.panszelescik.proxy_protocol_support.shared.config.Config;
import pl.panszelescik.proxy_protocol_support.shared.config.Configuration;

import java.io.IOException;

/**
 * NeoForge's main file
 *
 * @author PanSzelescik
 */
@Mod(ProxyProtocolSupport.MODID)
public class ProxyProtocolNeoForge {

    // The loader passes the current side. Not @Mod(dist = ...), which NeoForge older than 1.20.6 does not have,
    // nor FMLEnvironment, whose "dist" field was replaced by a method in 1.21.9.
    public ProxyProtocolNeoForge(Dist dist) {
        if (dist != Dist.DEDICATED_SERVER) {
            return;
        }

        try {
            final Config config = Configuration.loadConfig(FMLPaths.CONFIGDIR.get().toFile());
            ProxyProtocolSupport.initialize(config);
        } catch (IOException e) {
            ProxyProtocolSupport.errorLogger.accept("Error loading config file:");
            throw new RuntimeException(e);
        }
    }
}
