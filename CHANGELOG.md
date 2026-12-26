# Changelog

Write what changes under a `## Unreleased` heading at the top. `just publish <version>` gives that heading the version, and uses the
text below it on CurseForge, Modrinth, and GitHub.

## Unreleased

In multiplayer, the server and every player need this version. Your worlds keep everything.

### Added

- **Network Batteries join into one large battery**, like tanks do. Batteries that touch and have the same tier share one frame and one window that fills from the bottom up. Link one of them, and all are linked. A new battery takes over the network of the one you place it against, if you have access to it, even if it is of another tier or remembers another network.
- **Sneak and right-click an energy controller with batteries in your hand** to link the whole stack to its network. They are on it as soon as you place them. A Universal Controller works as well.
- The screen of a battery shows how much it stores, as a number, a bar, and a percentage. For joined batteries, that is all of them together.
- **Tanks and batteries change their tier in place**, like buses. Hold one of another tier, sneak, and look at a placed one. Scroll to choose that block or all joined ones, then right-click. They keep what they hold, their network, and their name, and you get the old ones back. A smaller tier only works if everything still fits.
- **Debug Block**, for testing networks in creative mode. It makes or deletes energy, items, and fluid, as much per tick as you set, and shows how much really went through. It works on blocks beside it, and buses, cables, and pipes can connect to it. It has no recipe, only operators and players in creative mode can set it, and nobody can break it in survival.

### Changed

- Joined batteries are a single node in the **Nodes** tab, with one name
- Batteries in your worlds join by themselves if they have the same network. Those on different networks, or without one, stay separate until you link them to the same one.
- To place a tank or battery against one of another tier, click a block beside it. Sneaking and clicking it now changes its tier.
- The top of the **Stored** graph in the statistics is what your batteries can hold, so you see at a glance how full they are.

### Fixed

- On Forge and NeoForge, a battery lost its energy and its network when a player placed it.
- On Forge and NeoForge, a bus or cable placed by a player did not belong to anybody, and cables did not set their sides next to generators and machines.
- An energy controller took all the power of a generator beside it, even if every battery was full and nothing needed power. That power was stuck in the controller, up to 4M E per side, and lost if you broke it. Controllers and cables now only take what has a place to go. What is still in a controller goes to your machines and batteries first.

## 0.2.2

In multiplayer, the server and every player need this version. Your worlds keep everything.

### Added

- The statistics of an energy network show **Input**, **Output**, and **Stored**. Input is everything that comes in, also what goes into batteries. Output is what leaves the network, also what comes out of batteries.
- **Batteries of one network charge those of another**, if an Output controller of the first leads to an Input controller of the second. Machines come first. If two networks lead into each other, their batteries exchange nothing.

### Changed

- The rate of an energy network counts what goes into its batteries. It shows input or output, whichever is higher.
- The bars of all graphs show how much moved in their time, not how much per tick. Moving 1B E at once shows as 1B E in every range. Older bars of energy networks only have output.
- If you break a block at a bus or cable, that side turns off and forgets its setting. Set it again if you place a new block there, also for shulker boxes that a machine breaks and places. A block that another one replaces directly keeps the setting.

### Fixed

- Buses and cables no longer look open where they meet a thinner one
- The texture of buses and cables was turned the wrong way on some sides

## 0.2.1

### Fixed

- If several lines filled the same slot of a machine or chest, one of them could get very little or stop. They now take turns. The same goes for several chests at one line, and for slow lines next to tier 4 and 5.
- Items and fluids that found no room when they arrived, and that their source does not take back, such as the output of a furnace, could pile up in the bus without limit. They now go first as soon as there is room again.

### Known problems

- A tier 1 line that fills the same slot as a much faster line still gets only a part of its speed, in rare cases almost nothing
- If a machine empties a slot completely each time, about as fast as your lines can fill it, two lines into that slot can bring less together than one alone did before. Usually that is a few percent, but in rare cases it can be more than half. Slots that hold a single item or bucket, and machines that take whole stacks several times per second, are affected most. One line for such a slot is best.

## 0.2.0

Settings for everything, a fifth tier, pipes and controllers that connect to other mods, and working tanks on new Minecraft versions.

In multiplayer, the server and every player need this version. Your worlds keep everything.

### Added

- **Tier 5** of the Item Transfer Bus, the Fluid Transfer Bus, and the Energy Cable, without any limit or hold time. Its core takes a tier 4 core, 4 Netherite Ingots, 2 Nether Stars, and 2 bottles of Dragon's Breath.
- **Settings** for what every tier moves and holds, hold times, portals, and limits, and switches for whole features. Open them from Mod Menu on Fabric, from the Config button on Forge and NeoForge, or with `/transpo config`. They are saved in `config/transpo.json5`, and a server's settings count for all its players.
- **Commands** to change and reload settings, to manage networks, portals, batteries, and statistics, and to find out why a bus moves nothing (`/transpo debug why`)
- **Pipes, cables, and hoppers of other mods connect** to Transpo's network controllers, buses, cables, tanks, pumps, Void Generators, and portal power modules. An Input controller takes what they bring, and an Output controller gives. A side of a bus receives by itself when they push into it, and gives when you set it to Push. Batteries still need a controller.
- The **Wrench** turns a pipe of another mod beside a controller on and off. In a private network, you turn it on once, so nobody else can tap your network.
- Energy networks show what their batteries hold next to their rate

### Changed

- Pipes of other mods that already touch a Transpo line, or a controller of a public network, will connect to it. Set the side of a bus to Off, or use the Wrench on the controller, if you don't want that.
- A Void Generator or pump right beside an Input controller fills its network, without a bus in between
- `/transpo networks create` needs the type before the name, such as `/transpo networks create item Storage`

### Fixed

- Fluid in tanks and pumps was invisible on Minecraft 1.21.11 and newer
- On Forge for Minecraft 1.20.6 and newer, buckets did not work on tanks and pumps, and the water ended up next to them
- Filling or emptying a tank by hand made no sound for the player on newer versions
- Energy was lost if a machine took less than it promised and the source did not take the rest back. It now waits in the cable.
- On Minecraft 1.21.5 and newer, changing the tier of a bus deleted what waited in it if no block was beside it anymore
- A long line into a machine could stay far too slow because another slot of that machine needed little
- Loading a bus with a command such as `/data merge` could duplicate what it carried
- Breaking a fluid bus that held a bucket or more did not drop the bus itself, and the fluid could delete buses, cables, and other thin blocks around it
- Moving a bus with `/clone … move` duplicated what it carried
- A server on Minecraft 1.21 or 1.21.1 could hang while it stopped

### Known problems

- If several lines fill the same slot of a machine or chest, one of them can get very little or stop, while the others keep delivering. Nothing is lost.
- Energy that still waits in a cable or controller is lost if you break it. A controller first gives it to the batteries of its network.
- On Forge for Minecraft 1.20.6 and newer, tanks and pumps can only be filled and emptied by hand with buckets, not with fluid containers of other mods

## 0.1.0

The first release. Transpo moves items, fluids, energy, players, and entities over long distances and between dimensions.

One jar runs on every supported loader:

- **Fabric:** Minecraft 1.18.2 to 26.4.1 (needs Fabric Loader 0.20.1 or newer and Fabric API)
- **Forge:** Minecraft 1.18.2 to 26.4.1, except 1.20.5 and 1.21.2
- **NeoForge:** Minecraft 1.20.2 to 26.4.1

In multiplayer, install it on the server and on every client.

### Added

#### Pipes and cables

- Item Transfer Buses, Fluid Transfer Buses, and Energy Cables in four tiers
- Pull, push, or off for every side that touches a storage block or machine
- Four transfer orders: Round Robin, Fill First, Nearest First, and Random
- Filter Meshes that allow or block items and fluids
- Changing the tier of one bus or a whole line in place
- Waterlogging, and pipes that flowing water and lava do not wash away
- Lines that keep working through unloaded chunks, as long as the source is loaded

#### Networks

- Item, Fluid, and Energy Network Controllers that link any two places, even across dimensions
- The Universal Controller, which handles all three at once
- Wireless Controllers to manage networks from anywhere
- Public networks, and private ones with a player list
- Names for every node, and graphs for the last 60 seconds, 5 minutes, 1 hour, and 24 hours

#### Entity portals

- Portals of any size up to 21 × 21, standing or lying flat
- N:1 mode, where many entrances share one exit that leads back to where you came from
- 1:1 mode, where you pick the portal to go to from a list
- Names and 16 colors, with each portal showing the color of the place it leads to
- Settings per portal for the wait, the cooldown, and who may travel
- Energy use of 800 E plus 1 E per block, up to 4,000 E per trip

#### Storage, power, and tools

- Fluid Tanks in four tiers that join into one large tank
- Fluid Pumps in four tiers that clear areas up to 129 blocks wide
- Network Batteries in four tiers that hold up to 1 billion E
- The Void Generator, which turns any item into 1 E
- The Wrench, which changes pipe sides and picks up Transpo blocks with their contents
- Survival recipes for everything, starting from vanilla items

#### Compatibility

- Works with items, fluids, and energy from other mods through the APIs of each loader
- 1 E is 1 FE on Forge and NeoForge
- On Fabric, energy from other mods needs a mod that includes Team Reborn Energy, such as Tech Reborn

### Known problems

- On Minecraft 1.21.1, a server can hang while it stops if chunks are still loading. This is a bug in Minecraft and also happens without Transpo.
- A little energy can be lost if a machine from another mod takes less than it promised and the source does not take the rest back.
