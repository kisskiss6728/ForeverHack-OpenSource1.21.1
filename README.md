# ForeverHack — Open Source (1.21.1)

A Fabric utility mod for Minecraft 1.21.1. This is the open-source edition: the
private authentication backend, license gating, remote chat/IRC, cloud-config
sync and telemetry have all been removed, so the client runs fully standalone
with no account, server or network dependency.

## Requirements

- JDK 21
- Minecraft 1.21.1 with Fabric Loader 0.15.0+

## Build

```bash
./gradlew build
```

The remapped mod jar lands in `build/libs/`.

To launch a development client:

```bash
./gradlew runClient
```

## Project layout

```
src/main/java/dev/kissoo/     client core: modules, commands, GUI, render
src/main/java/hoprc/          event bus, mixins, asm accessors, utilities
src/main/resources/           assets, mixin config, access widener
lib/                          non-Maven local dependencies
```

## What was removed in this edition

This build intentionally drops every component that depended on the original
private backend:

- license / HWID verification and all integrity guards
- account login, registration and session storage
- IRC chat, remote player tracking and admin commands
- cloud config download / upload
- AI command, telemetry and update checks

Commands and modules that only existed to talk to that backend are gone.
Everything remaining works offline.

## Dependencies

`lib/` holds jars that are not on Maven Central:

- IAS-Fabric (anti-cheat compatibility layer)
- baritone-api-fabric
- nether-pathfinder
- satin
- sodium-fabric

Skija, FFmpeg/JavaCV, Gson, JNA and JLayer are resolved from Maven.

## License

GPL-3.0. See [LICENSE](LICENSE).
