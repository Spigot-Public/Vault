#!/bin/sh
# JDK 8 on PATH. Pass the full server jar, the matching API jar and the release jar.
set -eu
if [ "$#" -ne 3 ]; then
    echo "Usage: sh test/run.sh Spigot.jar spigot-api.jar Vault.jar"
    exit 1
fi
root=$(cd "$(dirname "$0")/.." && pwd)
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
cp="$3:$2:$1:$root/lib/*:$root/build-support/*"
for spec in core:net.milkbowl.vault.CoreRegression perms:ProviderRegression register:net.milkbowl.vault.RegisterRegression; do
    dir=${spec%%:*}
    mkdir -p "$temp/$dir"
    javac -encoding UTF-8 -proc:none -source 8 -target 8 -cp "$cp" -d "$temp/$dir" "$root/test/$dir/"*.java
    java -cp "$temp/$dir:$cp" "${spec#*:}"
done
sh "$root/test/economy/run.sh" "$1" "$3"
