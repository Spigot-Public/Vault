# Vault

Vault connects Minecraft plugins to a server's economy, permissions and chat providers. A shop can charge a player's EssentialsX balance, for example, while a chat plugin reads that player's LuckPerms prefix.

[Download Vault.jar](https://github.com/Spigot-Public/Vault/releases/download/v1.7.4/Vault.jar) · [Release notes](https://github.com/Spigot-Public/Vault/releases/tag/v1.7.4) · [Test results](AUDIT.md)

## Supports

- Minecraft 1.8.8 on Spigot and compatible forks. Tested on PaperSpigot and WineSpigot.
- Java 8 bytecode. Your server and other plugins may require a newer Java runtime.
- VaultAPI 1.7. This is the Spigot-Public build of Vault 1.7.4, based on [MilkBowl's Vault 1.7.3](https://github.com/MilkBowl/Vault/tree/1.7.3).
- Economy, permissions and chat providers are installed separately. The tested setup used EssentialsX for balances and LuckPerms for permissions and chat metadata.

## Features

- Let plugins check balances, take payments and issue refunds through a common economy API.
- Check player permissions and read group, prefix and suffix information from compatible providers. Bukkit's SuperPerms supplies basic permission checks when no permissions plugin is available.
- Inspect the active and alternate providers for each service with `/vault-info`.
- Copy missing player accounts between two economies in batches. Vault skips existing destination accounts and verifies the resulting balances.
- Run without a Vault configuration folder, update checks or login notices.

## Installation

1. Download [Vault.jar](https://github.com/Spigot-Public/Vault/releases/download/v1.7.4/Vault.jar) and stop the server.
2. Place one copy of `Vault.jar` in `plugins/`. When upgrading, move the previous Vault JAR outside that directory.
3. Install the economy, permissions or chat provider your plugins need. Start the server normally.
4. Run `/vault-info` and confirm the selected providers. For a server with a shop, check a small purchase and verify the balance with the economy plugin.

**An ordinary Vault upgrade needs no balance conversion.** Your economy plugin stores the balances. Use a full restart when replacing Vault.

Vault leaves existing files alone. If `plugins/Vault/` contains only the old updater's `config.yml`, you can remove it. Shared metrics settings remain in `plugins/bStats/`.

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

Vault registers no PlaceholderAPI placeholders of its own. If a scoreboard or chat format uses Vault placeholders, install the corresponding expansion through PlaceholderAPI.

## Moving balances between economies

Only use `/vault-convert` when changing economy providers. Back up both data stores, confirm they are separate and pause balance changes during the migration. The command copies player balances and leaves the source accounts in place.

Vault checks each transaction and reports converted, skipped, failed and unverified accounts. If a provider creates an account and then declines a payment, the new account can retain its starting balance. Review the UUID in the server log before retrying. A second run skips accounts that already exist.

## Building from source

Use Python 3.8 or newer, JDK 8 on your path and a full Spigot-compatible 1.8.8 server JAR. The offline build writes `target/Vault.jar`.

```sh
python3 build.py /path/to/Spigot.jar
```

To run the standalone tests and compare the public API with an earlier Vault JAR, supply the matching Spigot API and reference Vault JAR.

```sh
sh test/run.sh /path/to/Spigot.jar /path/to/spigot-api-1.8.8.jar target/Vault.jar
python3 test/verify.py /path/to/original-Vault.jar target/Vault.jar
```

See the [integration test instructions](test/integration/README.md) for testing on disposable servers. The JARs in `lib/` and `build-support/` are build dependencies. Only the release JAR belongs in your server's plugin directory.

The build uses the original VaultAPI 1.7 and relocated bStats 1.5 classes from Vault 1.7.3-b131. [CraftConomy 3.3.1](https://dev.curseforge.com/projects/craftconomy/files/2442635) supplies the API needed to compile its adapter. Provider plugins are excluded from the release JAR. The original Maven and Ant files are retained for reference.

## License

Vault is distributed under the [GNU Lesser General Public License, version 3 or later](license.txt). See the [upstream documentation and credits](UPSTREAM.md) for the original project. Third-party dependencies retain their own licenses.

Plugin authors listed in [plugin.yml](plugin.yml) are cereal, Sleaker, mung3r and DebuffPvP.
