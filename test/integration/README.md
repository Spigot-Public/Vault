# 1.8.8 integration probes

Use disposable, loopback-only servers and test accounts. The probes change balances, register test economies and exercise inactive services. Never install them on a real server. The test adapters and server binaries are excluded from the Vault build.

Compile with a JDK 8 toolchain, Bash, unzip, a complete 1.8.8 server JAR with v1_8_R3, the original Vault 1.7.3 plugin, Register 1.5 from the source tree, and the corresponding MassiveCore and Factions builds. These probes deliberately compile against the original Vault API.

```sh
bash build-probes.sh /path/server.jar /path/original-Vault.jar /path/lib/Register.jar /path/MassiveCore.jar /path/Factions.jar
```

Each suite needs its own new directory, local storage and new world. Accept the server EULA if applicable. For simulated clients use server-ip=127.0.0.1, online-mode=false, max-players=48, network-compression-threshold=-1, and set Bukkit's connection-throttle to 0. For offline tests, opt out of shared metrics and disable network features in companion plugins. Start without a Vault data directory. For the optional local clients use Node with minecraft-protocol 1.68.0. Run `node client.cjs PORT` for a single non-operator named VaultTester or `node batch.cjs PORT` for 32 simulated players. Wait for CONNECTED and enter `done` to disconnect. Run probe commands from the server console.

## Full plugin stack

Use Java 21 on WineSpigot or PaperSpigot 1.8.8 with Vault, VaultSmoke, LuckPerms 5.5.96 using local H2 storage, EssentialsX and EssentialsXChat 2.21.1, MassiveCore, Factions, MineagePouches, MineageNameTag, FAWE, WorldEdit, WorldGuard and CoreProtect. Set the Essentials starting-balance to 1000. Join with the single client.

```
lp user VaultTester permission set vaultsmoke.allow true
lp user VaultTester permission set vaultsmoke.disallow false
lp user VaultTester meta setprefix 200 [Tester]
lp user VaultTester meta setsuffix 200 [End]
vault-info
vaultsmoke fresh
```

Expect 54 checks and 12 LIMIT lines showing REJECT with the fixed adapter. Confirm /vault-info is denied from the client, then grant `lp user VaultTester permission settemp vault.admin true 3s` and immediately retry it. Check EssentialsX Economy, LuckPerms permission and LuckPerms chat. Stop normally and start again with the same data. Reconnect and use `vaultsmoke restart`. The balances progress from 1000 to 1010.25 to 1020.50. Repeat on a separate server starting with stock Vault and switching to the candidate for the restart. Stock Vault can throw exceptions in the LIMIT checks.

For the optional Register test, add RegisterTest.jar to a fresh copy before starting the same suite. This loader uses the original payment classes because the Register 1.5 entry point depends on removed Bukkit classes. The probe allows any initially selected provider and checks Vault explicitly. Look for 80 checks plus Register reconnected=true and two successful post-reset checks.

## Fallback and conversions

Use PaperSpigot 1.8.8 with Java 8, Vault, MineageNameTag and VaultBare only. Join with the single client and run `vaultbare bare`. Expect SuperPerms, no economy or chat, PARTIAL false, empty groups and no group lookup warning. Then run these commands once per case in order, allowing the conversion to finish before each post check.

```
vaultbare setup CASE
vault-convert QAFrom QATo
vaultbare post CASE
```

Cases are normal, repeat, subtract, skip, failcreate, deny, lie, offline and duplicate. For repeat omit the setup command. Check 25.75 in the new destination for normal, repeat and subtract. Existing accounts must stay unchanged. Expect CREATE_FAILED, WRITE_FAILED and CHECK_FAILED for failcreate, deny and lie respectively. Failed creation, offline and duplicate names must have no writes to either target. Finish with `vaultbare finish` and expect 26 checks.

For the batch test start fresh with the same plugins, use the 32-client script and run the following commands. Wait for the conversion summary before each verifybatch.

```
vaultbare batch cancel
vaultbare verifybatch cancel
vaultbare batch check
vaultbare verifybatch check
vaultbare finish
```

Expect no writes after unregistering the destination, overlapping requests declined and 32 correct writes across multiple MinecraftServer.currentTick values with at most 25 per tick.

## Provider lifecycle

Use a separate PaperSpigot instance with Vault, VaultCycle and LifecycleFixture only. The fixture implements the minimal legacy Essentials API using a disposable in-memory account. Use the single client and run `vaultcycle verify`. Then issue the following sequence twice with a short pause between commands.

```
vaultcycle disable
vaultcycle disabled
vaultcycle enable
vaultcycle verify
```

After the scheduler has run, expect no provider when disabled and one active provider with a successful balance round trip when enabled. This checks the Vault adapter lifecycle with a test double. For real EssentialsX, use a normal server restart.

## ShopGUIPlus

Use a fresh PaperSpigot test instance with the full stack, ShopGUIPlus 1.115.0, MineageBasics and MineageGive. From the shop probe directory, use JDK 21 to compile the lab plugin with the Java 17 API required by this ShopGUIPlus build.

```sh
javac --release 17 -proc:none -cp "original-Vault.jar:ShopGUIPlus-1.115.0.jar:Spigot.jar" ShopProbe.java
jar cf ShopProbe.jar ShopProbe.class plugin.yml
```

Add ShopProbe.jar to this isolated test instance. With VaultTester online, run `shopprobe` from the console on first start and after restart. Expect six passing checks per boot. This calls the active shop economy provider directly and tests a 5.25 deduction and refund. It does not click items in the inventory UI.

## Configuration-free startup and upgrades

From `quiet/`, compile a small test plugin with JDK 8.

```sh
javac -proc:none -cp /path/server.jar VaultQuiet.java
jar cf VaultQuiet.jar plugin.yml VaultQuiet.class
```

Use the isolated loopback server. Run `vaultquiet` from the console after startup settles and again after a player joins. Expect `update=false admin=true folder=false tasks=0 join=0` on a fresh server. Confirm no Vault directory exists after stopping and restarting.

For the upgrade case use a disposable `plugins/Vault/` directory with the previous config and an unrelated test file. Use `update-check: true` to verify the old opt-in is ignored. Repeat with invalid YAML. The probe should report `folder=true` and the same remaining values. Check both files retain their contents and timestamps. A disabled update checker must not prevent the two Vault commands or service registration.
