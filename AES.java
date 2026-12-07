import java.nio.charset.StandardCharsets;

public class AES {

    private boolean encryptionEnabled;
    private byte[] sessionKey;

    public AES() {
        this.encryptionEnabled = false;
        this.sessionKey = null;
    }

    public AES(boolean encryptionEnabled, byte[] sessionKey) {
        this.encryptionEnabled = encryptionEnabled;
        this.sessionKey = sessionKey;
    }

    public void setEncryptionEnabled(boolean encryptionEnabled) {
        this.encryptionEnabled = encryptionEnabled;
    }

    public boolean isEncryptionEnabled() {
        return encryptionEnabled;
    }

    public void setSessionKey(byte[] sessionKey) {
        this.sessionKey = sessionKey;
    }

    public byte[] getSessionKey() {
        return sessionKey;
    }

    public byte[] encrypt(byte[] plainData) {
        if (plainData == null) {
            return new byte[0];
        }
        if (!encryptionEnabled) {
            return plainData.clone();
        }
        return plainData.clone();
    }

    public byte[] decrypt(byte[] cipherOrPlainData) {
        if (cipherOrPlainData == null) {
            return new byte[0];
        }
        if (!encryptionEnabled) {
            return cipherOrPlainData.clone();
        }
        return cipherOrPlainData.clone();
    }

    public byte[] textToBytes(String text) {
        if (text == null) {
            return new byte[0];
        }
        return text.getBytes(StandardCharsets.UTF_8);
    }

    public String bytesToText(byte[] data) {
        if (data == null) {
            return "";
        }
        return new String(data, StandardCharsets.UTF_8);
    }
}