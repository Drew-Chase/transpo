<p align="center">
  <img src="src/main/resources/assets/transpo/icon.png" alt="Transpo icon: an obsidian portal holding a chest, a water bucket, a lightning bolt, and Steve" width="128" height="128">
</p>

# Transpo

Transpo is a Fabric mod for Minecraft 1.20.1 that moves **items, fluids, energy, players, and entities** over long distances and between dimensions. Pipes and cables cover the short distances, networks cover the long ones, and portals carry you.

![A finished entity portal with an orange surface, with smaller portals behind it](docs/images/portal.jpg)

## Features

- **Pipes and cables** in four tiers for items, fluids, and energy. Every side can be set to pull, push, or off.
- **Networks** that link controllers anywhere in the world, in any dimension. They can be public, or private with a player list.
- **Tanks, pumps, and network batteries**, also in four tiers.
- **Entity portals** that you name, color, and point at each other.
- **Live statistics** for every network and every node on it, from the last 60 seconds to the last 24 hours.
- **Works with other Fabric mods** through the Fabric Transfer API and Team Reborn Energy, the energy API Tech Reborn uses.

## Getting started

1. Craft a **Transfer Core** and an **Item Coupler**, then use them to make Item Transfer Buses. All recipes start from vanilla items.
2. Run the bus from one chest to another.
3. Right-click the bus beside each chest. Set the first chest to **Pull** and the second to **Push**.

To cover a long distance, use two **Item Network Controllers**:

1. Connect the first controller to the source with a bus, and set it to **Input**.
2. Connect the second one to the destination with a bus, and set it to **Output**.
3. Create a network in one controller, and link both controllers to it.

Fluids and energy work the same way with their own pipes and controllers.

## Pipes and cables

![Pipes and cables standing in flowing water](docs/images/pipes.jpg)

| Tier | Item Transfer Bus | Fluid Transfer Bus | Travel time per block (items, fluids) | Energy Cable |
|---|---|---|---|---|
| 1 | 2.5 items/s | 2.5 B/s | 1 s | 256 E/t |
| 2 | 20 items/s | 20 B/s | 0.5 s | 2,048 E/t |
| 3 | 320 items/s | 320 B/s | 0.25 s | 16,384 E/t |
| 4 | 81,920 items/s | 81,920 B/s | 0.05 s | 131,072 E/t |

B is buckets. The slowest tier on a route sets its speed. Energy arrives at once, whatever the distance.

- **Transfer order:** Round Robin, Fill First, Nearest First, or Random, set per bus and per controller.
- **Filter Mesh:** a list of items to allow or block. Right-click to edit it, then sneak and right-click an item or fluid bus to attach it. It filters what that bus pulls and pushes, not what passes through it.
- **Changing tiers in place:** hold a bus of another tier, sneak, and look at a placed bus. Scroll to choose that bus or the whole line, then right-click.
- **Water:** pipes and cables can be waterlogged, and flowing water and lava do not wash them away.
- **Unloaded chunks:** a line may run through them. Only the source has to be loaded by a player or a chunk loader.
- **Nothing gets lost:** cargo that cannot be delivered goes back to where it came from, or waits in the bus.

## Networks

| Block | Carries |
|---|---|
| Item Network Controller | Items |
| Fluid Network Controller | Fluids |
| Energy Network Controller | Energy |
| Universal Controller | All three at once, each with its own network, direction, and order |

An **Input** controller takes from the line beside it, and an **Output** controller feeds the line beside it.

**Wireless Controllers** are handheld versions of all four. They create, edit, and delete networks from anywhere, but they do not link blocks.

Every network screen has two more tabs:

- **Nodes** lists the controllers, batteries, and portals on the network. You can name each one. On a public network, other players do not see the coordinates.
- **Statistics** shows what moved, or how much energy was stored, over 60 seconds, 5 minutes, 1 hour, or 24 hours.

![Statistics tab with a graph of the last 60 seconds](docs/images/statistics.png)

## Storage and power

| Tier | Fluid Tank | Network Battery |
|---|---|---|
| 1 | 32 B | 1M E |
| 2 | 512 B | 16M E |
| 3 | 8,192 B | 128M E |
| 4 | 1,048,576 B | 1B E |

- **Fluid Tanks** of the same tier join into one large tank when they touch.
- **Network Batteries** store energy for the energy network you link them to. They charge from what is left over and supply it when it runs short.
- The **Void Generator** destroys any item for 1 E each. It stops taking items when it is full.

| Tier | Fluid Pump area | Speed | Holds |
|---|---|---|---|
| 1 | 3 × 3, one layer | 1 B/s | 4 B |
| 2 | 11 × 11 × 11 | 5 B/s | 16 B |
| 3 | 33 × 33 × 33 | 80 B/s | 64 B |
| 4 | 129 × 129 × 129 | 1,280 B/s | 1,024 B |

Pumps take source blocks from the side they face and use 100 E per bucket. Sneak to see their area.

## Entity portals

![Portal screen in 1:1 mode, leading to a portal named Iron Mine](docs/images/portal_screen.png)

**Building one**

1. Build a closed rectangle of Entity Portal Frames, corners included. It can stand up or lie flat.
2. Replace one frame block with an **Entity Portal Controller**.
3. Replace another with an **Entity Portal Power Module**, and connect a cable to it. An Energy Network Controller or Universal Controller also works if it is set to Output on an energy network that has batteries.
4. The portal opens by itself. If it does not, right-click the frame to see what is missing.

The opening can be from 1 × 2 to 21 × 21 blocks standing, or from 1 × 1 to 21 × 21 lying flat.

**Connecting it**

Right-click the frame and link the portal to a destination. The button at the top switches how it connects:

- **N:1:** any number of entrances lead to one exit. Walking into the exit takes you back to the entrance you last used.
- **1:1:** the portal leads to the one portal you pick from the list. The other end needs its own pick to lead back.

Each portal of a destination gets its own color (there are 16, and you can choose), and a portal shows the color of the place it leads to. Red can mean the mines, and green can mean home.

**Using it**

- A trip costs 800 E plus 1 E per block, up to 4,000 E. Another dimension always costs 4,000 E.
- Travelers wait 2 seconds inside, and have a 5 second cooldown afterward. Both can be changed per portal.
- Each portal can allow players, entities, or both, and block single entity types.
- The Ender Dragon and the Wither cannot use portals. Data packs can change that list with the entity type tag `transpo:portal_blocked`.

## Wrench

- **Right-click** a pipe or cable to change that side.
- **Sneak and right-click** to pick up any Transpo block. Tanks, pumps, batteries, controllers, and portal parts keep their contents and settings.

## Installation

You need:

- Minecraft 1.20.1 (Java Edition)
- [Fabric Loader](https://fabricmc.net/) 0.20.1 or newer
- [Fabric API](https://modrinth.com/mod/fabric-api) 0.92.12 or newer
- Java 17 or newer

Put the Transpo jar and Fabric API in your `mods` folder. In multiplayer, both the server and every player need them. owo-lib, Cloth Config, and Team Reborn Energy are included in the jar.

## Building from source

```bash
./gradlew build     # or: just build
```

The jar is written to `versions/1.20.1-fabric/build/libs/`. Run Gradle itself on JDK 25, as CI does. It compiles the mod for Java 17 and downloads that JDK if it is missing.

```bash
./gradlew :1.20.1-fabric:runClient   # game client with the mod, or: just client
./gradlew :1.20.1-fabric:runServer   # dedicated server with the mod, or: just server
```

Worlds, logs, and crash reports from these runs go to `run/`.

## Project layout

The base package is `com.github.drewchase.fabric.transpo`.

| Package | Contents |
|---|---|
| `block`, `item` | Blocks, block entities, and items |
| `bus` | Bus graph, routing, and the transfer engine |
| `portal` | Portal shapes, travel, and power |
| `transfer` | Networks, transfer types, modes, and orders |
| `persistence` | Everything saved with the world |
| `network` | Packets and their checks on the server |
| `menu` | Server side of the screens |
| `client` | Screens and renderers, never loaded on a dedicated server |
| `recipe` | The upgrade recipe that keeps a block's contents |
| `registry` | Registration of blocks, items, and menus |
| `mixin` | Mixins, declared in `transpo.mixins.json` |

[`AGENTS.md`](AGENTS.md) describes how the systems work together. [`docs/ui_textures.md`](docs/ui_textures.md) covers the screen textures, and `blockbench/` holds the model sources.

## Contributing

Issues and pull requests are welcome on [GitHub](https://github.com/Drew-Chase/transpo/issues).

The server decides every transfer, so it must check everything a client asks for. Before you open a pull request, run `./gradlew build` and the server checks (`just test`). If you changed packets, registration, or mixins, also start both `runClient` and `runServer`: singleplayer hides bugs that only a dedicated server shows.

## License

[MIT](LICENSE)
