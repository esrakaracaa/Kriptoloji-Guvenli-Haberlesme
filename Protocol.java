import java.io.*;

public class Protocol {
    // Baglanti ayarlari
    public static final int PORT = 5000;
    public static final int BUFFER_SIZE = 4096;

    // Guvensiz mod mesaj tipleri
    public static final String TYPE_TEXT = "TEXT";
    public static final String TYPE_PDF = "PDF";
    public static final String TYPE_ACK = "ACK";
    public static final String TYPE_EXIT = "EXIT";

    // Guvenli mod ve handshake tipleri
    public static final String TYPE_HELLO = "HELLO";
    public static final String TYPE_HANDSHAKE_OK = "HANDSHAKE_OK";
    public static final String TYPE_ENC_TEXT = "ENC_TEXT";
    public static final String TYPE_ENC_PDF = "ENC_PDF";
    public static final String TYPE_ERROR = "ERROR";

    // Calisma modlari
    public static final String MODE_PLAIN = "PLAIN";
    public static final String MODE_SECURE = "SECURE";

    // Anahtar dagitim yontemleri
    public static final String METHOD_RSA = "RSA";
    public static final String METHOD_DH = "DH";
    public static final String METHOD_ECDH = "ECDH";
    public static final String METHOD_KYBER = "KYBER";

    // Ortak sifreleme donusumleri
    public static final String AES_TRANSFORMATION = "AES/CBC/PKCS5Padding";
    public static final String RSA_TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";

    // Byte dizisi gonderir ve agda giden toplam byte sayisini doner
    public static int sendBytes(DataOutputStream out, byte[] data) throws IOException {
        out.writeInt(data.length);
        out.write(data);
        out.flush();
        return 4 + data.length;
    }

    // Uzunluk baslikli byte dizisini eksiksiz okur
    public static byte[] readBytes(DataInputStream in) throws IOException {
        int len = in.readInt();
        if (len < 0 || len > 50 * 1024 * 1024) {
            throw new IOException("Gecersiz paket boyutu: " + len);
        }
        byte[] data = new byte[len];
        in.readFully(data);
        return data;
    }
}