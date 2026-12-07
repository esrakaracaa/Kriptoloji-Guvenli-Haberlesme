import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.*;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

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

    public ClientGUI() {
        setTitle("Güvenli Haberleşme İstemcisi");
        setSize(680, 500);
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
                "RSA-2048", "Diffie-Hellman 2048", "ECC (ECDH)", "Kyber (ML-KEM-768)"
        });
        keyExchangeBox.setEnabled(false); // Güvensiz modda pasif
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

        // OLAYLAR (Listeners)
        modeBox.addActionListener(e -> {
            boolean guvenli = modeBox.getSelectedIndex() == 1;
            keyExchangeBox.setEnabled(guvenli);
        });

        connectButton.addActionListener(e -> {
            if (!connected) {
                sunucuyaBaglan();
            } else {
                baglantiyiKapat();
            }
        });

        sendButton.addActionListener(e -> metinGonder());
        messageField.addActionListener(e -> metinGonder()); // Enter ile gönderme
        pdfButton.addActionListener(e -> pdfSecVeGonder());
    }

    private void sunucuyaBaglan() {
        String ip = ipField.getText().trim();
        String secilenMod = (String) modeBox.getSelectedItem();
        String secilenYontem = (String) keyExchangeBox.getSelectedItem();

        try {
            socket = new Socket(ip, Protocol.PORT);
            in = new DataInputStream(socket.getInputStream());
            out = new DataOutputStream(socket.getOutputStream());
            connected = true;

            ekranaYaz("[Sistem]: Sunucuya bağlanıldı (" + ip + ":" + Protocol.PORT + ")");
            ekranaYaz("[Sistem]: Seçilen Mod -> " + secilenMod +
                    (modeBox.getSelectedIndex() == 1 ? " | Yöntem: " + secilenYontem + " (Entegrasyon bekleniyor)" : ""));

            connectButton.setText("Bağlantıyı Kes");
            ipField.setEnabled(false);
            modeBox.setEnabled(false);
            keyExchangeBox.setEnabled(false);
            messageField.setEnabled(true);
            sendButton.setEnabled(true);
            pdfButton.setEnabled(true);

            Thread dinleyici = new Thread(this::sunucuyuDinle);
            dinleyici.setDaemon(true);
            dinleyici.start();

        } catch (IOException ex) {
            ekranaYaz("[Hata]: Sunucuya bağlanılamadı -> " + ex.getMessage());
        }
    }

    private void sunucuyuDinle() {
        try {
            while (connected) {
                String tip = in.readUTF();

                if (Protocol.TYPE_TEXT.equals(tip)) {
                    String mesaj = in.readUTF();
                    ekranaYaz("[Karşı Taraf]: " + mesaj);

                } else if (Protocol.TYPE_PDF.equals(tip)) {
                    pdfAl();

                } else if (Protocol.TYPE_ACK.equals(tip)) {
                    String onay = in.readUTF();
                    ekranaYaz("[Sunucu Onayı]: " + onay);

                } else if (Protocol.TYPE_EXIT.equals(tip)) {
                    ekranaYaz("[Sistem]: Karşı taraf veya sunucu bağlantıyı sonlandırdı.");
                    break;
                }
            }
        } catch (IOException ex) {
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
            out.writeUTF(Protocol.TYPE_TEXT);
            out.writeUTF(metin);
            out.flush();

            ekranaYaz("[Ben]: " + metin);
            messageField.setText("");
        } catch (IOException ex) {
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

            // Arayüz donmasın diye dosya gönderimini ayrı thread'de yap
            new Thread(() -> {
                try (FileInputStream fis = new FileInputStream(dosya)) {
                    synchronized (out) {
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
                    ekranaYaz("[PDF Gönderildi]: " + dosya.getName() + " (" + dosya.length() + " byte)");
                } catch (IOException ex) {
                    ekranaYaz("[Hata]: PDF gönderilemedi -> " + ex.getMessage());
                }
            }).start();
        }
    }

    private void pdfAl() throws IOException {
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
        connectButton.setText("Bağlan");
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