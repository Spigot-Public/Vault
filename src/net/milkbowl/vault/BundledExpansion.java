package net.milkbowl.vault;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/** Runs at STARTUP before PlaceholderAPI's normal post-world expansion discovery. */
final class BundledExpansion {
    private static final String NAME = "Vault-Expansion.jar";
    private static final String MAIN = "net/milkbowl/vault/expansion/VaultExpansion.class";
    private static final String LEGACY_MAIN = "at/helpch/placeholderapi/expansion/vault/VaultExpansion.class";
    private static final String LEGACY_SHA256 = "33d630ede9a4c1cb2c0bd4ef1d382f95c7614c80de45a354d2a09e8f5669ca5e";
    private static final LinkOption NOFOLLOW = LinkOption.NOFOLLOW_LINKS;

    private BundledExpansion() {}

    static void install(JavaPlugin plugin) {
        try {
            Plugin papi = plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI");
            if (papi == null) return;
            try (InputStream resource = plugin.getResource("expansions/" + NAME)) {
                if (resource == null) throw new IOException("Missing embedded " + NAME);
                if (install(papi.getDataFolder().toPath(), resource, plugin.getLogger())) {
                    plugin.getLogger().info("Installed " + NAME + " for PlaceholderAPI.");
                    if (papi.isEnabled()) {
                        plugin.getLogger().info("PlaceholderAPI is already running. Use /papi reload to refresh expansions.");
                    }
                }
            }
        } catch (IOException | RuntimeException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not install the bundled Vault expansion. Vault will continue.", failure);
        }
    }

    static boolean install(Path data, InputStream resource, Logger logger) throws IOException {
        directory(data);
        Path folder = data.resolve("expansions");
        directory(folder);
        Path target = folder.resolve(NAME);
        Path receipt = data.resolve(".vault-expansion.sha256");
        String previous = readReceipt(receipt);
        Path staged = Files.createTempFile(folder, ".vault-", ".tmp");
        try {
            Files.copy(resource, staged, StandardCopyOption.REPLACE_EXISTING);
            try (ZipFile zip = new ZipFile(staged.toFile())) {
                if (zip.getEntry(MAIN) == null || zip.getEntry("plugin.yml") != null) {
                    throw new IOException("Invalid embedded " + NAME);
                }
            }
            String current = digest(staged);
            boolean installed = false;
            Map<Path, String> retire = new LinkedHashMap<>();
            // Check for conflicts before moving anything, including copies with changed filenames.
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
                for (Path file : entries) {
                    String name = file.getFileName().toString();
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (!lower.endsWith(".jar")) continue;
                    if (!Files.isRegularFile(file, NOFOLLOW)) {
                        if (Files.isSymbolicLink(file) || isVaultName(lower)) {
                            throw new IOException("Cannot safely inspect " + file);
                        }
                        continue;
                    }
                    if (!isVaultPackage(file)) {
                        if (isVaultName(lower)) throw conflict(file);
                        continue;
                    }
                    String found = digest(file);
                    if (current.equals(found) && NAME.equals(name)) {
                        installed = true;
                    } else if (current.equals(found) || LEGACY_SHA256.equals(found) || found.equals(previous)) {
                        retire.put(file, found);
                    } else {
                        throw conflict(file);
                    }
                }
            }
            boolean changed = !installed || !retire.isEmpty();
            if (changed) publish(data, retire, installed ? null : staged, target, logger);
            if (!current.equals(previous)) writeReceipt(receipt, previous, current);
            return changed;
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    private static boolean isVaultName(String name) {
        return name.matches("(?:expansion-vault|vault-expansion|vault)(?:[-_. ].*)?\\.jar");
    }

    private static boolean isVaultPackage(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            return zip.getEntry(MAIN) != null || zip.getEntry(LEGACY_MAIN) != null;
        } catch (ZipException invalid) {
            return false;
        }
    }

    private static IOException conflict(Path file) {
        return new IOException("Unrecognized Vault expansion " + file + ". Left existing files unchanged. "
                + "Move the competing file outside expansions before restarting to use the bundled version.");
    }

    private static void directory(Path path) throws IOException {
        try {
            Files.createDirectory(path);
        } catch (FileAlreadyExistsException exists) {
            if (!Files.isDirectory(path, NOFOLLOW)) throw new IOException("Expected a real directory at " + path);
        }
    }

    private static void publish(Path data, Map<Path, String> retire, Path staged,
                                Path target, Logger logger) throws IOException {
        Path backup = null;
        Map<Path, Path> moved = new LinkedHashMap<>();
        if (!retire.isEmpty()) {
            Path root = data.resolve("expansion-backups");
            directory(root);
            backup = Files.createTempDirectory(root, "vault-");
        }
        try {
            for (Map.Entry<Path, String> entry : retire.entrySet()) {
                Path old = entry.getKey();
                Path saved = backup.resolve(old.getFileName() + ".bak");
                if (!entry.getValue().equals(digest(old))) throw new IOException("Expansion changed during install: " + old);
                Files.move(old, saved);
                moved.put(saved, old);
            }
            // Every destination must be vacant. Do not replace a file that appeared during the scan.
            if (staged != null) Files.move(staged, target);
        } catch (IOException | RuntimeException failure) {
            for (Map.Entry<Path, Path> entry : moved.entrySet()) {
                try {
                    Files.move(entry.getKey(), entry.getValue());
                } catch (IOException | RuntimeException rollback) {
                    failure.addSuppressed(rollback);
                }
            }
            throw failure;
        }
        if (backup != null) logger.info("Backed up " + moved.size() + " previous Vault expansion(s) in " + backup);
    }

    private static String readReceipt(Path path) throws IOException {
        if (Files.notExists(path, NOFOLLOW)) return null;
        if (!Files.isRegularFile(path, NOFOLLOW) || Files.size(path) != 64) {
            throw new IOException("Unexpected Vault expansion receipt " + path);
        }
        String value = new String(Files.readAllBytes(path), StandardCharsets.US_ASCII);
        if (!value.matches("[a-f0-9]{64}")) throw new IOException("Invalid Vault expansion receipt " + path);
        return value;
    }

    private static void writeReceipt(Path path, String previous, String current) throws IOException {
        Path temp = Files.createTempFile(path.getParent(), ".vault-receipt-", ".tmp");
        try {
            Files.write(temp, current.getBytes(StandardCharsets.US_ASCII), StandardOpenOption.WRITE, NOFOLLOW);
            if (previous == null) {
                Files.move(temp, path);
            } else {
                if (!previous.equals(readReceipt(path))) throw new IOException("Receipt changed during install: " + path);
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static String digest(Path file) throws IOException {
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("SHA-256 unavailable", missing);
        }
        try (InputStream input = Files.newInputStream(file, NOFOLLOW)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) sha.update(buffer, 0, count);
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte b : sha.digest()) hex.append(Integer.toHexString((b & 0xff) | 0x100).substring(1));
        return hex.toString();
    }
}
