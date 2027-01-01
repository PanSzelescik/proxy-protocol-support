package pl.panszelescik.proxy_protocol_support.shared.config;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;

/**
 * Adds TCPShield's servers to whitelisted IPs
 *
 * @author PanSzelescik
 */
public class TCPShieldIntegration {

    private static final URI IPV4 = URI.create("https://tcpshield.com/v4/");
    private static final URI IPV4_CF = URI.create("https://tcpshield.com/v4-cf/");
    private static final int TIMEOUT_MILLIS = 10_000;

    public static HashSet<CIDRMatcher> getWhitelistedIPs() throws IOException {
        final HashSet<CIDRMatcher> matchers = new HashSet<>();

        readFromUrl(matchers, IPV4);
        readFromUrl(matchers, IPV4_CF);

        return matchers;
    }

    // HttpURLConnection instead of HttpClient, because Minecraft 1.14-1.16 runs on Java 8
    private static void readFromUrl(HashSet<CIDRMatcher> matchers, URI uri) throws IOException {
        final HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);

        // TCPShield answers 403 to Java's default User-Agent
        connection.setRequestProperty("User-Agent", "proxy-protocol-support");

        try {
            final int statusCode = connection.getResponseCode();
            if (statusCode < 200 || statusCode >= 300) {
                throw new IOException("Failed to fetch " + uri + ": HTTP " + statusCode);
            }

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                reader.lines()
                        .map(String::trim)
                        .filter(l -> !l.isEmpty() && !l.startsWith("#") && !l.startsWith("127.0.0.1"))
                        .map(CIDRMatcher::new)
                        .forEach(matchers::add);
            }
        } finally {
            connection.disconnect();
        }
    }
}
