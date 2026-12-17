import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class UpdateCrypt {
    private static final String SEED = "R5OKtDvDSPkVIpeZ";
    private static final int CHUNK = 1024;

    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !(args[0].equals("encrypt") || args[0].equals("decrypt"))) {
            System.err.println("usage: java UpdateCrypt.java encrypt|decrypt <in> <out>");
            System.exit(2);
        }
        int mode = args[0].equals("encrypt") ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE;
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                .generateSecret(new PBEKeySpec(SEED.toCharArray(), SEED.getBytes(StandardCharsets.UTF_8), 1000, 256))
                .getEncoded();
        Cipher cipher = Cipher.getInstance("AES/CFB/NoPadding");
        SecretKeySpec spec = new SecretKeySpec(key, "AES");
        IvParameterSpec iv = new IvParameterSpec(new byte[cipher.getBlockSize()]);
        Path out = Path.of(args[2]);
        Path tmp = Path.of(args[2] + ".part");
        try (InputStream in = Files.newInputStream(Path.of(args[1])); OutputStream os = Files.newOutputStream(tmp)) {
            byte[] buf = new byte[CHUNK];
            while (true) {
                int n = in.readNBytes(buf, 0, CHUNK);
                if (n <= 0) break;
                cipher.init(mode, spec, iv);
                os.write(cipher.doFinal(buf, 0, n));
            }
        } catch (Exception e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
        Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
    }
}
