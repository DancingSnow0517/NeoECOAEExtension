package cn.dancingsnow.neoecoae.grid.storage.persistence;

import cn.dancingsnow.neoecoae.integration.ae2.keyreuse.ECOKeyFactory;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import cn.dancingsnow.neoecoae.grid.storage.infinite.HugeAmount;
import cn.dancingsnow.neoecoae.platform.nbt.NEAtomicNbtFile;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Wire-format adapter for release 20.4.2 (f1739d1f); the current backends retain ownership. */
public final class Legacy2042Storage {
    public static final String CELL_ID = "eco_cell_id";
    public static final String CONTENTS = "eco_cell_contents";
    public static final String MATRIX_ID = "neoecoae_infinite_matrix_id";
    public static final String ORIGIN = "legacy2042";
    public static final String RECEIPTS = "legacy2042Receipts";
    public static final String RESTORE_BARRIER = "neoecoae_legacy2042_restore";
    private Legacy2042Storage() {}

    public static CompoundTag metadata(CompoundTag item) {
        CompoundTag result = new CompoundTag();
        for (String key : ECOCellReference.METADATA_KEYS)
            if (item.contains(key)) result.put(key, item.get(key).copy());
        if (!result.hasUUID("neoecoae_member_identity") && item.hasUUID(MATRIX_ID))
            result.putUUID("neoecoae_member_identity", item.getUUID(MATRIX_ID));
        return result;
    }

    public static boolean isCell(CompoundTag tag) { return tag.contains("cell") && !tag.contains("id"); }

    static CompoundTag readFileCell(Path source, UUID id) throws IOException {
        if (!Files.isDirectory(source, java.nio.file.LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid legacy cell directory: " + source);
        Path file = source.resolve("cell.dat");
        try (var paths = Files.list(source)) {
            if (paths.anyMatch(path -> Files.isSymbolicLink(path) || path.getFileName().toString().endsWith(".tmp")
                || path.getFileName().toString().contains(".wal") || path.getFileName().toString().endsWith(".bak")))
                throw new IOException("Unsettled legacy cell files: " + source);
        }
        if (!Files.exists(file)) return readShards(source, id);
        if (!Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid cell snapshot: " + file);
        CompoundTag tag = net.minecraft.nbt.NbtIo.readCompressed(file.toFile());
        if (!tag.contains("version", Tag.TAG_INT) || tag.getInt("version") != 3
            || !tag.hasUUID("id") || !id.equals(tag.getUUID("id")) || !tag.contains("revision", Tag.TAG_LONG)
            || tag.getLong("revision") < 0 || !"cell".equals(tag.getString("kind")) || !tag.contains("storedTypes", Tag.TAG_INT)
            || !tag.contains("storedAmount", Tag.TAG_STRING)) throw new IOException("Invalid legacy cell header: " + file);
        ListTag entries = compounds(tag, "entries");
        long total = 0;
        for (Tag raw : entries) {
            CompoundTag entry = (CompoundTag) raw;
            if (!entry.contains("amount", Tag.TAG_LONG) || entry.getLong("amount") <= 0)
                throw new IOException("Invalid legacy cell amount: " + file);
            total = com.google.common.math.LongMath.saturatedAdd(total, entry.getLong("amount"));
        }
        if (tag.getInt("storedTypes") != entries.size() || Long.parseLong(tag.getString("storedAmount")) != total)
            throw new IOException("Legacy cell inventory does not match its summary: " + file);
        return cellSnapshot(id, tag.getLong("revision"), entries);
    }

    private record ShardEntry(CompoundTag entry, long revision, int shard, int target) {}

    private static CompoundTag readShards(Path source, UUID id) throws IOException {
        Map<CompoundTag, ShardEntry> contents = new HashMap<>();
        Map<AEKey, CompoundTag> decodedKeys = new HashMap<>();
        long[] revisions = new long[256];
        long revision = -1;
        for (int shard = 0; shard < revisions.length; shard++) {
            Path path = source.resolve("shard_%03d.dat".formatted(shard));
            if (!Files.exists(path)) continue;
            CompoundTag tag = net.minecraft.nbt.NbtIo.readCompressed(path.toFile());
            long shardRevision = tag.getLong("revision");
            if (!tag.contains("revision", Tag.TAG_LONG) || shardRevision < 0)
                throw new IOException("Invalid legacy shard revision: " + path);
            revisions[shard] = shardRevision;
            revision = Math.max(revision, shardRevision);
            var seen = new HashSet<CompoundTag>();
            for (Tag raw : compounds(tag, "entries")) {
                CompoundTag entry = (CompoundTag) raw;
                requireKey(entry, seen);
                CompoundTag key = entry.getCompound("key");
                if (!entry.contains("amount", Tag.TAG_LONG) || entry.getLong("amount") <= 0)
                    throw new IOException("Invalid legacy shard amount: " + path);
                AEKey decoded = missingRegistration(key) ? null : ECOKeyFactory.fromTagGeneric(key);
                if (resolved(decoded)) {
                    CompoundTag previousKey = decodedKeys.putIfAbsent(decoded, key);
                    if (previousKey != null && !previousKey.equals(key))
                        throw new IOException("Conflicting encoded keys in legacy shards: " + path);
                }
                int target = Legacy2042Transfers.legacyShard(resolved(decoded) ? decoded.toTagGeneric() : key);
                if (decoded == null && (shard != target || contents.containsKey(key)))
                    throw new IOException("Cannot reconcile missing registration across legacy shards: " + path);
                ShardEntry previous = contents.get(key);
                if (previous == null || shardRevision > previous.revision()
                    || shardRevision == previous.revision() && shard == target) {
                    contents.put(key, new ShardEntry(entry, shardRevision, shard, target));
                } else if (shardRevision == previous.revision() && previous.shard() != target
                    && !previous.entry().equals(entry)) throw new IOException("Conflicting legacy shard revisions: " + path);
            }
        }
        if (revision < 0) throw new IOException("No readable legacy shards: " + source);
        ListTag entries = new ListTag();
        for (ShardEntry entry : contents.values()) {
            if (entry.shard() == entry.target() || revisions[entry.target()] <= entry.revision()) entries.add(entry.entry());
        }
        return cellSnapshot(id, revision, entries);
    }

    private static CompoundTag cellSnapshot(UUID id, long revision, ListTag entries) {
        CompoundTag result = new CompoundTag();
        result.putInt("format", 1);
        result.putUUID("cell", id);
        result.putLong("revision", revision);
        result.put("entries", entries);
        return result;
    }

    public static CompoundTag cell(CompoundTag source, UUID id) {
        requireHeader(source, 1, "cell", id);
        CompoundTag result = new CompoundTag();
        result.putInt("format", 2); result.putUUID("id", id);
        result.putLong("storageRevision", source.getLong("revision"));
        ListTag entries = new ListTag();
        Set<CompoundTag> seen = new HashSet<>();
        for (Tag raw : compounds(source, "entries")) {
            CompoundTag entry = (CompoundTag) raw;
            requireKey(entry, seen);
            if (!entry.contains("amount", Tag.TAG_LONG) || entry.getLong("amount") <= 0)
                throw new IllegalArgumentException("Invalid 20.4.2 cell amount");
            entries.add(entry.copy());
        }
        result.put("entries", entries); result.putBoolean(ORIGIN, true);
        return result;
    }

    public static CompoundTag domain(CompoundTag source, UUID id) {
        requireHeader(source, 2, "domain", id);
        CompoundTag result = new CompoundTag();
        result.putInt("version", 4); result.putUUID("domainIdentity", id);
        result.putLong("storageRevision", source.getLong("revision"));
        ListTag entries = new ListTag();
        Set<CompoundTag> seen = new HashSet<>();
        Set<AEKey> decoded = new HashSet<>();
        for (Tag raw : compounds(source, "entries")) {
            CompoundTag old = (CompoundTag) raw;
            requireKey(old, seen);
            CompoundTag encodedKey = old.getCompound("key");
            AEKey key = missingRegistration(encodedKey) ? null : ECOKeyFactory.fromTagGeneric(encodedKey);
            if (resolved(key) && !decoded.add(key)) throw new IllegalArgumentException("Duplicate decoded 20.4.2 domain key");
            boolean narrow = old.contains("amount_long", Tag.TAG_LONG);
            boolean wide = old.contains("amount_wide", Tag.TAG_BYTE_ARRAY);
            if (narrow == wide || old.contains("amount_long") != narrow || old.contains("amount_wide") != wide)
                throw new IllegalArgumentException("Ambiguous 20.4.2 domain amount");
            BigInteger amount;
            if (wide) {
                byte[] encoded = old.getByteArray("amount_wide");
                if (encoded.length == 0) throw new IllegalArgumentException("Empty 20.4.2 wide amount");
                amount = new BigInteger(encoded);
                if (amount.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) <= 0 || !Arrays.equals(encoded, amount.toByteArray()))
                    throw new IllegalArgumentException("Noncanonical 20.4.2 wide amount");
            } else amount = BigInteger.valueOf(old.getLong("amount_long"));
            if (amount.signum() <= 0) throw new IllegalArgumentException("Nonpositive 20.4.2 domain amount");
            CompoundTag entry = new CompoundTag();
            entry.put("key", old.getCompound("key").copy()); entry.put("amount", HugeAmount.of(amount).write());
            entries.add(entry);
        }
        result.put("entries", entries);
        ListTag migrations = new ListTag(), receipts = compounds(source, "transfer_receipts");
        Set<UUID> seenReceipts = new HashSet<>();
        for (Tag raw : receipts) {
            CompoundTag receipt = (CompoundTag) raw;
            if (!receipt.hasUUID("id") || !seenReceipts.add(receipt.getUUID("id")))
                throw new IllegalArgumentException("Invalid 20.4.2 transfer receipt");
            if (receipt.contains("contents_sha256") && (!receipt.contains("contents_sha256", Tag.TAG_STRING)
                || !receipt.getString("contents_sha256").matches("[0-9a-f]{64}")))
                throw new IllegalArgumentException("Invalid 20.4.2 receipt digest");
            migrations.add(NbtUtils.createUUID(receipt.getUUID("id")));
        }
        result.put("migrations", migrations); result.put(RECEIPTS, receipts.copy());
        CompoundTag provenance = source.copy();
        provenance.remove("entries"); provenance.remove("transfer_receipts");
        result.put(ORIGIN, provenance);
        return result;
    }

    private static void requireHeader(CompoundTag tag, int format, String key, UUID id) {
        if (!tag.contains("format", Tag.TAG_INT) || tag.getInt("format") != format
            || !tag.hasUUID(key) || !id.equals(tag.getUUID(key))
            || !tag.contains("revision", Tag.TAG_LONG) || tag.getLong("revision") < 0)
            throw new IllegalArgumentException("Invalid 20.4.2 storage format, identity or revision");
    }

    public static ListTag compounds(CompoundTag tag, String key) {
        if (!(tag.get(key) instanceof ListTag list) || !list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND)
            throw new IllegalArgumentException("Invalid 20.4.2 list: " + key);
        return list;
    }

    private static void requireKey(CompoundTag entry, Set<CompoundTag> seen) {
        if (!entry.contains("key", Tag.TAG_COMPOUND) || !seen.add(entry.getCompound("key")))
            throw new IllegalArgumentException("Missing or duplicate 20.4.2 storage key");
    }

    public static boolean resolved(AEKey key) {
        return key != null && !key.getId().toString().equals("ae2:missing_content");
    }

    public static boolean missingRegistration(CompoundTag key) {
        ResourceLocation type = keyType(key);
        ResourceLocation id = ResourceLocation.tryParse(key.getString("id"));
        if (type.equals(AEKeyType.items().getId())) return !BuiltInRegistries.ITEM.containsKey(id);
        if (type.equals(AEKeyType.fluids().getId())) return !BuiltInRegistries.FLUID.containsKey(id);
        return AEKeyTypes.get(type) == null;
    }

    public static String registrationDescription(CompoundTag entry) {
        CompoundTag key = entry.getCompound("key");
        return key.getString("#c") + " / " + key.getString("id");
    }

    private static ResourceLocation keyType(CompoundTag key) {
        ResourceLocation type = ResourceLocation.tryParse(key.getString("#c"));
        if (type == null || type.getPath().isEmpty()) throw new IllegalArgumentException("Invalid AE2 key type");
        if (type.equals(AEKeyType.items().getId()) || type.equals(AEKeyType.fluids().getId())) {
            ResourceLocation id = ResourceLocation.tryParse(key.getString("id"));
            if (id == null || id.getPath().isEmpty() || key.contains("tag") && !key.contains("tag", Tag.TAG_COMPOUND)
                || key.contains("caps") && !key.contains("caps", Tag.TAG_COMPOUND))
                throw new IllegalArgumentException("Invalid AE2 item or fluid key");
        }
        return type;
    }

    /** Keep the exact original bytes before the ordinary-cell path is atomically replaced. Never replay this archive. */
    public static void archive(Path source, Path archive) throws IOException {
        if (Files.exists(archive)) {
            if (!Files.isRegularFile(archive) || Files.mismatch(source, archive) != -1)
                throw new IOException("20.4.2 source differs from its preserved archive: " + source);
            return;
        }
        Files.createDirectories(archive.getParent());
        Path temporary = Files.createTempFile(archive.getParent(), "legacy-", ".pending");
        try {
            Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) { channel.force(true); }
            if (Files.mismatch(source, temporary) != -1) throw new IOException("20.4.2 archive verification failed");
            Files.move(temporary, archive, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(temporary); }
    }

    public static void archiveItem(CompoundTag item, Path archive) throws IOException {
        CompoundTag root = new CompoundTag(); root.put("item", item.copy());
        if (Files.exists(archive)) {
            if (!root.equals(net.minecraft.nbt.NbtIo.readCompressed(archive.toFile())))
                throw new IOException("20.4.2 item differs from its preserved archive");
        } else NEAtomicNbtFile.write(root, archive);
    }

    static void archiveFileCell(Path source, Path archive) throws IOException {
        if (Files.exists(archive)) {
            if (!Files.isDirectory(archive, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Invalid legacy cell archive: " + archive);
            try (var files = Files.list(archive)) {
                for (Path file : files.toList()) {
                    if (!Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                        || !Files.isRegularFile(source.resolve(file.getFileName()), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        throw new IOException("Legacy cell archive differs from its source: " + file);
                }
            }
        }
        try (var files = Files.list(source)) {
            for (Path file : files.toList()) {
                if (!Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                    throw new IOException("Unexpected legacy cell path: " + file);
                archive(file, archive.resolve(file.getFileName()));
            }
        }
    }

    static void verifyHistoricalCell(Path savedData, Path directory, Path archive) throws IOException {
        boolean hasDirectory = Files.exists(directory);
        boolean hasArchive = Files.exists(archive);
        if (!hasDirectory && !hasArchive) return;
        if (hasDirectory && hasArchive) throw new IOException("Legacy source directory and archive both exist");
        CompoundTag old = net.minecraft.nbt.NbtIo.readCompressed(savedData.toFile()).getCompound("data");
        if (!old.contains("legacy_fingerprint", Tag.TAG_STRING)
            || !old.getString("legacy_fingerprint").equals(fileCellFingerprint(hasDirectory ? directory : archive)))
            throw new IOException("SavedData does not prove ownership of the earlier cell directory");
    }

    private static String fileCellFingerprint(Path source) throws IOException {
        if (!Files.isDirectory(source, java.nio.file.LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid legacy cell directory");
        java.security.MessageDigest digest;
        try { digest = java.security.MessageDigest.getInstance("SHA-256"); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
        try (var tree = Files.walk(source)) {
            for (Path path : tree.sorted(java.util.Comparator.comparing(file -> source.relativize(file).toString())).toList()) {
                boolean directory = Files.isDirectory(path, java.nio.file.LinkOption.NOFOLLOW_LINKS);
                byte[] name = source.relativize(path).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                digest.update(directory ? (byte) 1 : (byte) 2);
                digest.update(java.nio.ByteBuffer.allocate(4).putInt(name.length).array());
                digest.update(name);
                if (!directory) {
                    if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unsupported legacy cell path: " + path);
                    try (var input = Files.newInputStream(path)) {
                        input.transferTo(new java.security.DigestOutputStream(java.io.OutputStream.nullOutputStream(), digest));
                    }
                }
            }
        }
        return java.util.HexFormat.of().formatHex(digest.digest());
    }

    static boolean matchesArchivedItem(CompoundTag current, Path archive) throws IOException {
        if (!Files.isRegularFile(archive)) return false;
        CompoundTag item = net.minecraft.nbt.NbtIo.readCompressed(archive.toFile()).getCompound("item").getCompound("tag");
        return item.hasUUID(CELL_ID) && current.hasUUID(CELL_ID) && item.getUUID(CELL_ID).equals(current.getUUID(CELL_ID))
            && item.contains(CONTENTS, Tag.TAG_LIST) && item.get(CONTENTS).equals(current.get(CONTENTS));
    }
}
