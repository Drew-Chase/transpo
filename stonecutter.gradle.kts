plugins {
	id("dev.kikugie.stonecutter")
	id("net.fabricmc.fabric-loom-remap") version "1.20.2" apply false
	id("net.neoforged.moddev.legacyforge") version "2.0.151" apply false
	id("net.neoforged.moddev") version "2.0.151" apply false
	id("net.neoforged.gradle.userdev") version "7.1.39" apply false
	id("net.minecraftforge.gradle") version "7.0.42" apply false
	id("net.minecraftforge.renamer") version "1.2.0" apply false
}

stonecutter active "1.20.1-fabric"

stonecutter parameters {
	val loader = current.project.substringAfterLast('-')
	constants.match(loader, "fabric", "forge", "neoforge")

	// What newer versions of Minecraft renamed. The code uses the names of 1.20.1.
	replacements.string(current.parsed < "1.20") {
		replace("net.minecraft.client.gui.GuiGraphics", "com.github.drewchase.fabric.transpo.compat.GuiGraphics")
		replace("player.serverLevel()", "player.getLevel()")
	}
	val travelers = "(player|entity|root|e|p|pig|sp\\[0\\]|inventory\\.player)"
	replacements.regex(current.parsed < "1.20") {
		replace("\\b$travelers\\.level\\(\\)" to "\$1.level", "\\b$travelers\\.level\\b(?!\\()" to "\$1.level()")
	}
	replacements.string(current.parsed < "1.19.3") {
		replace("net.minecraft.core.registries.BuiltInRegistries", "com.github.drewchase.fabric.transpo.compat.BuiltInRegistries")
		replace("net.minecraft.core.registries.Registries", "com.github.drewchase.fabric.transpo.compat.Registries")
		replace("org.joml.Matrix4f", "com.mojang.math.Matrix4f")
		replace("org.joml.Vector3f", "com.mojang.math.Vector3f")
		replace("com.mojang.math.Axis", "com.mojang.math.Vector3f")
		replace("Axis.YP.", "Vector3f.YP.")
	}
	replacements.string(current.parsed < "1.19") {
		replace("Component.translatable(", "com.github.drewchase.fabric.transpo.compat.Texts.translatable(")
		replace("Component.literal(", "com.github.drewchase.fabric.transpo.compat.Texts.literal(")
		replace("Component.empty()", "com.github.drewchase.fabric.transpo.compat.Texts.empty()")
		replace(".noLootTable()", ".noDrops()")
		replace("net.minecraft.util.RandomSource", "java.util.Random")
		replace("RandomSource random", "Random random")
		replace("RandomSource.create()", "new Random()")
	}

	replacements.regex(current.parsed >= "1.21.2") {
		replace("BuiltInRegistries\\.(ITEM|BLOCK|FLUID)\\.get\\(" to "BuiltInRegistries.\$1.getValue(", "BuiltInRegistries\\.(ITEM|BLOCK|FLUID)\\.getValue\\(" to "BuiltInRegistries.\$1.get(")
	}
	replacements.regex(current.parsed >= "1.21.5") {
		replace("\\b$travelers\\.moveTo\\(" to "\$1.snapTo(", "\\b$travelers\\.snapTo\\(" to "\$1.moveTo(")
	}
	// Reading NBT returns an Optional since 1.21.5. Only keys in quotes or in our constants, so other classes keep their getters.
	val key = "(\"[^\"]*\"(?: \\+ range\\.step)?|prefix \\+ \"[^\"]*\"|TAG|KEY|VERSION|i|name|type\\.id\\(\\)|data\\[i\\] >> TYPE_SHIFT & 0xFF)"
	val uuid = "net.minecraft.core.UUIDUtil.CODEC"
	fun getter(old: String, new: String, fallback: String) = replacements.regex(current.parsed >= "1.21.5") {
		val end = if (fallback.isEmpty()) "" else ", $fallback"
		replace("\\.$old\\($key\\)" to ".$new(\$1$end)", "\\.$new\\($key" + Regex.escape(end) + "\\)" to ".$old(\$1)")
	}
	getter("getString", "getStringOr", "\"\"")
	getter("getInt", "getIntOr", "0")
	getter("getBoolean", "getBooleanOr", "false")
	getter("getByte", "getByteOr", "(byte) 0")
	getter("getCompound", "getCompoundOrEmpty", "")
	getter("getUUID", "read", "$uuid).orElseThrow(")
	getter("hasUUID", "read", "$uuid).isPresent(")
	replacements.regex(current.parsed >= "1.21.5") {
		replace("\\.getLong\\((\"[^\"]*\"|prefix \\+ \"[^\"]*\")\\)" to ".getLongOr(\$1, 0)", "\\.getLongOr\\(([^,()]*), 0\\)" to ".getLong(\$1)")
		replace("\\.getIntArray\\((\"[^\"]*\")\\)" to ".getIntArray(\$1).orElseGet(() -> new int[0])", "\\.getIntArray\\((\"[^\"]*\")\\)\\.orElseGet\\(\\(\\) -> new int\\[0\\]\\)" to ".getIntArray(\$1)")
		replace("\\.getLongArray\\((\"[^\"]*\")\\)" to ".getLongArray(\$1).orElseGet(() -> new long[0])", "\\.getLongArray\\((\"[^\"]*\")\\)\\.orElseGet\\(\\(\\) -> new long\\[0\\]\\)" to ".getLongArray(\$1)")
		replace("\\.getList\\((\"[^\"]*\"), (Tag\\.\\w+|\\d+)\\)" to ".getListOrEmpty(\$1/*\$2*/)", "\\.getListOrEmpty\\((\"[^\"]*\")/\\*(Tag\\.\\w+|\\d+)\\*/\\)" to ".getList(\$1, \$2)")
		replace("\\.putUUID\\((\"[^\"]*\"), " to ".store(\$1, $uuid, ", "\\.store\\((\"[^\"]*\"), net\\.minecraft\\.core\\.UUIDUtil\\.CODEC, " to ".putUUID(\$1, ")
	}
	replacements.string(current.parsed >= "1.21.6") {
		replace("player.serverLevel()", "player.level(/*server*/)")
		replace("graphics.blit(RenderType::guiTextured,", "graphics.blit(RenderPipelines.GUI_TEXTURED,")
		replace("graphics.blitSprite(RenderType::guiTextured,", "graphics.blitSprite(RenderPipelines.GUI_TEXTURED,")
	}
	replacements.regex(current.parsed >= "1.21.6") {
		replace("\\bplayer(\\(\\))?\\.server\\b(?!\\()" to "player\$1.level().getServer()", "\\bplayer(\\(\\))?\\.level\\(\\)\\.getServer\\(\\)" to "player\$1.server")
	}
	replacements.string(current.parsed >= "1.21.9") {
		replace("ReceivingLevelScreen", "LevelLoadingScreen")
		replace("noCollission()", "noCollision()")
	}
	replacements.string(current.parsed >= "1.21.11") {
		replace("net.minecraft.Util", "net.minecraft.util.Util")
		replace("net.minecraft.client.renderer.RenderType;", "net.minecraft.client.renderer.rendertype.RenderType;")
		replace("RenderType.solid()", "net.minecraft.client.renderer.rendertype.RenderTypes.solidMovingBlock()")
		replace("net.minecraft.world.level.GameRules", "net.minecraft.world.level.gamerules.GameRules")
	}
	replacements.regex(current.parsed >= "1.21.11") {
		replace("(?<!atlas\\(\\))\\.location\\(\\)" to ".identifier()", "\\.identifier\\(\\)" to ".location()")
		replace("\\bResourceLocation\\b" to "Identifier", "\\bIdentifier\\b" to "ResourceLocation")
	}
	// Forge gives every event a bus of its own since 1.21.6.
	replacements.regex(loader == "forge" && current.parsed >= "1.21.6") {
		replace("\\b(on|cancel)\\(([\\w.]+)\\.class, event" to "\$1(\$2.BUS, event", "\\b(on|cancel)\\(([\\w.]+)\\.BUS, event" to "\$1(\$2.class, event")
		replace("\\bbus\\.addListener\\(\\(([\\w.]+) event\\)" to "\$1.getBus(bus).addListener((\$1 event)", "\\b[\\w.]+\\.getBus\\(bus\\)\\.addListener\\(\\(([\\w.]+) event\\)" to "bus.addListener((\$1 event)")
	}
	if (loader == "forge") replacements.string(current.parsed >= "1.21.6") {
		replace("net.minecraftforge.eventbus.api.IEventBus", "net.minecraftforge.eventbus.api.bus.BusGroup")
		replace("IEventBus bus", "BusGroup bus")
		replace(".getModEventBus()", ".getModBusGroup()")
	}
	replacements.string((loader == "forge" && current.parsed < "1.19.2") || loader == "neoforge") {
		replace("net.minecraftforge.common.capabilities.ForgeCapabilities", "com.github.drewchase.fabric.transpo.storage.ForgeCapabilities")
	}
	if (loader == "forge") {
		replacements.string(current.parsed < "1.19") {
			replace("net.minecraftforge.event.level.BlockEvent", "net.minecraftforge.event.world.BlockEvent")
			replace("net.minecraftforge.event.level.LevelEvent", "net.minecraftforge.event.world.WorldEvent")
			replace("LevelEvent.Load", "WorldEvent.Load")
			replace("LevelEvent.Unload", "WorldEvent.Unload")
			replace("event.getLevel()", "event.getWorld()")
			replace("EntityJoinLevelEvent", "EntityJoinWorldEvent")
			replace("NetworkHooks.openScreen", "NetworkHooks.openGui")
			replace("InputEvent.InteractionKeyMappingTriggered", "InputEvent.ClickInputEvent")
			replace("RegisterColorHandlersEvent", "ColorHandlerEvent")
			replace("InputEvent.MouseScrollingEvent", "InputEvent.MouseScrollEvent")
		}
	}

	// Names that only changed their package or spelling. Everything else is decided in the code itself.
	replacements.string(loader == "neoforge") {
		replace("net.minecraftforge.fml.", "net.neoforged.fml.")
		replace("net.minecraftforge.eventbus.", "net.neoforged.bus.")
		replace("net.minecraftforge.api.distmarker.", "net.neoforged.api.distmarker.")
		replace("net.minecraftforge.client.", "net.neoforged.neoforge.client.")
		replace("net.minecraftforge.common.util.", "net.neoforged.neoforge.common.util.")
		replace("net.minecraftforge.common.extensions.IForgeMenuType", "net.neoforged.neoforge.common.extensions.IMenuTypeExtension")
		replace("net.minecraftforge.common.MinecraftForge", "net.neoforged.neoforge.common.NeoForge")
		replace("net.minecraftforge.energy.", "net.neoforged.neoforge.energy.")
		replace("net.minecraftforge.event.", "net.neoforged.neoforge.event.")
		replace("net.minecraftforge.fluids.", "net.neoforged.neoforge.fluids.")
		replace("net.minecraftforge.items.", "net.neoforged.neoforge.items.")
		replace("net.minecraftforge.common.capabilities.", "net.neoforged.neoforge.common.capabilities.")
		replace("net.minecraftforge.network.", "net.neoforged.neoforge.network.")
		replace("net.minecraftforge.registries.", "net.neoforged.neoforge.registries.")
		replace("IForgeMenuType.create", "IMenuTypeExtension.create")
		replace("MinecraftForge.EVENT_BUS", "NeoForge.EVENT_BUS")
	}
}

/** The targets picked with -Ptargets=1.20.1-fabric,1.21.1-neoforge, or all of them. */
val picked = providers.gradleProperty("targets").orNull?.split(',')?.map { it.trim() }
val names = childProjects.keys.sorted()
picked?.filter { it !in names }?.let { require(it.isEmpty()) { "Unknown targets: $it. Run ./gradlew targets to list them." } }

tasks.register("targets") {
	group = "help"
	description = "Lists every loader and Minecraft version"
	val lines = names.joinToString("\n")
	doLast { println(lines) }
}

val tested = picked ?: names

/** One task that runs a kind of test for all these targets, and prints a table with the results. */
fun testAll(name: String, test: String, reportName: String, about: String) {
	// Without this, a target that fails to build would show the result of its last run.
	val clear = tasks.register<Delete>("${name}Clear") { delete(tested.map { "versions/$it/build/reports/$reportName.txt" }) }
	val tests = stonecutter.tasks.names(test) { metadata.project in tested }
	val summary = tasks.register<transpo.TestSummary>("${name}Summary") {
		reports = tested.associateWith { layout.projectDirectory.file("versions/$it/build/reports/$reportName.txt").asFile.path }
		mustRunAfter(tests)
	}
	tasks.register(name) {
		group = "verification"
		description = "$about. Use -Ptargets=1.20.1-fabric,... for some targets"
		dependsOn(clear, tests)
		finalizedBy(summary)
	}
}
testAll("testAll", "testServer", "server", "Runs the server checks")
testAll("testClients", "testClient", "client", "Opens every screen in real clients")
