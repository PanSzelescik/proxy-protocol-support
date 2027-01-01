# Proxy Protocol Support


Proxy Protocol Support is a [Fabric](https://fabricmc.net/), [Quilt](https://quiltmc.org/), [NeoForge](https://neoforged.net/) and [Forge](https://minecraftforge.net/) mod which adds support for [Proxy Protocol (HAProxy)](https://www.haproxy.com/blog/haproxy/proxy-protocol/ "Proxy Protocol (HAProxy)") for your Minecraft server. It allows to accept both proxied and direct connections simultaneously.

For example you can use [TCPShield](https://tcpshield.com/ "TCPShield") or other software ([Nginx](https://nginx.org/en/docs/stream/ngx_stream_proxy_module.html#proxy_protocol "Nginx"), [FRP](https://gofrp.org/)) to forward traffic, and hide your server's IP address. Without Proxy Protocol, your console will only show the proxy's IP address. By reading the Proxy Protocol packet, this mod makes showing the player's real IP address possible.

**This is a Server-Side only mod; it does nothing when installed on a client.**

Supported Minecraft versions:
-   **Fabric**: 1.14-1.21.11 (use the `fabric-1.14-1.21.11` file) and 26.1 or newer (use the `fabric` file)
-   **Quilt**: 1.14.4-1.21.11 and 26.1 or newer (use the same files as Fabric)
-   **NeoForge**: 1.20.2-1.21.11 and 26.1-26.4.1 (one `neoforge` file for all of them), and 1.20.1 (use the `forge-1.17.1-1.20.4` file)
-   **Forge**: 1.17.1-1.20.4 (use the `forge-1.17.1-1.20.4` file; needs at least Forge 37.0.59 on 1.17.1 and 38.0.6 on 1.18), and 1.20.6-1.21.11 and 26.1-26.4.1 (use the `forge` file)

---

## Secure Hybrid Mode

This mod allows your Minecraft server to simultaneously accept connections from a **trusted proxy** (using the PROXY protocol) and from **trusted direct-access IPs**. This is perfect for setups where you want to hide your server's IP behind a proxy, while still allowing admins or local players to connect directly.

The mod operates on a secure **"Default Deny"** principle. If an incoming connection's IP address is not explicitly whitelisted in one of the lists below, it will be **rejected**. This prevents unauthorized users from bypassing your proxy and connecting directly to your server's real IP address.

---

## Configuration

Configuration is handled in `config/proxy_protocol_support.json`.

### `enableProxyProtocol`
Set to `true` to enable the mod's functionality.
-   **Default**: `true`

### `proxyServerIPs`
A list of IP addresses that are your trusted proxy servers. Connections from these IPs **must** send a PROXY Protocol header.
-   **Default**: `["127.0.0.1"]`

### `directAccessIPs`
A list of IPs or CIDR ranges that are allowed to connect directly **without** a PROXY Protocol header. This is ideal for admins, local network players, and server-side tools.
-   **Default**: `["127.0.0.1", "192.168.0.0/16"]`

### `whitelistTCPShieldServers`
When `true`, the mod automatically fetches TCPShield's official proxy IPs and adds them to the trusted `proxyServerIPs` list.
-   **Default**: `false`

---

## Example Scenarios

#### Scenario 1: Server behind FRP on the same machine
You run `frpc` on the same machine as the Minecraft server. Players from the internet connect through the proxy. You want to connect directly from your gaming PC on the same LAN (`192.168.1.100`).

```toml
proxyServerIPs = ["127.0.0.1"]
directAccessIPs = ["127.0.0.1", "192.168.1.100"]
```

#### Scenario 2: Server protected by a remote proxy service
Your server is at home, and you use a VPS with the IP 203.0.113.10 as a proxy. You want your entire home network (192.168.0.0/24) to have direct access.

```toml
proxyServerIPs = ["203.0.113.10"]
directAccessIPs = ["127.0.0.1", "192.168.0.0/24"]
```

#### Scenario 3: Maximum Security (Proxy Only)
You only want to allow connections through your proxies and nothing else (not even from the local machine).
```toml
proxyServerIPs = ["1.2.3.4", "5.6.7.8"] # Your proxy IPs
directAccessIPs = [] # Leave empty
```

---

## Building from source

You only need a JDK to start Gradle (17 or newer); any other JDK a target needs is downloaded automatically if it is not installed.

```sh
./gradlew build                  # build and test everything
./gradlew :fabric:26.x:build     # one target
./gradlew :fabric:1.14-1.21.11:build
./gradlew :neoforge:build
./gradlew :forge:1.17.1-1.20.4:build
./gradlew :forge:1.20.6-26.x:build
./gradlew -p fabric build        # all targets of one loader
```

`./gradlew build` gathers all jars in `build/libs/`. Each target also keeps its own in `<target>/build/libs/`, for example `neoforge/build/libs/`. To start a development server, use `./gradlew :<target>:runServer`.

### Repository layout

| Path | Contents |
| --- | --- |
| `common/` | Code, mixins and tests shared by all loaders and versions. Must stay Java 8 compatible. |
| `fabric/` | Code and build shared by both Fabric targets (Fabric and Quilt) |
| `fabric/1.14-1.21.11/`, `fabric/26.x/` | What is specific to one Fabric target |
| `neoforge/` | NeoForge mod, one jar for all NeoForge versions. Compiled against the oldest Minecraft version the build plugin supports. |
| `forge/` | Build and resources shared by both Forge targets |
| `forge/1.17.1-1.20.4/` | Forge mod for versions that run on obfuscated (SRG) names, one jar for Forge 1.17.1-1.20.4 and NeoForge 1.20.1 |
| `forge/1.20.6-26.x/` | Forge mod for versions that run on the official names, one jar for Forge 1.20.6 and newer |
| `gradle/mod.gradle` | Build logic shared by all targets |
| `gradle.properties` | Mod version. Minecraft, loader and Java versions are in each target's own `gradle.properties`. |

`common/` is not built on its own: it uses Minecraft classes, so each target compiles it against its own Minecraft version.

To support a new NeoForge or Forge version, check that the existing jar runs on it, then raise `minecraft_version_range` in `neoforge/gradle.properties` or `forge/1.20.6-26.x/gradle.properties` if needed and update `publish.yml`.

---

Looking for Minecraft server? Visit [BedrockHost.pl](https://bedrockhost.pl/)