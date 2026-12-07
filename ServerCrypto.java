import javax.crypto.*;
import javax.crypto.spec.*;
import java.io.*;
import java.security.*;
import java.security.spec.*;
import java.util.Arrays;
import java.util.Locale;

public class ServerCrypto {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String LOG_DOSYASI = "olcum_loglari.csv";

    public static class HandshakeResult {
        public final byte[] aesKey;
        public final String method;
        public final double keyGenMs;
        public final double exchangeMs;
        public final int packetBytes;

        public HandshakeResult(byte[] aesKey, String method, double keyGenMs, double exchangeMs, int packetBytes) {
            this.aesKey = aesKey;
            this.method = method;
            this.keyGenMs = keyGenMs;
            this.exchangeMs = exchangeMs;
            this.packetBytes = packetBytes;
        }
    }

    // Secilen yonteme gore istemciyle AES-128 anahtari paylasir
    public static HandshakeResult performServerHandshake(String method, DataInputStream in, DataOutputStream out)
            throws Exception {
        switch (method) {
            case Protocol.METHOD_RSA:
                return handshakeRsa(in, out);
            case Protocol.METHOD_DH:
                return handshakeDh(in, out);
            case Protocol.METHOD_ECDH:
                return handshakeEcdh(in, out);
            case Protocol.METHOD_KYBER:
                return handshakeKyber(in, out);
            default:
                throw new IllegalArgumentException("Desteklenmeyen anahtar yontemi: " + method);
        }
    }

    // RSA-2048: Sunucu acik anahtar yollar, istemci AES anahtarini sifreli doner
    private static HandshakeResult handshakeRsa(DataInputStream in, DataOutputStream out) throws Exception {
        long t0 = System.nanoTime();
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        double keyGenMs = (System.nanoTime() - t0) / 1_000_000.0;

        long tEx = System.nanoTime();
        int sent = Protocol.sendBytes(out, kp.getPublic().getEncoded());
        byte[] encAesKey = Protocol.readBytes(in);

        Cipher cipher = Cipher.getInstance(Protocol.RSA_TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, kp.getPrivate());
        byte[] aesKey = cipher.doFinal(encAesKey);
        double exchangeMs = (System.nanoTime() - tEx) / 1_000_000.0;

        if (aesKey.length != 16) {
            throw new GeneralSecurityException("AES-128 anahtari 16 byte olmali, gelen: " + aesKey.length);
        }
        int totalBytes = sent + 4 + encAesKey.length;
        return new HandshakeResult(aesKey, Protocol.METHOD_RSA, keyGenMs, exchangeMs, totalBytes);
    }

    // Diffie-Hellman 2048: Iki taraf acik anahtar paylasir, ortak sirri hesaplar
    private static HandshakeResult handshakeDh(DataInputStream in, DataOutputStream out) throws Exception {
        long t0 = System.nanoTime();
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("DH");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        double keyGenMs = (System.nanoTime() - t0) / 1_000_000.0;

        long tEx = System.nanoTime();
        int sent = Protocol.sendBytes(out, kp.getPublic().getEncoded());
        byte[] clientPubBytes = Protocol.readBytes(in);

        KeyFactory kf = KeyFactory.getInstance("DH");
        PublicKey clientPub = kf.generatePublic(new X509EncodedKeySpec(clientPubBytes));

        KeyAgreement ka = KeyAgreement.getInstance("DH");
        ka.init(kp.getPrivate());
        ka.doPhase(clientPub, true);
        byte[] aesKey = deriveAes128Key(ka.generateSecret());
        double exchangeMs = (System.nanoTime() - tEx) / 1_000_000.0;

        int totalBytes = sent + 4 + clientPubBytes.length;
        return new HandshakeResult(aesKey, Protocol.METHOD_DH, keyGenMs, exchangeMs, totalBytes);
    }

    // ECC (ECDH - secp256r1): Eliptik egri uzerinde ortak anahtar hesaplar
    private static HandshakeResult handshakeEcdh(DataInputStream in, DataOutputStream out) throws Exception {
        long t0 = System.nanoTime();
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair kp = kpg.generateKeyPair();
        double keyGenMs = (System.nanoTime() - t0) / 1_000_000.0;

        long tEx = System.nanoTime();
        int sent = Protocol.sendBytes(out, kp.getPublic().getEncoded());
        byte[] clientPubBytes = Protocol.readBytes(in);

        KeyFactory kf = KeyFactory.getInstance("EC");
        PublicKey clientPub = kf.generatePublic(new X509EncodedKeySpec(clientPubBytes));

        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(kp.getPrivate());
        ka.doPhase(clientPub, true);
        byte[] aesKey = deriveAes128Key(ka.generateSecret());
        double exchangeMs = (System.nanoTime() - tEx) / 1_000_000.0;

        int totalBytes = sent + 4 + clientPubBytes.length;
        return new HandshakeResult(aesKey, Protocol.METHOD_ECDH, keyGenMs, exchangeMs, totalBytes);
    }

    // Kyber (ML-KEM-768): Sunucu acik anahtar yollar, istemcinin kapsulledigi veriyi acar
    private static HandshakeResult handshakeKyber(DataInputStream in, DataOutputStream out) throws Exception {
        long t0 = System.nanoTime();
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("ML-KEM-768");
        KeyPair kp = kpg.generateKeyPair();
        double keyGenMs = (System.nanoTime() - t0) / 1_000_000.0;

        long tEx = System.nanoTime();
        int sent = Protocol.sendBytes(out, kp.getPublic().getEncoded());
        byte[] encapsulation = Protocol.readBytes(in);

        KEM kem = KEM.getInstance("ML-KEM");
        KEM.Decapsulator dec = kem.newDecapsulator(kp.getPrivate());
        SecretKey sharedSecret = dec.decapsulate(encapsulation);
        byte[] aesKey = deriveAes128Key(sharedSecret.getEncoded());
        double exchangeMs = (System.nanoTime() - tEx) / 1_000_000.0;

        int totalBytes = sent + 4 + encapsulation.length;
        return new HandshakeResult(aesKey, Protocol.METHOD_KYBER, keyGenMs, exchangeMs, totalBytes);
    }

    // Ortak sirdan SHA-256 ile 128-bit (16 byte) AES anahtari uretir
    public static byte[] deriveAes128Key(byte[] sharedSecret) throws GeneralSecurityException {
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        return Arrays.copyOf(sha256.digest(sharedSecret), 16);
    }

    public static byte[] generateIv() {
        byte[] iv = new byte[16];
        RANDOM.nextBytes(iv);
        return iv;
    }

    public static byte[] encryptAes(byte[] plainBytes, byte[] aesKey, byte[] iv) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(Protocol.AES_TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new IvParameterSpec(iv));
        return cipher.doFinal(plainBytes);
    }

    public static byte[] decryptAes(byte[] cipherBytes, byte[] aesKey, byte[] iv) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(Protocol.AES_TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new IvParameterSpec(iv));
        return cipher.doFinal(cipherBytes);
    }

    // Rapordaki 10 olcum tablosu icin sonuclari konsola ve CSV dosyasina yazar
    public static synchronized void logMetric(String clientName, HandshakeResult r) {
        System.out.printf(Locale.US,
                "[OLCUM] %s | Yontem: %s | Anahtar Uretme: %.3f ms | Degisim: %.3f ms | Paket: %d byte%n",
                clientName, r.method, r.keyGenMs, r.exchangeMs, r.packetBytes);

        File csv = new File(LOG_DOSYASI);
        boolean yeniDosya = !csv.exists();
        try (PrintWriter pw = new PrintWriter(new FileWriter(csv, true))) {
            if (yeniDosya) {
                pw.println("client,method,keygen_ms,exchange_ms,packet_bytes");
            }
            pw.printf(Locale.US, "%s,%s,%.3f,%.3f,%d%n",
                    clientName, r.method, r.keyGenMs, r.exchangeMs, r.packetBytes);
        } catch (IOException e) {
            System.out.println("Olcum logu yazilamadi: " + e.getMessage());
        }
    }
}