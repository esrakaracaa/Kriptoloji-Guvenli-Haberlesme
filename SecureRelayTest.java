import javax.crypto.*;
import javax.crypto.interfaces.DHPublicKey;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;

public class SecureRelayTest {
    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        String[] yontemler = {
                Protocol.METHOD_RSA,
                Protocol.METHOD_DH,
                Protocol.METHOD_ECDH,
                Protocol.METHOD_KYBER
        };

        // 4 yontemi sirayla test et (her yontem icin metin + ornek PDF)
        for (String yontem : yontemler) {
            tekOturumTestEt(host, yontem);
        }
        System.out.println("\nTum guvenli mod testleri basariyla gecti!");
    }

    private static void tekOturumTestEt(String host, String yontem) throws Exception {
        System.out.println("\n--- Test basliyor: " + yontem + " ---");

        try (Socket s1 = new Socket(host, Protocol.PORT);
             Socket s2 = new Socket(host, Protocol.PORT)) {

            DataInputStream in1 = new DataInputStream(s1.getInputStream());
            DataOutputStream out1 = new DataOutputStream(s1.getOutputStream());
            DataInputStream in2 = new DataInputStream(s2.getInputStream());
            DataOutputStream out2 = new DataOutputStream(s2.getOutputStream());

            byte[] key1 = istemciHandshake(yontem, in1, out1);
            byte[] key2 = istemciHandshake(yontem, in2, out2);

            // 1) Sifreli metin testi
            String orijinalMetin = "Kriptoloji test mesaji - " + yontem;
            byte[] iv1 = ServerCrypto.generateIv();
            byte[] encMsg = ServerCrypto.encryptAes(orijinalMetin.getBytes(StandardCharsets.UTF_8), key1, iv1);

            out1.writeUTF(Protocol.TYPE_ENC_TEXT);
            Protocol.sendBytes(out1, iv1);
            Protocol.sendBytes(out1, encMsg);

            String gelenTip = in2.readUTF();
            byte[] gelenIv = Protocol.readBytes(in2);
            byte[] gelenEnc = Protocol.readBytes(in2);
            String cozulenMetin = new String(ServerCrypto.decryptAes(gelenEnc, key2, gelenIv), StandardCharsets.UTF_8);

            String ack1 = in1.readUTF() + ": " + in1.readUTF();
            System.out.println("Metin OK -> Tip: " + gelenTip + " | Cozulen: " + cozulenMetin + " | " + ack1);

            // 2) Sifreli PDF parca testi
            byte[] sahtePdf = "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF".getBytes(StandardCharsets.UTF_8);
            byte[] pdfIv = ServerCrypto.generateIv();
            byte[] encPdfChunk = ServerCrypto.encryptAes(sahtePdf, key1, pdfIv);

            out1.writeUTF(Protocol.TYPE_ENC_PDF);
            out1.writeUTF("deneme_" + yontem + ".pdf");
            out1.writeInt(1);
            Protocol.sendBytes(out1, pdfIv);
            Protocol.sendBytes(out1, encPdfChunk);
            out1.writeInt(0);
            out1.flush();

            String pdfTip = in2.readUTF();
            String pdfAd = in2.readUTF();
            ByteArrayOutputStream pdfBuf = new ByteArrayOutputStream();
            while (in2.readInt() != 0) {
                byte[] cIv = Protocol.readBytes(in2);
                byte[] cEnc = Protocol.readBytes(in2);
                pdfBuf.write(ServerCrypto.decryptAes(cEnc, key2, cIv));
            }
            String ack2 = in1.readUTF() + ": " + in1.readUTF();
            System.out.println("PDF OK   -> Tip: " + pdfTip + " | Ad: " + pdfAd
                    + " | Boyut: " + pdfBuf.size() + " byte | " + ack2);

            out1.writeUTF(Protocol.TYPE_EXIT);
            out2.writeUTF(Protocol.TYPE_EXIT);
        }
    }

    private static byte[] istemciHandshake(String yontem, DataInputStream in, DataOutputStream out) throws Exception {
        out.writeUTF(Protocol.TYPE_HELLO);
        out.writeUTF(Protocol.MODE_SECURE);
        out.writeUTF(yontem);
        out.flush();

        byte[] serverPubBytes = Protocol.readBytes(in);
        byte[] aesKey;

        if (Protocol.METHOD_RSA.equals(yontem)) {
            KeyFactory kf = KeyFactory.getInstance("RSA");
            PublicKey serverPub = kf.generatePublic(new X509EncodedKeySpec(serverPubBytes));
            aesKey = new byte[16];
            new SecureRandom().nextBytes(aesKey);

            Cipher cipher = Cipher.getInstance(Protocol.RSA_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, serverPub);
            Protocol.sendBytes(out, cipher.doFinal(aesKey));

        } else if (Protocol.METHOD_DH.equals(yontem)) {
            KeyFactory kf = KeyFactory.getInstance("DH");
            DHPublicKey serverPub = (DHPublicKey) kf.generatePublic(new X509EncodedKeySpec(serverPubBytes));
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("DH");
            kpg.initialize(serverPub.getParams());
            KeyPair kp = kpg.generateKeyPair();

            Protocol.sendBytes(out, kp.getPublic().getEncoded());
            KeyAgreement ka = KeyAgreement.getInstance("DH");
            ka.init(kp.getPrivate());
            ka.doPhase(serverPub, true);
            aesKey = ServerCrypto.deriveAes128Key(ka.generateSecret());

        } else if (Protocol.METHOD_ECDH.equals(yontem)) {
            KeyFactory kf = KeyFactory.getInstance("EC");
            PublicKey serverPub = kf.generatePublic(new X509EncodedKeySpec(serverPubBytes));
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
            kpg.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair kp = kpg.generateKeyPair();

            Protocol.sendBytes(out, kp.getPublic().getEncoded());
            KeyAgreement ka = KeyAgreement.getInstance("ECDH");
            ka.init(kp.getPrivate());
            ka.doPhase(serverPub, true);
            aesKey = ServerCrypto.deriveAes128Key(ka.generateSecret());

        } else {
            // ML-KEM-768 (Kyber)
            KeyFactory kf = KeyFactory.getInstance("ML-KEM");
            PublicKey serverPub = kf.generatePublic(new X509EncodedKeySpec(serverPubBytes));
            KEM kem = KEM.getInstance("ML-KEM");
            KEM.Encapsulator enc = kem.newEncapsulator(serverPub);
            KEM.Encapsulated res = enc.encapsulate();

            Protocol.sendBytes(out, res.encapsulation());
            aesKey = ServerCrypto.deriveAes128Key(res.key().getEncoded());
        }

        String okTip = in.readUTF();
        String okMesaj = in.readUTF();
        if (!Protocol.TYPE_HANDSHAKE_OK.equals(okTip)) {
            throw new IOException("Handshake basarisiz: " + okMesaj);
        }
        return aesKey;
    }
}