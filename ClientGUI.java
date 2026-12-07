import javax.crypto.*;
import javax.crypto.interfaces.DHPublicKey;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.*;
import java.security.spec.*;
import java.util.Arrays;

public class ClientGUI extends JFrame {
    private JTextField ipField;
    private JComboBox<String> modeBox;
    private JComboBox<String> keyExchangeBox;
    private JButton connectButton;

    private JTextArea chatArea;
    private JTextField messageField;
    private JButton sendButton;
    private JButton pdfButton;

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private boolean connected = false;
    private boolean secureMode = false;
    private byte[] aesKey = null;

    public ClientGUI() {
        setTitle("Güvenli Haberleşme İstemcisi");
        setSize(820, 520);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(8, 8));

        // ÜST PANEL: IP, Mod, Anahtar Yöntemi ve Bağlan Butonu
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        topPanel.add(new JLabel("Sunucu IP:"));
        ipField = new JTextField("127.0.0.1", 10);
        topPanel.add(ipField);

        topPanel.add(new JLabel("Mod:"));
        modeBox = new JComboBox<>(new String[]{"Güvensiz Mod", "Güvenli Mod (AES-128)"});
        topPanel.add(modeBox);

        topPanel.add(new JLabel("Anahtar:"));
        keyExchangeBox = new JComboBox<>(new String[]{
                Protocol.METHOD_RSA,
                Protocol.METHOD_DH,
                Protocol.METHOD_ECDH,
                Protocol.METHOD_KYBER
        });
        keyExchangeBox.setEnabled(false);
        topPanel.add(keyExchangeBox);

        connectButton = new JButton("Bağlan");
        topPanel.add(connectButton);

        add(topPanel, BorderLayout.NORTH);

        // ORTA PANEL: Mesaj ve Log Ekranı
        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setFont(new Font("SansSerif", Font.PLAIN, 13));
        add(new JScrollPane(chatArea), BorderLayout.CENTER);

        // ALT PANEL: Mesaj Yazma + Gönder + PDF Seç
        JPanel bottomPanel = new JPanel(new BorderLayout(6, 6));
        bottomPanel.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));

        messageField = new JTextField();
        messageField.setEnabled(false);
        bottomPanel.add(messageField, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        sendButton = new JButton("Gönder");
        sendButton.setEnabled(false);
        pdfButton = new JButton("PDF Gönder");
        pdfButton.setEnabled(false);

        buttonPanel.add(sendButton);
        buttonPanel.add(pdfButton);
        bottomPanel.add(buttonPanel, BorderLayout.EAST);

        add(bottomPanel, BorderLayout.SOUTH);

        // OLAYLAR
        modeBox.addActionListener(e -> keyExchangeBox.setEnabled(modeBox.getSelectedIndex() == 1));

        connectButton.addActionListener(e -> {
            if (!connected) {
                sunucuyaBaglan();
            } else {
                baglantiyiKapat();
            }
        });

        sendButton.addActionListener(e -> metinGonder());
        messageField.addActionListener(e -> metinGonder());
        pdfButton.addActionListener(e -> pdfSecVeGonder());
    }

    private void sunucuyaBaglan() {
        String ip = ipField.getText().trim();
        secureMode = (modeBox.getSelectedIndex() == 1);
        String secilenYontem = (String) keyExchangeBox.getSelectedItem();

        connectButton.setEnabled(false);
        ekranaYaz("[Sistem]: Sunucuya bağlanılıyor (" + ip + ":" + Protocol.PORT + ")...");

        new Thread(() -> {
            try {
                socket = new Socket(ip, Protocol.PORT);
                in = new DataInputStream(socket.getInputStream());
                out = new DataOutputStream(socket.getOutputStream());

                if (secureMode) {
                    ekranaYaz("[Sistem]: Güvenli mod el sıkışması başlıyor -> " + secilenYontem);
                    long baslangic = System.nanoTime();
                    aesKey = istemciHandshake(secilenYontem);
                    double sureMs = (System.nanoTime() - baslangic) / 1_000_000.0;
                    ekranaYaz(String.format("[Sistem]: Handshake tamamlandı! (%s | %.2f ms | AES-128 aktif)", secilenYontem, sureMs));
                } else {
                    aesKey = null;
                    ekranaYaz("[Sistem]: Güvensiz modda bağlanıldı (Şifreleme kapalı).");
                }

                connected = true;

                SwingUtilities.invokeLater(() -> {
                    connectButton.setText("Bağlantıyı Kes");
                    connectButton.setEnabled(true);
                    ipField.setEnabled(false);
                    modeBox.setEnabled(false);
                    keyExchangeBox.setEnabled(false);
                    messageField.setEnabled(true);
                    sendButton.setEnabled(true);
                    pdfButton.setEnabled(true);
                });

                Thread dinleyici = new Thread(this::sunucuyuDinle);
                dinleyici.setDaemon(true);
                dinleyici.start();

            } catch (Exception ex) {
                ekranaYaz("[Hata]: Bağlantı / Handshake başarısız -> " + ex.getMessage());
                SwingUtilities.invokeLater(() -> {
                    connectButton.setEnabled(true);
                    arayuzuSifirla();
                });
            }
        }).start();
    }

    private byte[] istemciHandshake(String yontem) throws Exception {
        out.writeUTF(Protocol.TYPE_HELLO);
        out.writeUTF(Protocol.MODE_SECURE);
        out.writeUTF(yontem);
        out.flush();

        byte[] serverPubBytes = Protocol.readBytes(in);
        byte[] derivedKey;

        if (Protocol.METHOD_RSA.equals(yontem)) {
            KeyFactory kf = KeyFactory.getInstance("RSA");
            PublicKey serverPub = kf.generatePublic(new X509EncodedKeySpec(serverPubBytes));
            derivedKey = new byte[16];
            new SecureRandom().nextBytes(derivedKey);

            Cipher cipher = Cipher.getInstance(Protocol.RSA_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, serverPub);
            Protocol.sendBytes(out, cipher.doFinal(derivedKey));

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
            derivedKey = ServerCrypto.deriveAes128Key(ka.generateSecret());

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
            derivedKey = ServerCrypto.deriveAes128Key(ka.generateSecret());

        } else {
            // ML-KEM-768 (Kyber)
            KeyFactory kf = KeyFactory.getInstance("ML-KEM");
            PublicKey serverPub = kf.generatePublic(new X509EncodedKeySpec(serverPubBytes));
            KEM kem = KEM.getInstance("ML-KEM");
            KEM.Encapsulator enc = kem.newEncapsulator(serverPub);
            KEM.Encapsulated res = enc.encapsulate();

            Protocol.sendBytes(out, res.encapsulation());
            derivedKey = ServerCrypto.deriveAes128Key(res.key().getEncoded());
        }

        String okTip = in.readUTF();
        String okMesaj = in.readUTF();
        if (!Protocol.TYPE_HANDSHAKE_OK.equals(okTip)) {
            throw new IOException("Handshake reddedildi: " + okMesaj);
        }
        return derivedKey;
    }

    private void sunucuyuDinle() {
        try {
            while (connected) {
                String tip = in.readUTF();

                if (Protocol.TYPE_TEXT.equals(tip)) {
                    String mesaj = in.readUTF();
                    ekranaYaz("[Karşı Taraf]: " + mesaj);

                } else if (Protocol.TYPE_ENC_TEXT.equals(tip)) {
                    byte[] gelenIv = Protocol.readBytes(in);
                    byte[] gelenEnc = Protocol.readBytes(in);
                    String cozulen = new String(ServerCrypto.decryptAes(gelenEnc, aesKey, gelenIv), StandardCharsets.UTF_8);
                    ekranaYaz("[Karşı Taraf (Şifreli)]: " + cozulen);

                } else if (Protocol.TYPE_PDF.equals(tip)) {
                    pdfAlPlain();

                } else if (Protocol.TYPE_ENC_PDF.equals(tip)) {
                    pdfAlSecure();

                } else if (Protocol.TYPE_ACK.equals(tip)) {
                    String onay = in.readUTF();
                    ekranaYaz("[Sunucu Onayı]: " + onay);

                } else if (Protocol.TYPE_ERROR.equals(tip)) {
                    String hata = in.readUTF();
                    ekranaYaz("[Sunucu Hatası]: " + hata);

                } else if (Protocol.TYPE_EXIT.equals(tip)) {
                    ekranaYaz("[Sistem]: Bağlantı sonlandırıldı.");
                    break;
                }
            }
        } catch (Exception ex) {
            if (connected) {
                ekranaYaz("[Sistem]: Sunucu bağlantısı koptu.");
            }
        } finally {
            SwingUtilities.invokeLater(this::arayuzuSifirla);
        }
    }

    private void metinGonder() {
        String metin = messageField.getText().trim();
        if (metin.isEmpty() || !connected) return;

        try {
            synchronized (out) {
                if (secureMode) {
                    byte[] iv = ServerCrypto.generateIv();
                    byte[] encMsg = ServerCrypto.encryptAes(metin.getBytes(StandardCharsets.UTF_8), aesKey, iv);
                    out.writeUTF(Protocol.TYPE_ENC_TEXT);
                    Protocol.sendBytes(out, iv);
                    Protocol.sendBytes(out, encMsg);
                } else {
                    out.writeUTF(Protocol.TYPE_TEXT);
                    out.writeUTF(metin);
                    out.flush();
                }
            }
            ekranaYaz((secureMode ? "[Ben (Şifreli)]: " : "[Ben]: ") + metin);
            messageField.setText("");
        } catch (Exception ex) {
            ekranaYaz("[Hata]: Mesaj gönderilemedi -> " + ex.getMessage());
        }
    }

    private void pdfSecVeGonder() {
        if (!connected) return;

        JFileChooser secici = new JFileChooser();
        secici.setDialogTitle("Gönderilecek PDF Dosyasını Seçin");
        secici.setFileFilter(new FileNameExtensionFilter("PDF Dosyaları (*.pdf)", "pdf"));

        int sonuc = secici.showOpenDialog(this);
        if (sonuc == JFileChooser.APPROVE_OPTION) {
            File dosya = secici.getSelectedFile();
            if (!dosya.getName().toLowerCase().endsWith(".pdf")) {
                JOptionPane.showMessageDialog(this, "Lütfen sadece .pdf uzantılı bir dosya seçin.");
                return;
            }

            new Thread(() -> {
                try (FileInputStream fis = new FileInputStream(dosya)) {
                    synchronized (out) {
                        if (secureMode) {
                            out.writeUTF(Protocol.TYPE_ENC_PDF);
                            out.writeUTF(dosya.getName());

                            byte[] buffer = new byte[Protocol.BUFFER_SIZE];
                            int okunan;
                            while ((okunan = fis.read(buffer)) != -1) {
                                byte[] parca = (okunan == buffer.length) ? buffer : Arrays.copyOf(buffer, okunan);
                                byte[] iv = ServerCrypto.generateIv();
                                byte[] encParca = ServerCrypto.encryptAes(parca, aesKey, iv);

                                out.writeInt(1);
                                Protocol.sendBytes(out, iv);
                                Protocol.sendBytes(out, encParca);
                            }
                            out.writeInt(0);
                            out.flush();
                        } else {
                            out.writeUTF(Protocol.TYPE_PDF);
                            out.writeUTF(dosya.getName());
                            out.writeLong(dosya.length());

                            byte[] buffer = new byte[Protocol.BUFFER_SIZE];
                            int okunan;
                            while ((okunan = fis.read(buffer)) != -1) {
                                out.write(buffer, 0, okunan);
                            }
                            out.flush();
                        }
                    }
                    ekranaYaz((secureMode ? "[PDF Gönderildi (Şifreli)]: " : "[PDF Gönderildi]: ")
                            + dosya.getName() + " (" + dosya.length() + " byte)");
                } catch (Exception ex) {
                    ekranaYaz("[Hata]: PDF gönderilemedi -> " + ex.getMessage());
                }
            }).start();
        }
    }

    private void pdfAlPlain() throws IOException {
        String dosyaAdi = in.readUTF();
        long dosyaBoyutu = in.readLong();

        Path klasor = Paths.get("gelen_dosyalar");
        Files.createDirectories(klasor);
        Path hedefDosya = klasor.resolve(dosyaAdi);

        try (FileOutputStream fos = new FileOutputStream(hedefDosya.toFile())) {
            byte[] buffer = new byte[Protocol.BUFFER_SIZE];
            long kalan = dosyaBoyutu;
            while (kalan > 0) {
                int okunacak = (int) Math.min(buffer.length, kalan);
                int okunan = in.read(buffer, 0, okunacak);
                if (okunan == -1) break;
                fos.write(buffer, 0, okunan);
                kalan -= okunan;
            }
        }
        ekranaYaz("[PDF Alındı]: " + dosyaAdi + " -> " + hedefDosya.toAbsolutePath());
    }

    private void pdfAlSecure() throws Exception {
        String dosyaAdi = in.readUTF();

        Path klasor = Paths.get("gelen_dosyalar");
        Files.createDirectories(klasor);
        Path hedefDosya = klasor.resolve("sifreli_" + dosyaAdi);

        try (FileOutputStream fos = new FileOutputStream(hedefDosya.toFile())) {
            while (in.readInt() != 0) {
                byte[] cIv = Protocol.readBytes(in);
                byte[] cEnc = Protocol.readBytes(in);
                byte[] cozulenParca = ServerCrypto.decryptAes(cEnc, aesKey, cIv);
                fos.write(cozulenParca);
            }
        }
        ekranaYaz("[PDF Alındı (Şifreli)]: " + dosyaAdi + " -> " + hedefDosya.toAbsolutePath());
    }

    private void baglantiyiKapat() {
        try {
            if (connected && out != null) {
                out.writeUTF(Protocol.TYPE_EXIT);
                out.flush();
            }
        } catch (IOException ignored) {
        }
        connected = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
        }
        arayuzuSifirla();
        ekranaYaz("[Sistem]: Bağlantı kapatıldı.");
    }

    private void arayuzuSifirla() {
        connected = false;
        aesKey = null;
        connectButton.setText("Bağlan");
        connectButton.setEnabled(true);
        ipField.setEnabled(true);
        modeBox.setEnabled(true);
        keyExchangeBox.setEnabled(modeBox.getSelectedIndex() == 1);
        messageField.setEnabled(false);
        sendButton.setEnabled(false);
        pdfButton.setEnabled(false);
    }

    private void ekranaYaz(String satir) {
        SwingUtilities.invokeLater(() -> {
            chatArea.append(satir + "\n");
            chatArea.setCaretPosition(chatArea.getDocument().getLength());
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ClientGUI().setVisible(true));
    }
}