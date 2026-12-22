# Vault 1.7.4 with Vault-Expansion 1.0.0

## Installation

Stop the server, replace the old Vault plugin with this build of `plugins/Vault.jar`, and start the server. Keep PlaceholderAPI installed if you use placeholders. The bundled expansion needs no separate download. To verify a balance in game, run `/vault-info` and then `/papi parse me %vault_eco_balance%` with an economy provider enabled.

The startup installer copies `Vault-Expansion.jar` from inside Vault into `plugins/PlaceholderAPI/expansions/`. It moves recognized 1.8.3 and duplicate copies into `plugins/PlaceholderAPI/expansion-backups/vault-*/` as backups. It identifies the tested 1.8.3 file by SHA-256 and records the managed copy's digest in `plugins/PlaceholderAPI/.vault-expansion.sha256`. If it detects an unfamiliar competing Vault expansion, it preserves the files and logs a warning. Review the conflict before moving any file. An installation failure leaves Vault's other services available.

## Changes

- Preserved the plugin name, VaultAPI 1.7, both admin commands and `vault.admin`. No Vault updater or new Vault settings folder is required.
- Implemented the existing `%vault_…%` placeholders in a separate expansion with the identifier `vault`, version `1.0.0` and credits to HelpChat and DebuffPvP.
- Fixed group lookups with a missing world, zero or invalid list positions, empty group names and incomplete provider data.
- Resolve the active provider for each request so late registration, replacements and disabled providers take effect. An unavailable provider can leave its placeholder unresolved without preventing other services from working.
- Check for an existing economy account before reading its balance. A missing account displays zero. Reject malformed precision requests before invoking the economy provider.
- Each thread uses its own number formats. The expansion bounds decimal precision, preserves custom abbreviations across reloads and suppresses repeated provider errors for 60 seconds after the first warning.

## Verification

| Check | Result |
| --- | --- |
| Public API comparison with the previous Vault 1.7.4 build | All 7 Vault API class files matched byte for byte. Retained 116 public class declarations and 1,701 public or protected members. |
| Existing plugin references | All 6 Vault class names referenced by 27 inspected plugin JARs remained present. This was a static comparison. |
| Vault regression tests on Java 8 | 517 passed across core, permissions, chat, Register and economy adapters. |
| Expansion behavior with simulated service providers | 219 checks passed on each combination of Java 8 and 21 with PlaceholderAPI 2.11.5 and 2.12.3. Each combination included 10,800 concurrent formatting calls. |
| File installation and migration | 93 assertions passed on each of Java 8 and Java 21. |
| PaperSpigot 1.8.8 | All 11 isolated scenarios passed across 19 starts and 18 PlaceholderAPI reloads. |
| Comparison with expansion 1.8.3 | Both PlaceholderAPI versions matched all 28 tested forms, two unknown tokens and a balance lookup after logout with EssentialsX 2.21.1 and LuckPerms 5.5.96 on Java 21. |
| Automatic migration | Three renamed copies of 1.8.3 were backed up byte for byte in the duplicate test. An unrelated expansion continued to work. Restart left installed file and receipt timestamps unchanged. |
| Without PlaceholderAPI | Vault answered its info command and created neither a Vault nor a PlaceholderAPI folder. |
| Scan | Reviewed all four original expansion classes. ClamAV 1.5.5 reported zero infected files across 150 files, including the supplied expansion, both output JARs and extracted contents. |

Runtime tests used an isolated PaperSpigot 1.8.8 server, synthetic accounts and a local protocol client. The tests did not exercise a production plugin stack or every provider. The isolated server blocked PlaceholderAPI 2.12.3's online hash list and optional cloud checks. The pre-existing PaperSpigot stackable bucket warning on Java 21 appeared in both builds. No Vault warnings, errors or plugin linkage failures appeared in these runs. A clean scan cannot guarantee the absence of all harmful code.

## File identification

Vault still reports 1.7.4. Use the following SHA-256 digests to distinguish these files.

| File | SHA-256 |
| --- | --- |
| Bundled Vault.jar | `f69224c25966af77163cd62a948312376c9ab1f9f4d6c8590213840dece590a9` |
| Vault-Expansion.jar | `9b022306f1f35cdc14d6848d5d2fe655ae634a4b349a5130840063feb6df35f5` |
| Reference expansion 1.8.3 | `33d630ede9a4c1cb2c0bd4ef1d382f95c7614c80de45a354d2a09e8f5669ca5e` |
| Earlier Vault 1.7.4 at commit `d44ce026` | `29806cce9c10e4d2923ffba5bd60546378a76c32ecf40637a9315a1b67d827de` |
