#!/usr/bin/env bash
# Compile lab-only probes with JDK 8. All dependencies are supplied by the tester.
set -eu
if [ "$#" -ne 5 ]; then
    echo 'Usage: bash build-probes.sh SERVER.jar STOCK-VAULT.jar REGISTER.jar MASSIVECORE.jar FACTIONS.jar' >&2
    exit 2
fi
for file in "$@"; do test -f "$file" || { echo "Missing $file" >&2; exit 1; }; done
here=$(cd "$(dirname "$0")" && pwd)
out=$(mktemp -d "$here/probes-XXXXXX")
mkdir -p "$out/minimal" "$out/stack" "$out/register"
javac -proc:none -encoding UTF-8 -d "$out/minimal" -cp "$1:$2" "$here/VaultBare.java"
cat > "$out/minimal/plugin.yml" <<'YAML'
name: VaultBare
main: VaultBare
version: 1.0.0
depend: [Vault]
commands:
  vaultbare: {}
YAML
javac -proc:none -encoding UTF-8 -d "$out/stack" -cp "$1:$2:$3:$4:$5" "$here/VaultSmoke.java" "$here/RegisterProbe.java"
cat > "$out/stack/plugin.yml" <<'YAML'
name: VaultSmoke
main: VaultSmoke
version: 1.0.0
depend: [Vault, MassiveCore]
softdepend: [Factions, LuckPerms, Essentials, MineagePouches]
commands:
  vaultsmoke: {}
YAML
javac -proc:none -encoding UTF-8 -d "$out/register" -cp "$1:$3" "$here/RegisterTest.java"
unzip -q "$3" 'com/nijikokun/register/payment/*' -d "$out/register"
printf 'name: Register\nmain: RegisterTest\nversion: 1.5-api-test\n' > "$out/register/plugin.yml"
jar cf "$out/VaultBare.jar" -C "$out/minimal" .
jar cf "$out/VaultSmoke.jar" -C "$out/stack" .
jar cf "$out/RegisterTest.jar" -C "$out/register" .
mkdir -p "$out/cycle" "$out/mock"
javac -proc:none -encoding UTF-8 -d "$out/cycle" -cp "$1:$2" "$here/VaultCycle.java"
cat > "$out/cycle/plugin.yml" <<'YAML'
name: VaultCycle
main: VaultCycle
version: 1.0.0
depend: [Vault, Essentials]
commands:
  vaultcycle: {}
YAML
javac -proc:none -encoding UTF-8 -d "$out/mock" -cp "$1" "$here"/fixture/*.java
printf 'name: Essentials\nmain: com.earth2me.essentials.Essentials\nversion: fixture\n' > "$out/mock/plugin.yml"
jar cf "$out/VaultCycle.jar" -C "$out/cycle" .
jar cf "$out/LifecycleFixture.jar" -C "$out/mock" .
echo "Disposable test plugins built in $out"
