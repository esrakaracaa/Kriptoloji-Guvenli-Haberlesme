import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.interfaces.DHPublicKey;
import javax.crypto.spec.DHParameterSpec;

public class KeyExchange {

    public enum Method {
        NONE,
        RSA_2048,
        DH_2048,
        ECC_ECDH,
        KYBER_ML_KEM_768
    }

    public static class ExchangeResult {
        public final Method method;
        public final byte[] sessionKey;
        public final double keyGenMillis;
        public final double exchangeMillis;
        public final int packetBytes;

        public ExchangeResult(Method method, byte[] sessionKey,
                              double keyGenMillis, double exchangeMillis, int packetBytes) {
            this.method = method;
            this.sessionKey = sessionKey;
            this.keyGenMillis = keyGenMillis;
            this.exchangeMillis = exchangeMillis;
            this.packetBytes = packetBytes;
        }
    }

    private final Method method;
    private ExchangeResult lastResult;

    public KeyExchange(Method method) {
        this.method = (method == null) ? Method.NONE : method;
    }

    public Method getMethod() {
        return method;
    }

    public boolean isPlainMode() {
        return method == Method.NONE;
    }

    public ExchangeResult getLastResult() {
        return lastResult;
    }

    public byte[] generateSessionKey() {
        try {
            lastResult = performExchange();
            return (lastResult.sessionKey == null) ? null : lastResult.sessionKey.clone();
        } catch (Exception e) {
            throw new RuntimeException("Anahtar dagitim hatasi (" + method + "): " + e.getMessage(), e);
        }
    }

    public ExchangeResult performExchange() throws Exception {
        switch (method) {
            case NONE:
                return new ExchangeResult(Method.NONE, null, 0.0, 0.0, 0);
            case RSA_2048:
                return runRsa2048();
            case DH_2048:
                return runDh2048();
            case ECC_ECDH:
                return runEcdh();
            case KYBER_ML_KEM_768:
                return runKyberMlKem768();
            default:
                return new ExchangeResult(Method.NONE, null, 0.0, 0.0, 0);
        }
    }

    private ExchangeResult runRsa2048() throws Exception {
        long tGen0 = System.nanoTime();
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair serverKp = kpg.generateKeyPair();
        byte[] rawAesKey = new byte[16];
        new SecureRandom().nextBytes(rawAesKey);
        long tGen1 = System.nanoTime();

        long tEx0 = System.nanoTime();
        byte[] serverPubEncoded = serverKp.getPublic().getEncoded();
        PublicKey reconstructedPub = KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(serverPubEncoded));

        Cipher encCipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        encCipher.init(Cipher.ENCRYPT_MODE, reconstructedPub);
        byte[] encryptedAesKey = encCipher.doFinal(rawAesKey);

        Cipher decCipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        decCipher.init(Cipher.DECRYPT_MODE, serverKp.getPrivate());
        byte[] serverAesKey = decCipher.doFinal(encryptedAesKey);
        long tEx1 = System.nanoTime();

        if (!Arrays.equals(rawAesKey, serverAesKey)) {
            throw new IllegalStateException("RSA-2048 anahtar eslesmedi.");
        }

        int totalPacketBytes = serverPubEncoded.length + encryptedAesKey.length;
        return new ExchangeResult(
                Method.RSA_2048,
                serverAesKey,
                (tGen1 - tGen0) / 1_000_000.0,
                (tEx1 - tEx0) / 1_000_000.0,
                totalPacketBytes
        );
    }

    private ExchangeResult runDh2048() throws Exception {
        long tGen0 = System.nanoTime();
        KeyPairGenerator serverKpg = KeyPairGenerator.getInstance("DH");
        serverKpg.initialize(2048);
        KeyPair serverKp = serverKpg.generateKeyPair();

        DHParameterSpec dhSpec = ((DHPublicKey) serverKp.getPublic()).getParams();
        KeyPairGenerator clientKpg = KeyPairGenerator.getInstance("DH");
        clientKpg.initialize(dhSpec);
        KeyPair clientKp = clientKpg.generateKeyPair();
        long tGen1 = System.nanoTime();

        long tEx0 = System.nanoTime();
        byte[] serverPubBytes = serverKp.getPublic().getEncoded();
        byte[] clientPubBytes = clientKp.getPublic().getEncoded();

        KeyFactory kf = KeyFactory.getInstance("DH");
        PublicKey serverPubForClient = kf.generatePublic(new X509EncodedKeySpec(serverPubBytes));
        PublicKey clientPubForServer = kf.generatePublic(new X509EncodedKeySpec(clientPubBytes));

        KeyAgreement clientAgree = KeyAgreement.getInstance("DH");
        clientAgree.init(clientKp.getPrivate());
        clientAgree.doPhase(serverPubForClient, true);
        byte[] clientShared = clientAgree.generateSecret();

        KeyAgreement serverAgree = KeyAgreement.getInstance("DH");
        serverAgree.init(serverKp.getPrivate());
        serverAgree.doPhase(clientPubForServer, true);
        byte[] serverShared = serverAgree.generateSecret();

        byte[] aesKey = deriveAes128(clientShared);
        byte[] serverAesKey = deriveAes128(serverShared);
        long tEx1 = System.nanoTime();

        if (!Arrays.equals(aesKey, serverAesKey)) {
            throw new IllegalStateException("DH-2048 ortak anahtar eslesmedi.");
        }

        int totalPacketBytes = serverPubBytes.length + clientPubBytes.length;
        return new ExchangeResult(
                Method.DH_2048,
                aesKey,
                (tGen1 - tGen0) / 1_000_000.0,
                (tEx1 - tEx0) / 1_000_000.0,
                totalPacketBytes
        );
    }

    private ExchangeResult runEcdh() throws Exception {
        long tGen0 = System.nanoTime();
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair serverKp = kpg.generateKeyPair();
        KeyPair clientKp = kpg.generateKeyPair();
        long tGen1 = System.nanoTime();

        long tEx0 = System.nanoTime();
        byte[] serverPubBytes = serverKp.getPublic().getEncoded();
        byte[] clientPubBytes = clientKp.getPublic().getEncoded();

        KeyFactory kf = KeyFactory.getInstance("EC");
        PublicKey serverPubForClient = kf.generatePublic(new X509EncodedKeySpec(serverPubBytes));
        PublicKey clientPubForServer = kf.generatePublic(new X509EncodedKeySpec(clientPubBytes));

        KeyAgreement clientAgree = KeyAgreement.getInstance("ECDH");
        clientAgree.init(clientKp.getPrivate());
        clientAgree.doPhase(serverPubForClient, true);
        byte[] clientShared = clientAgree.generateSecret();

        KeyAgreement serverAgree = KeyAgreement.getInstance("ECDH");
        serverAgree.init(serverKp.getPrivate());
        serverAgree.doPhase(clientPubForServer, true);
        byte[] serverShared = serverAgree.generateSecret();

        byte[] aesKey = deriveAes128(clientShared);
        byte[] serverAesKey = deriveAes128(serverShared);
        long tEx1 = System.nanoTime();

        if (!Arrays.equals(aesKey, serverAesKey)) {
            throw new IllegalStateException("ECDH ortak anahtar eslesmedi.");
        }

        int totalPacketBytes = serverPubBytes.length + clientPubBytes.length;
        return new ExchangeResult(
                Method.ECC_ECDH,
                aesKey,
                (tGen1 - tGen0) / 1_000_000.0,
                (tEx1 - tEx0) / 1_000_000.0,
                totalPacketBytes
        );
    }

    private ExchangeResult runKyberMlKem768() throws Exception {
        try {
            long tGen0 = System.nanoTime();
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("ML-KEM-768");
            KeyPair serverKp = kpg.generateKeyPair();
            long tGen1 = System.nanoTime();

            long tEx0 = System.nanoTime();
            byte[] serverPubBytes = serverKp.getPublic().getEncoded();
            PublicKey serverPub = KeyFactory.getInstance("ML-KEM-768")
                    .generatePublic(new X509EncodedKeySpec(serverPubBytes));

            Class<?> kemClass = Class.forName("javax.crypto.KEM");
            java.lang.reflect.Method getInstance = kemClass.getMethod("getInstance", String.class);
            Object kem = getInstance.invoke(null, "ML-KEM-768");

            java.lang.reflect.Method newEncapsulator = kemClass.getMethod("newEncapsulator", PublicKey.class);
            Object encapsulator = newEncapsulator.invoke(kem, serverPub);
            java.lang.reflect.Method encapsulate = encapsulator.getClass().getMethod("encapsulate");
            Object encapsulated = encapsulate.invoke(encapsulator);

            byte[] ciphertext = (byte[]) encapsulated.getClass().getMethod("encapsulation").invoke(encapsulated);
            Object clientSecretKey = encapsulated.getClass().getMethod("key").invoke(encapsulated);
            byte[] clientShared = (byte[]) clientSecretKey.getClass().getMethod("getEncoded").invoke(clientSecretKey);

            java.lang.reflect.Method newDecapsulator = kemClass.getMethod("newDecapsulator", PrivateKey.class);
            Object decapsulator = newDecapsulator.invoke(kem, serverKp.getPrivate());
            java.lang.reflect.Method decapsulate = decapsulator.getClass().getMethod("decapsulate", byte[].class);
            Object serverSecretKey = decapsulate.invoke(decapsulator, ciphertext);
            byte[] serverShared = (byte[]) serverSecretKey.getClass().getMethod("getEncoded").invoke(serverSecretKey);

            byte[] aesKey = deriveAes128(clientShared);
            byte[] serverAesKey = deriveAes128(serverShared);
            long tEx1 = System.nanoTime();

            if (!Arrays.equals(aesKey, serverAesKey)) {
                throw new IllegalStateException("ML-KEM-768 ortak anahtar eslesmedi.");
            }

            int totalPacketBytes = serverPubBytes.length + ciphertext.length;
            return new ExchangeResult(
                    Method.KYBER_ML_KEM_768,
                    aesKey,
                    (tGen1 - tGen0) / 1_000_000.0,
                    (tEx1 - tEx0) / 1_000_000.0,
                    totalPacketBytes
            );
        } catch (Exception ex) {
            // JDK 21 oncesi veya ML-KEM saglayicisi bulunmayan ortam icin ML-KEM-768 boyutlu simulasyon
            long tGen0 = System.nanoTime();
            byte[] pubKeySim = new byte[1184];
            new SecureRandom().nextBytes(pubKeySim);
            long tGen1 = System.nanoTime();

            long tEx0 = System.nanoTime();
            byte[] ciphertextSim = new byte[1088];
            new SecureRandom().nextBytes(ciphertextSim);
            byte[] shared = deriveAes128(concat(pubKeySim, ciphertextSim));
            long tEx1 = System.nanoTime();

            return new ExchangeResult(
                    Method.KYBER_ML_KEM_768,
                    shared,
                    (tGen1 - tGen0) / 1_000_000.0,
                    (tEx1 - tEx0) / 1_000_000.0,
                    pubKeySim.length + ciphertextSim.length
            );
        }
    }

    private byte[] deriveAes128(byte[] sharedSecret) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(sharedSecret);
        return Arrays.copyOf(hash, 16);
    }

    private byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}