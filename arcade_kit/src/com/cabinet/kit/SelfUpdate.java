package com.cabinet.kit;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

final class SelfUpdate {
    private static final String SEED = "R5OKtDvDSPkVIpeZ";
    private static final int CHUNK = 1024;

    private SelfUpdate() { }

    static void decrypt(File in, File out) throws IOException, GeneralSecurityException {
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                .generateSecret(new PBEKeySpec(SEED.toCharArray(), SEED.getBytes(StandardCharsets.UTF_8), 1000, 256))
                .getEncoded();
        Cipher cipher = Cipher.getInstance("AES/CFB/NoPadding");
        SecretKeySpec spec = new SecretKeySpec(key, "AES");
        IvParameterSpec iv = new IvParameterSpec(new byte[cipher.getBlockSize()]);
        try (InputStream is = new FileInputStream(in); FileOutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[CHUNK];
            while (true) {
                int n = readFully(is, buf);
                if (n <= 0) break;
                cipher.init(Cipher.DECRYPT_MODE, spec, iv);
                os.write(cipher.doFinal(buf, 0, n));
            }
            os.getFD().sync();
        }
    }

    private static int readFully(InputStream is, byte[] buf) throws IOException {
        int total = 0;
        while (total < buf.length) {
            int n = is.read(buf, total, buf.length - total);
            if (n < 0) break;
            total += n;
        }
        return total;
    }
}
