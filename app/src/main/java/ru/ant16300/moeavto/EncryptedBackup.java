package ru.ant16300.moeavto;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

final class EncryptedBackup {
    private static final byte[] FORMAT = {'M', 'O', 'E', 'A', 'V', 'T', 'O', 1};
    private static final int SALT_SIZE = 16;
    private static final int NONCE_SIZE = 12;
    private static final int TAG_SIZE = 16;
    private static final int MAX_PAYLOAD = 8 * 1024 * 1024;

    private EncryptedBackup() {}

    static void write(OutputStream output, String payload, char[] password)
            throws IOException, GeneralSecurityException {
        byte[] plaintext = payload.getBytes(StandardCharsets.UTF_8);
        try {
            if (plaintext.length > MAX_PAYLOAD) {
                throw new IOException("Backup exceeds the supported size");
            }
            byte[] salt = new byte[SALT_SIZE];
            byte[] nonce = new byte[NONCE_SIZE];
            SecureRandom random = new SecureRandom();
            random.nextBytes(salt);
            random.nextBytes(nonce);
            byte[] ciphertext = cipher(Cipher.ENCRYPT_MODE, password, salt, nonce).doFinal(plaintext);
            output.write(FORMAT);
            output.write(salt);
            output.write(nonce);
            output.write(ciphertext);
        } finally {
            Arrays.fill(plaintext, (byte) 0);
        }
    }

    static String read(InputStream input, char[] password)
            throws IOException, GeneralSecurityException {
        DataInputStream data = new DataInputStream(input);
        byte[] format = new byte[FORMAT.length];
        byte[] salt = new byte[SALT_SIZE];
        byte[] nonce = new byte[NONCE_SIZE];
        data.readFully(format);
        if (!Arrays.equals(FORMAT, format)) {
            throw new IOException("Unsupported backup format");
        }
        data.readFully(salt);
        data.readFully(nonce);
        ByteArrayOutputStream ciphertext = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = data.read(buffer)) != -1) {
            if (ciphertext.size() + count > MAX_PAYLOAD + TAG_SIZE) {
                throw new IOException("Backup exceeds the supported size");
            }
            ciphertext.write(buffer, 0, count);
        }
        byte[] plaintext = cipher(Cipher.DECRYPT_MODE, password, salt, nonce)
                .doFinal(ciphertext.toByteArray());
        try {
            return new String(plaintext, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(plaintext, (byte) 0);
        }
    }

    private static Cipher cipher(int mode, char[] password, byte[] salt, byte[] nonce)
            throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, 600_000, 256);
        byte[] key = null;
        try {
            key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_SIZE * 8, nonce));
            cipher.updateAAD(FORMAT);
            return cipher;
        } finally {
            spec.clearPassword();
            if (key != null) {
                Arrays.fill(key, (byte) 0);
            }
        }
    }
}
