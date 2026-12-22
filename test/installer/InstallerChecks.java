package net.milkbowl.vault;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class InstallerChecks {
    private static final Logger LOG = Logger.getAnonymousLogger();
    private static final String MAIN = "net/milkbowl/vault/expansion/VaultExpansion.class";
    private static final String NAME = "Vault-Expansion.jar";
    private static final String RECEIPT = ".vault-expansion.sha256";
    private static final String BACKUPS = "expansion-backups";
    private static final byte[] INVALID = { 0, 1, 2, 3, 4 };
    private static Path root;
    private static byte[] supplied, current, next;
    private static int passed;
    private final Path data, folder, target, receipt;

    private InstallerChecks(String label) throws IOException {
        data = Files.createDirectory(root.resolve(label)).resolve("PlaceholderAPI");
        folder = data.resolve("expansions");
        target = folder.resolve(NAME);
        receipt = data.resolve(RECEIPT);
    }

    private static void check(boolean ok, String note) {
        if (!ok) throw new AssertionError(note);
        passed++;
    }

    private static void exact(Path file, byte[] expected) throws IOException {
        check(Arrays.equals(expected, Files.readAllBytes(file)), file + " differs");
    }

    private static byte[] archive(int variant, String... entries) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(result)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(new byte[]{(byte) 0xca,(byte) 0xfe,(byte) 0xba,(byte) 0xbe, (byte)variant});
                zip.closeEntry();
            }
        }
        return result.toByteArray();
    }

    private boolean run(byte[] incoming) throws IOException {
        return BundledExpansion.install(data, new ByteArrayInputStream(incoming), LOG);
    }

    private void expectBlocked(byte[] incoming) {
        try {
            run(incoming);
            throw new AssertionError("Expected blocked install for " + data);
        } catch (IOException expected) {
            passed++;
        }
    }

    private List<Path> backups() throws IOException {
        try (Stream<Path> files = Files.walk(data.resolve(BACKUPS))) {
            return files.filter(Files::isRegularFile).collect(Collectors.toList());
        }
    }

    private void checkOnlyCurrent(byte[] expected) throws IOException {
        exact(target,expected);
        check(NAME.equals(target.toRealPath().getFileName().toString()), "canonical filename");
        try (Stream<Path> files = Files.list(folder)) {
            check(files.count()==1,"Only one active file");
        }
    }

    private static void clean() throws Exception {
        InstallerChecks t = new InstallerChecks("clean");
        check(t.run(current), "first boot");
        t.checkOnlyCurrent(current);
        check(!Files.exists(t.data.resolve(BACKUPS)), "no backup without migration");
        check(!Files.exists(t.data.resolveSibling("Vault")), "no plugin data folder");
        check(Files.size(t.receipt)==64, "receipt");
        FileTime stamp = FileTime.fromMillis(1300000000000L);
        Files.setLastModifiedTime(t.target, stamp);
        Files.setLastModifiedTime(t.receipt, stamp);
        check(!t.run(current), "unchanged");
        check(Files.getLastModifiedTime(t.target).equals(stamp), "stable target mtime");
        check(Files.getLastModifiedTime(t.receipt).equals(stamp), "stable receipt mtime");
        t.checkOnlyCurrent(current);
        check(t.run(next), "managed upgrade");
        t.checkOnlyCurrent(next);
        List<Path> backups = t.backups();
        check(backups.size()==1,"one backup");
        exact(backups.get(0), current);
        check(!t.run(next) && t.backups().size()==1, "stable upgrade");
        Files.delete(t.target);
        check(t.run(next), "restore removed managed expansion");
        t.checkOnlyCurrent(next);
        Files.delete(t.receipt);
        check(!t.run(next), "missing receipt only");
        check(Files.size(t.receipt)==64, "repair missing receipt");
    }

    private static void migrate() throws Exception {
        InstallerChecks t = new InstallerChecks("legacy");
        Files.createDirectories(t.folder);
        for (String path : new String[]{NAME,"Expansion-Vault.jar","Expansion-Vault-1.8.3.jar","old-copy.JAR"}) {
            Files.write(t.folder.resolve(path), supplied);
        }
        Files.write(t.folder.resolve("managed-copy.jar"), current);
        check(t.run(current), "legacy copies");
        t.checkOnlyCurrent(current);
        check(t.backups().size()==5, "all five backups");
        for (Path file : t.backups()) {
            check(file.toString().endsWith(".bak"), "backup suffix");
            exact(file,file.getFileName().toString().equals("managed-copy.jar.bak") ? current : supplied);
        }
        check(!t.run(current) && t.backups().size()==5,"idempotent migration");
        Files.write(t.folder.resolve("duplicate.jar"), supplied);
        check(t.run(current), "new duplicate added");
        t.checkOnlyCurrent(current);
        check(t.backups().size()==6, "archive only new duplicate");
        Files.delete(t.target);
        Files.write(t.folder.resolve("VAULT-EXPANSION.JAR"), current);
        check(t.run(current), "uppercase extension normalized");
        t.checkOnlyCurrent(current);
        Files.delete(t.target);
        Files.write(t.folder.resolve("vault-expansion.jar"), current);
        check(t.run(current), "lowercase filename normalized");
        t.checkOnlyCurrent(current);
    }

    private static void conflicts() throws Exception {
        InstallerChecks t = new InstallerChecks("conflicts");
        Files.createDirectories(t.folder);
        Path older = Files.write(t.folder.resolve("previous.jar"), supplied);
        Files.write(t.target, INVALID);
        t.expectBlocked(current);
        exact(t.target,INVALID);
        exact(older,supplied);
        check(!Files.exists(t.data.resolve(BACKUPS)),"no backup made before conflict checks");
        Files.delete(t.target);
        Path custom = Files.write(t.folder.resolve("Expansion-Vault.jar"),archive(5,"mine/Example.class"));
        t.expectBlocked(current);
        exact(older,supplied);
        Files.delete(custom);
        Path changed = Files.write(t.folder.resolve("renamed.jar"), next);
        t.expectBlocked(current);
        exact(changed,next);
        Files.delete(changed);
        Files.write(t.data.resolve(BACKUPS),INVALID);
        t.expectBlocked(current);
        exact(older,supplied);
        Files.delete(t.data.resolve(BACKUPS));
        Files.write(t.receipt,INVALID);
        t.expectBlocked(current);
        exact(t.receipt,INVALID);
        Files.delete(t.receipt);
        t.expectBlocked(INVALID);
        t.expectBlocked(archive(4,"plugin.yml",MAIN));
        t.expectBlocked(archive(4,"Other.class"));
        exact(older,supplied);
        check(!Files.exists(t.target), "failed install left no active target");
        Path unrelated = Files.write(t.folder.resolve("Expansion-PlayerVaults.jar"), archive(3,"Other.class"));
        Path bad = Files.write(t.folder.resolve("invalid.jar"), INVALID);
        Path disabled = Files.write(t.folder.resolve("inactive.jar.disabled"), supplied);
        check(t.run(current), "unrelated files do not block install");
        exact(t.target,current);
        exact(bad,INVALID);
        exact(disabled,supplied);
        check(Files.exists(unrelated),"unrelated expansion preserved");
        Files.write(t.target,next);
        t.expectBlocked(current);
        exact(t.target,next);
        check(t.backups().size()==1,"no unrecognized backup");
        try (Stream<Path> files = Files.walk(t.data)) {
            check(files.noneMatch(x -> x.toString().endsWith(".tmp")),"no leftover staging files");
        }
    }

    private static void links() throws Exception {
        Path outside = Files.createDirectory(root.resolve("outside"));
        Path external = Files.write(outside.resolve("sensitive"),supplied);
        InstallerChecks t = new InstallerChecks("links");
        Files.createSymbolicLink(t.data,outside);
        t.expectBlocked(current);
        check(!Files.exists(outside.resolve("expansions")),"data symlink");
        Files.delete(t.data);
        Files.createDirectory(t.data);
        Files.createSymbolicLink(t.folder,outside);
        t.expectBlocked(current);
        check(!Files.exists(outside.resolve(NAME)),"folder symlink");
        Files.delete(t.folder);
        Files.createDirectory(t.folder);
        Files.createSymbolicLink(t.target,external);
        t.expectBlocked(current);
        exact(external,supplied);
        check(Files.isSymbolicLink(t.target),"target symlink preserved");
        Files.delete(t.target);
        Files.createSymbolicLink(t.receipt,external);
        t.expectBlocked(current);
        exact(external,supplied);
        Files.delete(t.receipt);
        Files.createSymbolicLink(t.data.resolve(BACKUPS),outside);
        Files.write(t.target,supplied);
        t.expectBlocked(current);
        exact(t.target,supplied);
        try (Stream<Path> files = Files.list(outside)) {
            check(files.count()==1,"no writes through links");
        }
    }

    public static void main(String[] args) throws Exception {
        LOG.setLevel(Level.OFF);
        root=Paths.get(args[0]).toAbsolutePath();
        supplied=Files.readAllBytes(Paths.get(args[1]));
        current=args.length==3 ? Files.readAllBytes(Paths.get(args[2])) : archive(1,MAIN);
        next=archive(2,MAIN);
        clean();
        migrate();
        conflicts();
        links();
        System.out.println("PASS " + passed + " installer assertions");
    }
}
