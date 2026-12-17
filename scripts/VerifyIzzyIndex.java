// SPDX-License-Identifier: GPL-3.0-only
// JDK source launcher; no dependencies. Verify the signed JSON entry, not merely
// the outer JAR's certificate or transport. The caller pins the repository key.
import java.io.InputStream;
import java.nio.file.Path;
import java.security.CodeSigner;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

class VerifyIzzyIndex {
    private static final String ENTRY = "index-v1.json";
    private static final long MAX_BYTES = 256L * 1024 * 1024;

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[1].matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("expected JAR and SHA-256 signer fingerprint");
        }
        try (JarFile jar = new JarFile(Path.of(args[0]).toFile(), true)) {
            // Avoid ambiguous duplicate entry names or size metadata.
            if (jar.stream().filter(entry -> entry.getName().equals(ENTRY)).count() != 1) {
                throw new SecurityException("missing or duplicate index entry");
            }
            JarEntry entry = jar.getJarEntry(ENTRY);
            if (entry.isDirectory() || entry.getSize() <= 0 || entry.getSize() > MAX_BYTES) {
                throw new SecurityException("invalid index entry size");
            }
            long total = 0;
            byte[] buffer = new byte[64 * 1024];
            // JarFile enables verification when the complete signed entry is read.
            try (InputStream input = jar.getInputStream(entry)) {
                for (int count; (count = input.read(buffer)) != -1;) {
                    total += count;
                    if (total > MAX_BYTES) throw new SecurityException("oversized index entry");
                }
            }
            if (total != entry.getSize()) throw new SecurityException("wrong index entry size");
            CodeSigner[] signers = entry.getCodeSigners();
            if (signers == null || signers.length != 1) {
                throw new SecurityException("index must have exactly one signer");
            }
            byte[] cert = signers[0].getSignerCertPath().getCertificates().get(0).getEncoded();
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(cert);
            if (!MessageDigest.isEqual(digest, HexFormat.of().parseHex(args[1]))) {
                throw new SecurityException("unexpected Izzy signing certificate");
            }
        }
    }
}
