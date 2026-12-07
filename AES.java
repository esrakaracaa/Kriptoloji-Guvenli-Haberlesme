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
        this.sessionKey = (sessionKey == null) ? null : sessionKey.clone();
    }

    public boolean isEncryptionEnabled() {
        return encryptionEnabled;
    }

    public void setEncryptionEnabled(boolean encryptionEnabled) {
        this.encryptionEnabled = encryptionEnabled;
    }

    public byte[] getSessionKey() {
        return (sessionKey == null) ? null : sessionKey.clone();
    }

    public void setSessionKey(byte[] sessionKey) {
        this.sessionKey = (sessionKey == null) ? null : sessionKey.clone();
    }

    public byte[] encrypt(byte[] data) {
        if (data == null) {
            return new byte[0];
        }
        if (!encryptionEnabled || sessionKey == null) {
            return data.clone();
        }
        return data.clone();
    }

    public byte[] decrypt(byte[] data) {
        if (data == null) {
            return new byte[0];
        }
        if (!encryptionEnabled || sessionKey == null) {
            return data.clone();
        }
        return data.clone();
    }

    public byte[] textToBytes(String text) {
        return (text == null) ? new byte[0] : text.getBytes(StandardCharsets.UTF_8);
    }

    public String bytesToText(byte[] data) {
        return (data == null) ? "" : new String(data, StandardCharsets.UTF_8);
    }
}