#!/bin/sh
# Compile test fixtures separately. Never copy these classes into either release JAR.
set -eu
if [ "$#" -lt 5 ] || [ "$#" -gt 6 ]; then
    echo "Usage: sh verify.sh Spigot.jar spigot-api.jar Vault.jar PlaceholderAPI.jar Vault-Expansion.jar [candidate|baseline]" >&2
    exit 2
fi
base=$(CDPATH= cd "$(dirname "$0")" && pwd)
cp="$2:$4:$1:$3:$5"
for p in "$1" "$2" "$3" "$4" "$5"; do test -s "$p" || { echo "Missing input: $p" >&2; exit 2; }; done
dest=$(mktemp -d)
trap 'rm -rf "$dest"' EXIT
javac -proc:none -encoding UTF-8 -d "$dest" -cp "$cp" "$base"/tests/*.java "$base"/tests/me/clip/placeholderapi/*.java
java -Duser.language=en -Duser.country=US -classpath "$dest:$cp" Contract "${6:-candidate}"
