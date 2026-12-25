# Everyday tasks for Transpo. A target is a Minecraft version and a loader, such as 1.20.1-fabric.

[windows]
set shell := ["powershell.exe", "-NoLogo", "-Command"]
[linux]
set shell := ["bash", "-c"]
[macos]
set shell := ["zsh", "-c"]
[unix]
gradle := "./gradlew"
[windows]
gradle := ".\\gradlew.bat"

default_target := "1.20.1-fabric"

[private]
default:
    @just --list --unsorted

[doc("List every target")]
[group("build")]
targets:
    {{ gradle }} -q targets

[doc("Build one target alone")]
[group("build")]
build target=default_target:
    {{ gradle }} :{{ target }}:build

[doc("Build the one jar for every loader and Minecraft version, into build/libs")]
[group("build")]
jar:
    {{ gradle }} flatJar

[doc("Delete all build output. Worlds in run/ stay")]
[group("build")]
clean:
    {{ gradle }} clean

[doc("Start a development client")]
[group("run")]
client target=default_target:
    {{ gradle }} :{{ target }}:runClient

[doc("Start a development client right in a world from run/saves")]
[group("run")]
world name target=default_target:
    {{ gradle }} :{{ target }}:runClient "-PquickPlayWorld={{ name }}"

[doc("Start a development server")]
[group("run")]
server target=default_target:
    {{ gradle }} :{{ target }}:runServer

[doc("Run the server checks for some targets, such as `just test 1.20.1-fabric 1.20.1-forge`")]
[group("test")]
test +targets=default_target:
    {{ gradle }} testAll "-Ptargets={{ replace(targets, " ", ",") }}" --continue

[doc("Run our blocks next to other mods, such as `just test-mods 1.20.1-fabric path/to/jars`")]
[group("test")]
test-mods target jars:
    {{ gradle }} ":{{ target }}:testWithMods" "-Pwith={{ jars }}"

[doc("Run the server checks for every target")]
[group("test")]
test-all:
    {{ gradle }} testAll --continue

[doc("Open every screen in real clients for some targets, and take pictures")]
[group("test")]
test-client +targets=default_target:
    {{ gradle }} testClients "-Ptargets={{ replace(targets, " ", ",") }}" --continue

[doc("Open every screen in real clients for every target, and take pictures")]
[group("test")]
test-client-all:
    {{ gradle }} testClients --continue

[doc("Show the source as another target sees it (switch back before you commit)")]
[group("source")]
switch target:
    {{ gradle }} "Set active project to {{ target }}"

[doc("Switch the source back to the target it is committed as")]
[group("source")]
reset:
    {{ gradle }} "Reset active project"

[doc("Release a version on CurseForge, Modrinth and GitHub, such as `just publish 0.2.0`")]
[group("release")]
publish version:
    node scripts/release.mjs start "{{ version }}"

[doc("Check whether a version can be released, and show its changelog. Changes nothing")]
[group("release")]
publish-check version:
    node scripts/release.mjs ready "{{ version }}"
