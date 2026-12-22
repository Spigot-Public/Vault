#!/bin/sh
# Run in a separate JVM with a JDK. Usage: sh test/economy/run.sh /path/to/Spigot.jar /path/to/Vault.jar
set -eu
server=$(cd "$(dirname "$1")" && pwd)/$(basename "$1")
vault=$(cd "$(dirname "$2")" && pwd)/$(basename "$2")
cd "$(dirname "$0")/../.."
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
mkdir -p "$temp/classes" "$temp/api"
# Unpack just the Bukkit API for this isolated test. Some server jars seal the package.
(cd "$temp/api" && jar xf "$server" org/bukkit)
cp="$vault:$server:lib/*:build-support/*"
find test/economy -name '*.java' > "$temp/sources"
javac -proc:none -source 8 -target 8 -cp "$cp" -d "$temp/classes" @"$temp/sources"
java -cp "$temp/classes:$temp/api:$cp" ProviderRegression
