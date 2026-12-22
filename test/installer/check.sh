#!/bin/sh
set -eu
if [ "$#" -lt 3 ]; then
    echo 'Usage: sh check.sh Spigot.jar /path/to/BundledExpansion.java Expansion-Vault-1.8.3.jar [Vault-Expansion.jar]' >&2
    exit 2
fi
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
api=$1
source=$2
shift 2
javac -encoding UTF-8 -proc:none -source 8 -target 8 -classpath "$api" -d "$out" "$source" "$(dirname "$0")/InstallerChecks.java"
java -classpath "$out:$api" net.milkbowl.vault.InstallerChecks "$out" "$@"
