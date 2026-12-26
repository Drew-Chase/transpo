<p align="center">
  <img src="src/main/resources/assets/transpo/icon.png" alt="Transpo icon: an obsidian portal holding a chest, a water bucket, a lightning bolt, and Steve" width="128" height="128">
</p>

# Transpo

Transpo is a mod for Minecraft 1.18.2 to 26.4.1 on Fabric, Forge, and NeoForge that moves **items, fluids, energy, players, and entities** over long distances and between dimensions. Pipes and cables cover the short distances, networks cover the long ones, and portals carry you.

![A finished entity portal with an orange surface, with smaller portals behind it](docs/images/portal.jpg)

## Features

- **Pipes and cables** in five tiers for items, fluids, and energy. Every side can be set to pull, push, or off.
- **Networks** that link controllers anywhere in the world, in any dimension. They can be public, or private with a player list.
- **Tanks, pumps, and network batteries** in four tiers.
- **Entity portals** that you name, color, and point at each other.
- **Live statistics** for every network and every node on it, from the last 60 seconds to the last 24 hours.
- **One jar** for every supported loader and version.
- **Works with other mods** through the item, fluid, and energy APIs of each loader. Their pipes and cables connect to Transpo's too.
- **Settings for everything**, in the game, in a file, or by command.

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
| 5 | Unlimited | Unlimited | None | Unlimited |

B is buckets. The slowest tier on a route sets its speed. Energy arrives at once, whatever the distance.

Tier 5 moves everything there is in a single tick. Its core is expensive: a tier 4 core, 4 Netherite Ingots, 2 Nether Stars, and 2 bottles of Dragon's Breath. One core turns 8 pipes or cables of tier 4 into tier 5.

- **Transfer order:** Round Robin, Fill First, Nearest First, or Random, set per bus and per controller.
- **Filter Mesh:** a list of items to allow or block. Right-click to edit it, then sneak and right-click an item or fluid bus to attach it. It filters what that bus pulls and pushes, not what passes through it.
- **Changing tiers in place:** hold a bus of another tier, sneak, and look at a placed bus. Scroll to choose that bus or the whole line, then right-click. Tanks and batteries work the same way, and keep what they hold.
- **Water:** pipes and cables can be waterlogged, and flowing water and lava do not wash them away.
- **Unloaded chunks:** a line may run through them. Only the source has to be loaded by a player or a chunk loader.
- **Nothing gets lost:** cargo that cannot be delivered goes back to where it came from, or waits in the bus. Only energy that waits in a cable or controller is lost if you break it. A controller first gives it to the batteries of its network.

### Pipes of other mods

Pipes, cables, and hoppers of other mods connect to network controllers, buses, cables, tanks, pumps, Void Generators, and portal power modules.

Transpo uses the shared interfaces of your loader for this, so it needs nothing special for each mod. A pipe that only talks to blocks of its own mod cannot connect.

- **Bringing something to a Transpo line** works by itself. The side they touch starts to receive.
- **Taking something out of a Transpo line** works on sides that you set to **Push**.
- **Off** disconnects a side. On a private line, its owner has to set the side by hand.
- **Controllers** need no bus in between. An **Input** controller takes what a pipe brings, and an **Output** controller gives. Between two controllers, only the pipes themselves limit the speed.
- **Private networks** connect a pipe only where a member right-clicks that side of the controller with the Wrench. Another click turns it off, which also works in public networks.
- **Batteries** connect to nothing but each other. Their network charges and drains them.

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
- **Statistics** shows what moved over 60 seconds, 5 minutes, 1 hour, or 24 hours. For energy you can switch between input, output, and what the batteries stored.

Energy networks show how much their batteries hold next to their rate. The rate is their input or output, whichever is higher, and counts what goes into batteries.

![Statistics tab with a graph of the last 60 seconds](docs/images/statistics.png)

## Storage and power

| Tier | Fluid Tank | Network Battery |
|---|---|---|
| 1 | 32 B | 1M E |
| 2 | 512 B | 16M E |
| 3 | 8,192 B | 128M E |
| 4 | 1,048,576 B | 1B E |

- **Fluid Tanks** of the same tier join into one large tank when they touch.
- **Network Batteries** store energy for the energy network you link them to. Those of the same tier that touch join into one large battery: you link it once, and its screen shows how full all of it is. A new battery joins the network of the one you place it against, and sneaking and right-clicking an energy controller links the batteries in your hand. They charge from what is left over and supply it when it runs short. They also charge the batteries of another network, if an Output controller of theirs leads to an Input controller of that one.
- The **Void Generator** destroys any item for 1 E each. It stops taking items when it is full.
- The **Debug Block** is for testing in creative mode. It makes or deletes energy, items, and fluid, as much per tick as you set. It has no recipe.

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
- Travelers wait 2 seconds inside, and have a 5 second cooldown afterward. Both can be changed per portal, up to 10 and 60 seconds.
- Each portal can allow players, entities, or both, and block single entity types.
- The Ender Dragon and the Wither cannot use portals. Data packs can change that list with the entity type tag `transpo:portal_blocked`.

## Wrench

- **Right-click** a pipe or cable to change that side.
- **Sneak and right-click** to pick up any Transpo block. Tanks, pumps, batteries, controllers, and portal parts keep their contents and settings.

## Settings

What each tier moves and holds, hold times, portal costs, limits, and whole features can be changed or switched off. All of it is in one place:

- **Fabric:** the settings button in [Mod Menu](https://modrinth.com/mod/modmenu)
- **Forge and NeoForge:** the Config button in the list of mods
- **Everywhere:** `/transpo config`, or the file `config/transpo.json5`, followed by `/transpo config reload`

Changes apply at once, to all worlds. On a server, its own settings count for everyone, and operators can change them from the same screen. Only a few settings of the display are your own. Smaller capacities never delete what is stored already.

## Commands

Everyone can look at the settings. Everything else needs operator rights.

| Command | What it does |
|---|---|
| `/transpo config` | Opens the settings |
| `/transpo config list`, `get`, `set`, `reset`, `reload` | Shows and changes settings, or reads the file again |
| `/transpo networks list`, `info` | Lists networks, by type or owner, and shows their nodes |
| `/transpo networks create`, `rename`, `owner`, `access`, `members`, `delete` | Manages any network |
| `/transpo portals list`, `info`, `tp`, `close` | Finds portals, takes you there, or closes one |
| `/transpo battery get`, `set` | Shows or changes what the batteries of a network hold |
| `/transpo history clear` | Clears the statistics of a network |
| `/transpo debug why` | Tells you why the bus you look at moves nothing |
| `/transpo debug stats`, `reroute` | Shows how busy the server is with transfers, or finds all routes again |

## Installation

You need:

- Minecraft Java Edition, any release from 1.18.2 to 26.4.1
- one of these loaders:

| Loader | Minecraft versions | Also needed |
|---|---|---|
| [Fabric](https://fabricmc.net/) 0.20.1 or newer | all | [Fabric API](https://modrinth.com/mod/fabric-api) for your version |
| [Forge](https://files.minecraftforge.net/) | all except 1.20.5 and 1.21.2, which Forge skipped | nothing |
| [NeoForge](https://neoforged.net/) | 1.20.2 and newer. On 1.20.1, use Forge | nothing |

It is the same jar for all of them. Put it in your `mods` folder. In multiplayer, both the server and every player need it, in the same version.

### Updating a world

Worlds from Minecraft 1.20.1 keep their networks, cargo, filters, and portals when you update the game. Back up the world first, because Minecraft cannot take it back to an older version.

### Energy and other mods

- **Forge and NeoForge:** 1 E is 1 FE.
- **Fabric:** Transpo uses Team Reborn Energy, which mods such as Tech Reborn bring along. Without any energy mod, Transpo's own cables and machines still work together.
- Other mods on Forge and NeoForge count energy in smaller numbers, so a tier 5 cable moves up to 2,147,483,647 E per tick into one of their machines.

### Known problems

- **Linux with Wayland, up to Minecraft 1.20.4:** if the game stops with `The platform does not support setting the window icon`, it could not reach X11. Check that Xwayland is running and that `/tmp/.X11-unix` is not empty. Logging out and back in usually brings it back.

## Building from source

```bash
./gradlew flatJar                    # the jar for everything, or: just jar
./gradlew :1.20.1-fabric:build       # only one target, or: just build 1.20.1-fabric
```

The jar is written to `build/libs/`, and that of a single target to `versions/<target>/build/libs/`. Any Java from 17 on can start Gradle. It then downloads JDK 25 for itself and the Java that each Minecraft version runs on, if they are missing.

A target is a Minecraft version and a loader, and there are 86 of them. The first build of the whole jar downloads and prepares Minecraft for each one, which needs more than 40 GB of disk space.

```bash
./gradlew :1.20.1-fabric:runClient   # game client with the mod, or: just client
./gradlew :1.20.1-fabric:runServer   # dedicated server with the mod, or: just server
```

Worlds, logs, and crash reports from these runs go to `run/`. For any version other than 1.20.1, use another folder, so that a newer Minecraft does not convert your worlds there:

```bash
./gradlew :26.4.1-neoforge:runClient -PrunDir=run/26.4.1
```

### Changing the version

`just publish` sets it for a release. To change it by hand, set `version` in [`gradle.properties`](gradle.properties). The jar name and the metadata for every loader follow it.

### Releases

Write what changes under `## Unreleased` at the top of [`CHANGELOG.md`](CHANGELOG.md), then:

```bash
just publish-check 0.2.0   # shows what would be released, and what is missing
just publish 0.2.0         # releases it
```

`just publish` gives the changelog heading and `gradle.properties` the version, commits both, and pushes `master` with the tag `v0.2.0`. GitHub then builds the jar, runs all tests on it, and uploads that same file to CurseForge, Modrinth, and GitHub releases. The section of the changelog goes to all three. Nothing is built for other pushes or for pull requests, so run the tests yourself before you publish. Versions below 1.0 are marked as beta there.

It needs [Node.js](https://nodejs.org/) and, on GitHub, the secrets `CURSEFORGE_TOKEN` and `MODRINTH_TOKEN`. The server tests start real Minecraft servers, so someone also has to agree to the [Minecraft EULA](https://aka.ms/MinecraftEULA) by setting the repository variable `MINECRAFT_EULA` to `true`.

If a release fails:

- **An upload or a download failed:** use "Re-run failed jobs" on GitHub. Sites that have the version already are not uploaded to again.
- **The code has to change, and nothing was uploaded yet:** delete the tag with `git push --delete origin v0.2.0` and `git tag -d v0.2.0`, fix it, and publish again.
- **It was uploaded somewhere:** fix it and publish the next version.

### Tests

```bash
just test 1.20.1-fabric 1.21.1-neoforge          # checks on a real dedicated server
just test-client 1.20.1-fabric 1.21.1-neoforge   # opens every screen in real clients and compares pictures
just test-all                                    # the server checks for all 86 targets
just test-client-all                             # the client checks for all 86 targets
```

To see how Transpo works with other mods, put their jars in a folder and run `just test-mods <target> <folder>`. It knows the pipes of Pipez, Oritech, Mekanism, and Tech Reborn.

The tests install real servers and clients in `.gradle/` and put the finished jar in them. For all targets, that takes about 35 GB more. Servers only start if you agree to the [Minecraft EULA](https://aka.ms/MinecraftEULA) with `eula=true` in `run/eula.txt` or `-Peula=true`.

## How one jar runs everywhere

[Stonecutter](https://stonecutter.kikugie.dev/) builds all targets from one source. The code is written for Fabric 1.20.1, and comments such as `//? if >=1.21` hold what other versions need. The build then moves the classes of each target to a package of their own, such as `fabric.v1_20_1`, keeps identical ones only once, and puts them all in one jar. At start, a small class for each loader picks the right ones.

## Project layout

The base package is `com.github.drewchase.fabric.transpo`. `src/main` is for all loaders, `src/fabric` for Fabric, and `src/forge` for Forge and NeoForge.

| Package | Contents |
|---|---|
| `block`, `item` | Blocks, block entities, and items |
| `bus` | Bus graph, routing, and the transfer engine |
| `portal` | Portal shapes, travel, and power |
| `transfer` | Networks, transfer types, modes, and orders |
| `persistence` | Everything saved with the world |
| `network` | Packets and their checks on the server |
| `config` | Settings and their file |
| `server` | Commands |
| `menu` | Server side of the screens |
| `client` | Screens and renderers, never loaded on a dedicated server |
| `recipe` | The upgrade recipe that keeps a block's contents |
| `registry` | Registration of blocks, items, and menus |
| `mixin` | Mixins, declared in `transpo.mixins.json` |
| `compat` | What changed between Minecraft versions |
| `platform`, `storage` | What differs between loaders |
| `common`, `fabric`, `forge`, `neoforge` | Where the mod starts and picks its build |

[`AGENTS.md`](AGENTS.md) describes how the systems work together. [`docs/ui_textures.md`](docs/ui_textures.md) covers the screen textures, and `blockbench/` holds the model sources.

## Contributing

Issues and pull requests are welcome on [GitHub](https://github.com/Drew-Chase/transpo/issues).

The server decides every transfer, so it must check everything a client asks for. Before you open a pull request, run `just test` and `just test-client` for a few targets of each loader that your change affects.

## License

[MIT](LICENSE)
