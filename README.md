<p align="center">
  <img src="src/main/resources/assets/transpo/icon.png" alt="Transpo icon: an obsidian portal holding a chest, a water bucket, a lightning bolt, and Steve" width="128" height="128">
</p>

# Transpo

Transpo is a Fabric mod for Minecraft 1.20.1 and newer. It is a universal remote transfer system: it moves **items, fluids, energy, players, and entities** over long distances and between dimensions.

> **Status:** early development. The item and fluid network controllers, transfer buses, fluid tanks, and fluid pumps work. The other controllers and the entity portal are designed but not yet implemented. See [Roadmap](#roadmap).

## Features

Planned, and in progress where noted:

- **Item Network Controller:** links a block to an item network and moves items in or out of it through buses.
- **Item Transfer Bus:** four tiers of pipe that connect inventories and controllers. Right-click one to set each side to pull, push, or off. The slowest tier on a route sets its speed, and longer routes take longer to arrive. Each bus has its own transfer order, which picks between the outputs its pull sides can reach. A bus attached to a network controller follows that network's access; otherwise its line is public, or private with a player list. Sneak while holding another tier and look at a bus to change that bus or its whole line, nearest first: scroll to choose, right-click to apply.
- **Filter Mesh:** lists items to allow or block. Right-click to edit it, and sneak and right-click a bus to attach it. It filters what that bus pulls and pushes, not what passes through it.
- **Fluid Network Controller** and **Fluid Transfer Bus:** the same model for fluids, measured in buckets (B). A bus tier moves as many buckets as the item bus of that tier moves items. Breaking a bus that holds fluid in transit places it as fluid blocks around the bus.
- **Fluid Tank:** four tiers (32 B, 512 B, 8,192 B, and 1,048,576 B) that hold one fluid each. Use a bucket on a tank to fill or empty it, and right-click with an empty hand to see its contents. A broken tank keeps its fluid.
- **Fluid Pump:** four tiers that take source blocks from the face they were placed toward. Tier 1 covers the 3 × 3 layer in front, and tiers 2 to 4 cover cubes 11, 33, and 129 blocks wide. Pumps push into neighbouring tanks, and a fluid bus placed next to one starts pulling from it. Right-click a pump with an empty hand to show its area, which is also shown while you look at a pump or hold one.
- **Energy Network Controller** (designed): the same model for energy, measured in E/t.
- **Universal Controller** (designed): one block with an item, fluid, and energy channel, each with its own network and mode, running at the same time.
- **Entity Portal** (designed): walk through one side and come out the other. Each destination has one exit and any number of entrances. Portals need energy per trip, and an allowed filter limits which players and entities may use them.
- **Transfer orders:** Round Robin, Fill First, Nearest First, and Random, set per channel. Left-click cycles forward and right-click cycles back.

The screen designs are kept as PNG mockups in [`src/main/resources/references/`](src/main/resources/references/).

## Requirements

- Minecraft 1.20.1 (Java Edition)
- [Fabric Loader](https://fabricmc.net/) 0.20.1 or newer
- [Fabric API](https://modrinth.com/mod/fabric-api) 0.92.12 or newer
- Java 17 or newer

Runtime dependencies:

- [owo-lib](https://modrinth.com/mod/owo-lib), for the controller UI
- [Team Reborn Energy](https://modrinth.com/mod/team-reborn-energy), for the energy API
- [Cloth Config](https://modrinth.com/mod/cloth-config)

Development-only dependencies (not bundled): Mod Menu, Tech Reborn, Reborn Core, and EMI. These are used by the dev run configurations and are declared as `modImplementation` in `build.gradle`.

## Building

Use the Gradle wrapper. Do not install Gradle separately.

```bash
./gradlew build
```

The jar is written to `build/libs/`.

To run the mod in a development environment:

```bash
./gradlew runClient   # dev client with the mod loaded
./gradlew runServer   # dedicated server with the mod loaded
./gradlew runDatagen  # data generation (TranspoDataGenerator)
```

Test both `runClient` and `runServer` for changes that touch networking, registries, or mixins. Singleplayer runs the server inside the client JVM, so it can hide dedicated-server bugs.

Dev run output goes to `run/` (logs in `run/logs/`, crash reports in `run/crash-reports/`).

## Setup

To open the project in an IDE, follow the [Fabric documentation](https://docs.fabricmc.net/develop/getting-started/creating-a-project#setting-up) for your IDE. IntelliJ run configurations for `Minecraft Client`, `Minecraft Server`, and `Data Generation` are in `.idea/runConfigurations/`.

## Project layout

Base package: `com.github.drewchase.fabric.transpo`

| Package       | Contents                                                 |
|---------------|----------------------------------------------------------|
| `block`       | Block classes, such as `NetworkControllerBlock`               |
| `bus`         | Bus graph, routing, and the transfer engine              |
| `menu`        | Server-side container menus                              |
| `client`      | Client entrypoint, screens, HUD, keybinds, and renderers |
| `registry`    | Block, item, and menu registration                       |
| `transfer`    | Transfer endpoints and handlers                          |
| `network`     | Packets                                                  |
| `persistence` | Saved network data                                       |
| `mixin`       | Mixins. Declared in `transpo.mixins.json`                |

Client-only code lives under `client/` and must not be reachable from the dedicated server.

Assets (textures, models, lang files, and owo-ui layouts) are under `src/main/resources/assets/transpo/`. Controller UIs are owo-ui layouts in `assets/transpo/owo_ui/`.

## Reference screens

Mockups of each controller at 1 image pixel per GUI pixel, so each image's top-left corner lines up with the panel texture in `assets/transpo/textures/gui/`. Where a tooltip or dialog extends past the panel, the image is wider and the area outside the panel is transparent:

- [`references/item_controller/`](src/main/resources/references/item_controller/)
- [`references/fluid_controller/`](src/main/resources/references/fluid_controller/)
- [`references/energy_controller/`](src/main/resources/references/energy_controller/)
- [`references/entity_portal/`](src/main/resources/references/entity_portal/)
- [`references/universal_controller/`](src/main/resources/references/universal_controller/)

Note that these files are under `src/main/resources`, so they are packed into the mod jar. Move them out before release if you do not want them shipped.

## Roadmap

- [x] Item Network Controller: linking, transfer, and transfer orders
- [x] Item Transfer Bus
- [x] Fluid Network Controller, Fluid Transfer Bus, tanks, and pumps
- [ ] Energy Network Controller
- [ ] Universal Controller
- [ ] Entity Portal, including energy cost and the allowed filter
- [ ] Server-side validation of every client action
- [ ] Persistence of networks and transfers across chunk unloads, logouts, and restarts

## Contributing

Transfers are server-authoritative. Every action a client requests must be checked on the server, including who may use a network and whether the portal has enough energy.

Before opening a pull request, run `./gradlew build` and launch both `runClient` and `runServer` if the change touches networking, registries, or mixins.

## License

Transpo is released under the [MIT License](LICENSE).
