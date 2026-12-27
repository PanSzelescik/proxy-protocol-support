package pl.panszelescik.proxy_protocol_support.shared.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import pl.panszelescik.proxy_protocol_support.shared.ProxyProtocolSupport;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Loads and saves Config
 *
 * @author PanSzelescik
 * @see Config
 */
public class Configuration {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Config loadConfig(File configDir) throws IOException {
        final File file = new File(configDir, ProxyProtocolSupport.MODID + ".json");

        if (file.exists()) {
            return saveConfig(file, loadConfigFile(file));
        }

        return saveDefaultConfig(file);
    }

    private static Config loadConfigFile(File configFile) throws IOException {
        final String string = new String(Files.readAllBytes(configFile.toPath()), StandardCharsets.UTF_8);

        return GSON.fromJson(string, Config.class);
    }

    private static Config saveDefaultConfig(File configFile) throws IOException {
        return saveConfig(configFile, new Config());
    }

    private static Config saveConfig(File configFile, Config config) throws IOException {
        final String string = GSON.toJson(config);

        Files.write(configFile.toPath(), string.getBytes(StandardCharsets.UTF_8));

        return config;
    }
}
