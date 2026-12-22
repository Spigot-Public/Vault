# Vault 1.7.4 without update checks

This report covers the earlier build. See [the bundled expansion report](EXPANSION-TESTS.md) for the current build and file digests.

This revision keeps the Vault name, version 1.7.4, VaultAPI 1.7, authors and command permissions. Use the SHA-256 digest below to distinguish this release from earlier builds that report the same version.

`29806cce9c10e4d2923ffba5bd60546378a76c32ecf40637a9315a1b67d827de`

## Changes in this revision

- Removed the release feed request, parsing code, periodic check, player join notifications and registration of the old update permission.
- Removed all reads and writes of Vault's config file. The updater was its only setting. Existing files are ignored and never deleted by the plugin.
- Preserved the signatures of two public Java methods for existing integrations. The legacy numeric query returns the supplied value without network activity. The old join callback is empty and has no Bukkit event subscription.
- Preserved provider registration, account conversion, the two admin commands and shared bStats integration. The separate bStats directory is independent of Vault's old config.

## Verification on the new JAR

| Check | Result |
| --- | --- |
| Standalone Java 8 | 517 passed, comprising 354 economy adapter, 45 permission and chat, 54 Register and 64 core checks. The core checks verify removal of the update checker. |
| Compatibility with the prior 1.7.4 test build | The seven VaultAPI classes are byte-identical. All 116 public class declarations and 1,701 public or protected members checked were retained. 27 additional plugin JARs in the test environment directly referenced six original Vault class names. All six remain available. |
| WineSpigot and PaperSpigot 1.8.8 | Fresh start, restart and upgrade from the previous 1.7.4 JAR passed. Each candidate launch passed 54 stack checks. No Vault directory appeared on fresh servers. |
| WineSpigot runtime probe | No update permission, update task or Vault player-join listener was present. The admin permission remained registered. The legacy numeric method returned its input. With a legacy config present, old files and timestamps were preserved. |
| PaperSpigot upgrade | An obsolete config containing invalid YAML and an unrelated file were preserved. There was no parse error. |
| Provider checks | EssentialsX and LuckPerms remained selected. Factions and MassiveCore transactions passed. The active ShopGUIPlus economy provider passed six balance and payment checks on each PaperSpigot stack boot. |
| Minimal PaperSpigot on Java 8 | 26 fallback and conversion checks and 11 batch checks passed. All 32 simulated accounts transferred successfully across three ticks. No Vault data directory appeared. |

All tests used isolated servers or test doubles. The existing EssentialsX warning about the WineSpigot server version remains. Use a full restart when changing JARs. There is no need to run `/vault-convert` for this upgrade. Untested third-party combinations and real production load remain outside these checks.

## Previously implemented fixes retained

| Area | Findings and changes |
| --- | --- |
| Essentials | Separated writes from the balance lookup that follows them. A failed read after a completed payment could trigger another payment. Missing-account creation now has a limited retry path. Checked EssentialsX maximum-balance failures return a failed response. |
| Economy adapters | Added checks for non-finite transaction amounts and out-of-range integer conversions. Corrected XPBank account creation, missing accounts, integer overflow and ownership lookups, GoldIsMoney2 bank funds checks, Dosh and DigiCoin handling, and several provider startup paths. |
| Account conversion | The original command could write after account creation failed, use a disabled provider, select an ambiguous name or print completion after a refused payment. It now checks providers, skips existing destination accounts, detects incompatible decimal precision before creation, accounts for the starting balance, checks each transaction and reads the final balance. A failed or uncertain conversion write is never automatically repeated. The summary separates converted, skipped, failed and unverified accounts. |
| Conversion timing | One conversion at a time. Process at most 25 entries per scheduled batch on the server thread, checking a two-millisecond target between accounts. Stop if a selected provider becomes unavailable. The initial Bukkit player enumeration and a single slow provider call can still take longer. |
| Permissions | SuperPerms and other affected lookups now use exact player names. A partial name could match another player. SuperPerms returns empty group information when no group system exists. Corrected group resets, return values and stale provider references in legacy integrations. |
| Chat | Corrected prefix and suffix writes, group metadata and listener handling on startup, disable and re-enable. |
| Provider discovery | Fixed class names for mChat, TotalPermissions chat, CommandsEX and Xperms. Disabled optional adapters are withdrawn after startup or a provider state change. Returning providers retain the original priorities. Vault only manages its own registrations. |
| Register | Repaired registration and reconnect after reset. Player account creation previously targeted a bank. Balance adjustments now use one delta transfer instead of withdrawing the entire balance and making a second deposit. Invalid arithmetic and failed bank reads are rejected. |
