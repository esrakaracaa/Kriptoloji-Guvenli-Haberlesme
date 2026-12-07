import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

public class CryptoBenchmarkAndVerify {

    public static void main(String[] args) throws Exception {
        System.out.println("=== 1. MANUEL AES-128 vs KUTUPHANELI AES-128 KARSILASTIRMASI ===");
        byte[] key = "1234567890123456".getBytes(StandardCharsets.UTF_8);
        String sampleText = "KTU Yazilim Muhendisligi - Kriptoloji AES-128 Test Metni";
        byte[] plainBytes = sampleText.getBytes(StandardCharsets.UTF_8);

        AES manualAes = new AES(true, key);
        byte[] manualCipher = manualAes.encrypt(plainBytes);
        byte[] manualDecrypted = manualAes.decrypt(manualCipher);

        Cipher libCipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
        libCipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
        byte[] stdCipher = libCipher.doFinal(plainBytes);

        System.out.println("Sifreli cikti birebir ayni mi: " + Arrays.equals(manualCipher, stdCipher));
        System.out.println("Cozulen metin ayni mi        : " + sampleText.equals(new String(manualDecrypted, StandardCharsets.UTF_8)));
        System.out.println("Manuel AES Hex (ilk 16 B)   : " + toHex(Arrays.copyOf(manualCipher, 16)));
        System.out.println("Kutuphane AES Hex (ilk 16 B): " + toHex(Arrays.copyOf(stdCipher, 16)));

        System.out.println("\n=== 2. ANAHTAR DAGITIM YONTEMLERI (10 OLCUM ORTALAMASI) ===");
        System.out.printf("%-20s | %-18s | %-20s | %-15s%n",
                "Yontem", "Anahtar Uret (ms)", "Anahtar Degis (ms)", "Paket (byte)");
        System.out.println("--------------------------------------------------------------------------------");

        KeyExchange.Method[] methods = {
            KeyExchange.Method.RSA_2048,
            KeyExchange.Method.DH_2048,
            KeyExchange.Method.ECC_ECDH,
            KeyExchange.Method.KYBER_ML_KEM_768
        };

        for (KeyExchange.Method m : methods) {
            KeyExchange kx = new KeyExchange(m);
            // Warm-up
            kx.performExchange();

            double sumGen = 0.0;
            double sumEx = 0.0;
            long sumBytes = 0;
            int runs = 10;

            for (int i = 0; i < runs; i++) {
                KeyExchange.ExchangeResult res = kx.performExchange();
                sumGen += res.keyGenMillis;
                sumEx += res.exchangeMillis;
                sumBytes += res.packetBytes;
            }

            System.out.printf(Locale.US, "%-20s | %-18.3f | %-20.3f | %-15d%n",
                    m.name(), sumGen / runs, sumEx / runs, sumBytes / runs);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }
}
