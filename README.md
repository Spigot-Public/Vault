# Vault

Vault 1.7.4 connects Minecraft plugins to a server's economy, permissions and chat providers. A shop can charge a player's EssentialsX balance, for example, while a chat plugin reads that player's LuckPerms prefix.

**[Download Vault.jar](https://github.com/Spigot-Public/Vault/releases/download/v1.7.4/Vault.jar)** · [Release notes](https://github.com/Spigot-Public/Vault/releases/tag/v1.7.4) · [Placeholders](#placeholders) · [Test results](EXPANSION-TESTS.md)

This release includes **Vault-Expansion 1.0.0**. If you use PlaceholderAPI, Vault installs the expansion automatically on startup. You can keep your existing `%vault_...%` placeholders.

## Compatibility

- Minecraft 1.8.8 on Spigot and compatible forks. The bundled expansion was tested on PaperSpigot 1.8.8.
- Java 8 bytecode. Your server and other plugins may require a newer Java runtime.
- VaultAPI 1.7. This is the Spigot-Public build of Vault 1.7.4, based on [MilkBowl's Vault 1.7.3](https://github.com/MilkBowl/Vault/tree/1.7.3).
- Economy, permissions and chat providers are installed separately. The tested setup used EssentialsX for balances and LuckPerms for permissions and chat metadata.

## Features

- Let plugins check balances, take payments and issue refunds through a common economy API.
- Check player permissions and read group, prefix and suffix information from compatible providers. Bukkit's SuperPerms supplies basic permission checks when no permissions plugin is available.
- Inspect the active and alternate providers for each service with `/vault-info`.
- Copy missing player accounts between two economies in batches. Vault skips existing destination accounts and verifies the resulting balances.
- Run without a Vault configuration folder, update checks or login notices.
- Install the bundled Vault expansion 1.0.0 automatically when PlaceholderAPI is present. PlaceholderAPI 2.11.5 and 2.12.3 were tested.

## Installation

1. Download [Vault.jar](https://github.com/Spigot-Public/Vault/releases/download/v1.7.4/Vault.jar) and stop the server. If you already run 1.7.4, replace the JAR to get the bundled expansion.
2. Place one copy of `Vault.jar` in `plugins/`. When upgrading, move the previous Vault JAR outside that directory.
3. Install the providers your plugins need. For placeholders, also install PlaceholderAPI. Start the server normally.
4. Run `/vault-info` and confirm the selected providers. For a server with a shop, check a small purchase and verify the balance with the economy plugin.

**An ordinary Vault upgrade needs no balance conversion.** Your economy plugin stores the balances. Use a full restart when replacing Vault.

Vault ignores existing Vault configuration files. If `plugins/Vault/` contains only the old updater's `config.yml`, you can remove it. Shared metrics settings remain in `plugins/bStats/`.

## Commands

| **Command** | **Description** |
| --- | --- |
| `/vault-info` | Show the Vault version and the selected and registered economy, permission and chat providers. |
| `/vault-convert <source> <destination>` | Copy missing player accounts from the source economy to the destination. Use the provider names shown by `/vault-info` with spaces removed. |

## Permissions

| **Permission** | **Description** | **Default** |
| --- | --- | --- |
| `vault.admin` | Use `/vault-info` and `/vault-convert`, including account migration. | Operator |

## Placeholders

When PlaceholderAPI is installed, Vault extracts its embedded `Vault-Expansion.jar` into `plugins/PlaceholderAPI/expansions/` on startup. No separate expansion download is needed. Keep only one copy of the expansion. Without PlaceholderAPI, Vault skips this step.

**Upgrading an existing expansion**

- Vault recognizes the [tested expansion 1.8.3](EXPANSION-TESTS.md#file-identification) by its file digest, even if the file was renamed. It moves recognized previous copies and duplicates to `plugins/PlaceholderAPI/expansion-backups/vault-*/` with a `.bak` suffix.
- Vault records the installed expansion's digest in `plugins/PlaceholderAPI/.vault-expansion.sha256` for future upgrades.
- If Vault detects an unfamiliar competing expansion, it preserves the files and logs a warning. Review the file named in the log before moving it outside the expansions directory and restarting.

**Checking placeholders**

Run `/papi parse me %vault_eco_balance%` in game with an economy provider enabled. For group and chat data, try `/papi parse me %vault_group%` and `/papi parse me %vault_prefix%`. An unresolved placeholder can indicate a missing provider. Check `/vault-info` and the startup log.

| Placeholder | Description |
| --- | --- |
| `%vault_eco_balance%` | Balance using the economy provider's precision with at least two decimal places available. Trailing zeroes are omitted. |
| `%vault_eco_balance_2dp%` | Balance rounded to at most two decimal places. Replace `2` with the desired precision from 0 to 340. |
| `%vault_eco_balance_fixed%` | Balance rounded to a whole number. |
| `%vault_eco_balance_commas%` | Rounded whole balance with the server locale's grouping separator. |
| `%vault_eco_balance_formatted%` | Shortened balance, such as `1.2k` for 1,234.75. |
| `%vault_prefix%`, `%vault_suffix%` | Player prefix or suffix from the chat provider. |
| `%vault_group%`, `%vault_rank%` | Primary group. |
| `%vault_group_capital%`, `%vault_rank_capital%` | Capitalized primary group. |
| `%vault_groups%`, `%vault_ranks%` | All groups in provider order. |
| `%vault_groups_capital%`, `%vault_ranks_capital%` | All groups with capitalized names. |
| `%vault_hasgroup_vip%` | Whether the player belongs to the group named `vip`. Replace `vip` with the group to check. |
| `%vault_inprimarygroup_vip%` | Whether `vip` is the player's primary group. |
| `%vault_groupprefix%`, `%vault_rankprefix%` | Primary group's prefix. |
| `%vault_groupsuffix%`, `%vault_ranksuffix%` | Primary group's suffix. |
| `%vault_groupprefix_1%`, `%vault_rankprefix_1%`, `%vault_groupsuffix_1%`, `%vault_ranksuffix_1%` | Start at the given group position and use the first available prefix or suffix. Positions start at 1. |

Edit `expansions.vault.formatting` in PlaceholderAPI's `config.yml` to change the labels for `thousands`, `millions`, `billions`, `trillions` and `quadrillions`. The defaults are `k`, `M`, `B`, `T` and `Q`. Run `/papi reload` to apply label changes.

## Moving balances between economies

Only use `/vault-convert` when changing economy providers. Back up both data stores, confirm they are separate and pause balance changes during the migration. The command copies player balances and leaves the source accounts in place.

Vault checks each transaction and reports converted, skipped, failed and unverified accounts. If a provider creates an account and then declines a payment, the new account can retain its starting balance. Review the UUID in the server log before retrying. A second run skips accounts that already exist.

## Building from source

Use Python 3.8 or newer, JDK 8 on your path, a full Spigot-compatible 1.8.8 server JAR and a PlaceholderAPI JAR for compilation. The offline build writes `target/Vault.jar` and a standalone copy of its embedded `target/Vault-Expansion.jar`. Only put `Vault.jar` in `plugins/`.

```sh
python3 build.py /path/to/Spigot.jar --placeholderapi /path/to/PlaceholderAPI-2.11.5.jar
```

The tests below use a matching Spigot API, the earlier Vault JAR, PlaceholderAPI and a reference copy of expansion 1.8.3. Only the installer test needs the 1.8.3 JAR.

```sh
sh test/run.sh /path/to/Spigot.jar /path/to/spigot-api-1.8.8.jar target/Vault.jar
python3 test/verify.py /path/to/original-Vault.jar target/Vault.jar
sh test/expansion/verify.sh /path/to/Spigot.jar /path/to/spigot-api-1.8.8.jar target/Vault.jar /path/to/PlaceholderAPI.jar target/Vault-Expansion.jar
sh test/installer/check.sh /path/to/Spigot.jar src/net/milkbowl/vault/BundledExpansion.java /path/to/Expansion-Vault-1.8.3.jar target/Vault-Expansion.jar
```

See the [integration test instructions](test/integration/README.md) for testing on disposable servers. The JARs in `lib/` and `build-support/` are build dependencies. Only the release JAR belongs in your server's plugin directory.

The build uses the original VaultAPI 1.7 and relocated bStats 1.5 classes from Vault 1.7.3-b131. [CraftConomy 3.3.1](https://dev.curseforge.com/projects/craftconomy/files/2442635) supplies the API needed to compile its adapter. Provider plugins are excluded from the release JAR. The original Maven and Ant files are retained for reference.

## License

Vault is distributed under the [GNU Lesser General Public License, version 3 or later](license.txt). See the [upstream documentation and credits](UPSTREAM.md) for the original project. Third-party dependencies retain their own licenses.

Plugin authors listed in [plugin.yml](plugin.yml) are cereal, Sleaker, mung3r and DebuffPvP. The expansion credits HelpChat and DebuffPvP.
