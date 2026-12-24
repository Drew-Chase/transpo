# Everyday tasks for Transpo. Run `just` to list them.
# A target is a Minecraft version and a loader, such as 1.20.1-fabric.

set windows-shell := ["powershell.exe", "-NoLogo", "-Command"]

gradle := if os_family() == "windows" { ".\\gradlew.bat" } else { "./gradlew" }
default_target := "1.20.1-fabric"

# List all tasks
default:
    @just --list

# List every target
targets:
    {{gradle}} -q targets

# Build one target
build target=default_target:
    {{gradle}} :{{target}}:build

# Build every target
build-all:
    {{gradle}} build

# Start a development client
client target=default_target:
    {{gradle}} :{{target}}:runClient

# Start a development client right in a world from run/saves
world name target=default_target:
    {{gradle}} :{{target}}:runClient "-PquickPlayWorld={{name}}"

# Start a development server
server target=default_target:
    {{gradle}} :{{target}}:runServer

# Run the server checks for some targets, such as `just test 1.20.1-fabric`
test +targets=default_target:
    {{gradle}} testAll "-Ptargets={{replace(targets, " ", ",")}}" --continue

# Run the server checks for every target
test-all:
    {{gradle}} testAll --continue

# Show the source as another target sees it (switch back before you commit)
switch target:
    {{gradle}} "Set active project to {{target}}"

# Switch the source back to the target it is committed as
reset:
    {{gradle}} "Reset active project"

# Delete all build output. Worlds in run/ stay
clean:
    {{gradle}} clean
