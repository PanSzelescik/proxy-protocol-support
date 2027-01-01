# AGENTS.md

Server-side Minecraft mod that reads the PROXY protocol (HAProxy v1 and v2) header, so the server sees the player's real IP. One branch (`fabric`) builds five jars. See `README.md` for the configuration, supported versions and repository layout.

## Commands

```sh
./gradlew build                                # build and test every target, what CI runs
./gradlew :fabric:26.x:build                   # one target
./gradlew :fabric:1.14-1.21.11:testOldNetty    # shared tests with the Netty of Minecraft 1.14-1.17.1
./gradlew :neoforge:test --tests '*DetectorTest'
./gradlew :<target>:runServer                  # development server
```

Targets: `:fabric:26.x`, `:fabric:1.14-1.21.11`, `:neoforge`, `:forge:1.17.1-1.20.4`, `:forge:1.20.6-26.x`.

`common/` is not a Gradle project. Each target compiles its sources and runs its tests against its own Minecraft version, so after changing `common/`, run the full `./gradlew build`.

## How it works

1. `ProxyProtocolImplementation` (mixin) wraps Minecraft's channel initializer in `ProxyProtocolChannelInitializer`.
2. `ProxyProtocolChannelInitializer` runs the original initializer, then picks a path by the remote IP:
   - only in `proxyServerIPs`: adds `HAProxyMessageDecoder` and `ProxyProtocolHandler`; the header is required
   - only in `directAccessIPs`: leaves the pipeline alone
   - in both: adds `ProxyProtocolDetector`, which checks the first bytes for a header
   - in neither: closes the connection
3. `ProxyProtocolHandler` sets the player's address on Minecraft's `Connection` through `ProxyProtocolAddressSetter` (mixin).

Rejecting unlisted IPs is a security feature. Never trust a PROXY header from an address that is not in `proxyServerIPs`.

## Rules for `common/`

- **Java 8 only** in main code: no `var`, records, pattern matching, `List.of`, `Files.readString` or `HttpClient`. Tests may use up to Java 17.
- **No loader APIs.** Fabric, Forge and NeoForge code belongs in the entry point of each loader.
- **No mixins into Netty classes.** Forge and NeoForge do not transform them, so casting to such a mixin crashes there.
- **Only Minecraft names that exist in every supported version.** Each jar covers many versions but is compiled against one, so a successful build does not prove that it runs on the others.
- **Java compatibility level 17 at most** for jars that run on Mixin 0.8.5 (Forge up to 1.20.6). `java_version` in `gradle.properties` also sets the level in the mixin config.
- **Old Netty:** Minecraft 1.14-1.17.1 ships Netty 4.1.25, where `HAProxyMessage` is not reference counted. Do not call `message.release()` directly, see `release` in `ProxyProtocolHandler`.
- **Buffers:** release every `ByteBuf` and `HAProxyMessage` that is not passed on. In handlers that remove themselves, remove first and forward the data afterwards (#55).

## Versions

- The mod version is `mod_version` in the root `gradle.properties`.
- Minecraft, loader and Java versions are in each target's own `gradle.properties`.
- Dependabot updates `gradle/libs.versions.toml`, but not versions in `gradle.properties`. Keep versions that must stay old, such as `netty_haproxy_version` (4.1.97), in `gradle.properties`.
- When the supported Minecraft versions change, update the target's `gradle.properties`, `.github/workflows/publish.yml` and `README.md` together.

## Releasing

Publishing a GitHub release runs `publish.yml`, which uploads all five jars to Modrinth and CurseForge one after another. If a step fails, the earlier jars are already public: check both sites before running it again.
