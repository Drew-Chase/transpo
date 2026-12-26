# Transpo

**Move items, fluids, energy, mobs, and yourself. Across the base, across the world, or into another dimension.**

Run a pipe between two chests, link your mine to your storage room without a pipe in between, or step through a portal and be home.

![A finished entity portal](https://raw.githubusercontent.com/Drew-Chase/transpo/master/docs/images/portal.jpg)

## Portals that show where they lead

Build a frame, give it power, and walk through. Portals stand up or lie flat, from a small door to a 21 × 21 gate.

- **Name your portals and pick one from a list.** One portal at home can lead to the mine, the nether base, or a friend's base.
- **See the destination at a glance.** Every portal has its own color, and shows the color of the place it leads to. Red means mines, green means home.
- **Or share one exit.** Any number of entrances can lead to the same place, and the exit takes you back to where you came from.
- **Decide who goes through:** players, entities, or both, with a block list for single types.
- **Pay with energy:** a trip costs 800 E plus 1 E per block, and never more than 4,000 E, even to another dimension.

![Picking a destination in the portal screen](https://raw.githubusercontent.com/Drew-Chase/transpo/master/docs/images/portal_screen.png)

## Pipes and cables

Five tiers for items, fluids, and energy. Click a pipe and set each side to pull, push, or off.

- **Tier 1:** 2.5 items/s, 2.5 buckets/s, or 256 E/t
- **Tier 2:** 20 items/s, 20 buckets/s, or 2,048 E/t
- **Tier 3:** 320 items/s, 320 buckets/s, or 16,384 E/t
- **Tier 4:** 81,920 items/s, 81,920 buckets/s, or 131,072 E/t
- **Tier 5:** unlimited, and everything arrives at once. It costs Nether Stars.

Upgrade a whole line in place, add filters, and choose how outputs are filled: in turns, one after another, nearest first, or at random. Pipes can be waterlogged, and flowing water won't wash them away.

![Pipes and cables in flowing water](https://raw.githubusercontent.com/Drew-Chase/transpo/master/docs/images/pipes.jpg)

## Networks without distance

Link controllers to a network, and whatever goes in at one comes out at another, even in another dimension.

- **Separate controllers** for items, fluids, and energy, or one **Universal Controller** for all three
- **Wireless Controllers** to manage your networks from anywhere
- **Public or private** networks, with a player list
- **Names and graphs** for every node, from the last 60 seconds to the last 24 hours

![Statistics of a network](https://raw.githubusercontent.com/Drew-Chase/transpo/master/docs/images/statistics.png)

## And the rest

- **Fluid Tanks** that join into one large tank, up to 1,048,576 buckets per block
- **Fluid Pumps** that clear areas up to 129 blocks wide
- **Network Batteries** that hold up to 1 billion E each, and join into one large battery
- A **Void Generator** that turns any item into a little energy
- A **Wrench** that changes pipe sides and picks up blocks with their contents

Everything can be crafted in survival from vanilla items.

## Make it yours

Change what every tier moves and holds, hold times, portal costs, and limits, or switch off whole features. Open the settings from Mod Menu on Fabric, from the Config button on Forge and NeoForge, or with `/transpo config`. A server's settings count for everyone on it.

Commands let operators manage networks and portals, and `/transpo debug why` tells you why a pipe moves nothing.

## Quick start

1. Craft Item Transfer Buses and run them between two chests.
2. Right-click the bus at the first chest and set that side to **Pull**.
3. Right-click the bus at the second chest and set that side to **Push**.

**To build a portal:** make a closed rectangle of Entity Portal Frames, corners included. Replace one block with an Entity Portal Controller and another with an Entity Portal Power Module, then connect a cable to the module. If something is missing, right-click the frame and it tells you what.

## Requirements

One jar for every loader and version:

- **Fabric:** 1.18.2 to 26.4.1, with Fabric Loader 0.20.1 or newer and **Fabric API**
- **Forge:** 1.18.2 to 26.4.1, except 1.20.5 and 1.21.2, which Forge skipped
- **NeoForge:** 1.20.2 to 26.4.1. On 1.20.1, use Forge

In multiplayer, install the same version on the server and on every client.

## Compatibility

Transpo connects to chests, tanks, and machines from other mods through the APIs of your loader: the Fabric Transfer API and Team Reborn Energy on Fabric, and items, fluids, and FE on Forge and NeoForge (1 E is 1 FE). On Fabric, energy from other mods needs a mod that includes Team Reborn Energy, such as Tech Reborn.

Pipes and cables from other mods connect to Transpo's network controllers, pipes, cables, tanks, pumps, and machines. This works through the shared interfaces of your loader, so most mods need nothing special. Pipez, Oritech, Mekanism, and Tech Reborn are tested.

Worlds from Minecraft 1.20.1 keep their networks, cargo, filters, and portals when you update the game. Back up your world first, because Minecraft cannot take it back to an older version.

## Links

- [Source code](https://github.com/Drew-Chase/transpo)
- [Report a bug](https://github.com/Drew-Chase/transpo/issues)

Transpo is open source under the MIT License. You may use it in any modpack.
