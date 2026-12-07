import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;

public class Server {
    public static final String DOSYA_KLASORU = "sunucu_dosyalar";

    public static void main(String[] args) {
        File klasor = new File(DOSYA_KLASORU);
        if (!klasor.exists()) {
            klasor.mkdirs();
        }

        try (ServerSocket serverSocket = new ServerSocket(Protocol.PORT)) {
            System.out.println("Sunucu baslatildi -> IP: " + yerelIpBul() + " | Port: " + Protocol.PORT);

            while (true) {
                System.out.println("\nYeni oturum icin 2 istemci bekleniyor...");

                Socket client1 = serverSocket.accept();
                System.out.println("Client-1 baglandi -> IP: " + client1.getInetAddress().getHostAddress());

                Socket client2 = serverSocket.accept();
                System.out.println("Client-2 baglandi -> IP: " + client2.getInetAddress().getHostAddress());

                ClientSession s1 = new ClientSession("Client-1", client1);
                ClientSession s2 = new ClientSession("Client-2", client2);

                new Thread(new ClientHandler(s1, s2)).start();
                new Thread(new ClientHandler(s2, s1)).start();
            }
        } catch (IOException e) {
            System.out.println("Sunucu hatasi: " + e.getMessage());
        }
    }

    // Ikinci bilgisayardan baglanilacak yerel IPv4 adresini bulur
    private static String yerelIpBul() {
        try {
            Enumeration<NetworkInterface> arayuzler = NetworkInterface.getNetworkInterfaces();
            while (arayuzler.hasMoreElements()) {
                NetworkInterface ni = arayuzler.nextElement();
                if (ni.isLoopback() || !ni.isUp()) {
                    continue;
                }
                Enumeration<InetAddress> adresler = ni.getInetAddresses();
                while (adresler.hasMoreElements()) {
                    InetAddress addr = adresler.nextElement();
                    if (addr instanceof Inet4Address) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (SocketException ignored) {
        }
        return "127.0.0.1";
    }
}

class ClientSession {
    public final String name;
    public final Socket socket;
    public final DataInputStream in;
    public final DataOutputStream out;

    public volatile boolean secureMode = false;
    public volatile byte[] aesKey = null;
    public volatile boolean handshakeDone = false;

    public ClientSession(String name, Socket socket) throws IOException {
        this.name = name;
        this.socket = socket;
        this.in = new DataInputStream(socket.getInputStream());
        this.out = new DataOutputStream(socket.getOutputStream());
    }

    public synchronized void markHandshakeDone(boolean secure, byte[] key) {
        this.secureMode = secure;
        this.aesKey = key;
        this.handshakeDone = true;
        this.notifyAll();
    }

    // Diger istemcinin anahtar degisimini tamamlamasini en fazla 5 sn bekler
    public synchronized void waitHandshake(long timeoutMs) {
        long bitis = System.currentTimeMillis() + timeoutMs;
        while (!handshakeDone) {
            long kalan = bitis - System.currentTimeMillis();
            if (kalan <= 0) {
                break;
            }
            try {
                this.wait(kalan);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
}

class ClientHandler implements Runnable {
    private final ClientSession sender;
    private final ClientSession receiver;

    public ClientHandler(ClientSession sender, ClientSession receiver) {
        this.sender = sender;
        this.receiver = receiver;
    }

    @Override
    public void run() {
        try {
            while (true) {
                String mesajTipi = sender.in.readUTF();

                if (Protocol.TYPE_HELLO.equals(mesajTipi)) {
                    handshakeIsle();
                } else if (Protocol.TYPE_TEXT.equals(mesajTipi)) {
                    if (!sender.handshakeDone) {
                        sender.markHandshakeDone(false, null);
                    }
                    metinIsle();
                } else if (Protocol.TYPE_PDF.equals(mesajTipi)) {
                    if (!sender.handshakeDone) {
                        sender.markHandshakeDone(false, null);
                    }
                    pdfIsle();
                } else if (Protocol.TYPE_ENC_TEXT.equals(mesajTipi)) {
                    sifreliMetinIsle();
                } else if (Protocol.TYPE_ENC_PDF.equals(mesajTipi)) {
                    sifreliPdfIsle();
                } else if (Protocol.TYPE_EXIT.equals(mesajTipi)) {
                    System.out.println(sender.name + " baglantiyi kapatti.");
                    break;
                } else {
                    System.out.println(sender.name + " bilinmeyen tip gonderdi: " + mesajTipi);
                }
            }
        } catch (EOFException e) {
            System.out.println(sender.name + " baglantisi sonlandi.");
        } catch (Exception e) {
            System.out.println(sender.name + " hatasi: " + e.getMessage());
        } finally {
            try {
                sender.socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void handshakeIsle() throws Exception {
        String mod = sender.in.readUTF();

        if (Protocol.MODE_SECURE.equals(mod)) {
            String yontem = sender.in.readUTF();
            System.out.println(sender.name + " guvenli mod istedi -> Yontem: " + yontem);

            ServerCrypto.HandshakeResult sonuc;
            synchronized (sender.out) {
                sonuc = ServerCrypto.performServerHandshake(yontem, sender.in, sender.out);
                sender.out.writeUTF(Protocol.TYPE_HANDSHAKE_OK);
                sender.out.writeUTF("Guvenli oturum hazir (" + yontem + ")");
                sender.out.flush();
            }
            sender.markHandshakeDone(true, sonuc.aesKey);
            ServerCrypto.logMetric(sender.name, sonuc);
        } else {
            System.out.println(sender.name + " guvensiz mod secti.");
            synchronized (sender.out) {
                sender.out.writeUTF(Protocol.TYPE_HANDSHAKE_OK);
                sender.out.writeUTF("Guvensiz oturum hazir");
                sender.out.flush();
            }
            sender.markHandshakeDone(false, null);
        }
    }

    private void metinIsle() throws IOException {
        String mesaj = sender.in.readUTF();
        System.out.println("[" + sender.name + " -> " + receiver.name + "] (Guvensiz) Metin: " + mesaj);

        synchronized (receiver.out) {
            receiver.out.writeUTF(Protocol.TYPE_TEXT);
            receiver.out.writeUTF(mesaj);
            receiver.out.flush();
        }
        ackGonder("Metin iletildi");
    }

    private void pdfIsle() throws IOException {
        String gelenAd = sender.in.readUTF();
        long dosyaBoyutu = sender.in.readLong();

        String temizAd = new File(gelenAd).getName();
        File kayitDosyasi = new File(Server.DOSYA_KLASORU, System.currentTimeMillis() + "_" + temizAd);

        System.out.println("[" + sender.name + " -> " + receiver.name + "] (Guvensiz) PDF: "
                + temizAd + " (" + dosyaBoyutu + " byte)");

        synchronized (receiver.out) {
            receiver.out.writeUTF(Protocol.TYPE_PDF);
            receiver.out.writeUTF(temizAd);
            receiver.out.writeLong(dosyaBoyutu);

            try (FileOutputStream fos = new FileOutputStream(kayitDosyasi)) {
                byte[] buffer = new byte[Protocol.BUFFER_SIZE];
                long kalan = dosyaBoyutu;
                while (kalan > 0) {
                    int okunacak = (int) Math.min(buffer.length, kalan);
                    int okunan = sender.in.read(buffer, 0, okunacak);
                    if (okunan == -1) {
                        throw new EOFException("PDF aktarimi yarida kesildi");
                    }
                    fos.write(buffer, 0, okunan);
                    receiver.out.write(buffer, 0, okunan);
                    kalan -= okunan;
                }
                receiver.out.flush();
            }
        }
        System.out.println("PDF sunucuya kaydedildi: " + kayitDosyasi.getPath());
        ackGonder("PDF iletildi: " + temizAd);
    }

    // Guvenli metin: gonderenin anahtariyla coz, ekrana yaz, alicinin anahtariyla sifrele
    private void sifreliMetinIsle() throws Exception {
        byte[] iv = Protocol.readBytes(sender.in);
        byte[] sifreliVeri = Protocol.readBytes(sender.in);

        if (!sender.secureMode || sender.aesKey == null) {
            hataGonder("Once guvenli handshake yapilmali");
            return;
        }

        byte[] duzByte = ServerCrypto.decryptAes(sifreliVeri, sender.aesKey, iv);
        String duzMetin = new String(duzByte, StandardCharsets.UTF_8);
        System.out.println("[" + sender.name + " -> " + receiver.name + "] (Guvenli) Cozulen Metin: " + duzMetin);

        receiver.waitHandshake(5000);

        synchronized (receiver.out) {
            if (receiver.secureMode && receiver.aesKey != null) {
                byte[] yeniIv = ServerCrypto.generateIv();
                byte[] yenidenSifreli = ServerCrypto.encryptAes(duzByte, receiver.aesKey, yeniIv);
                receiver.out.writeUTF(Protocol.TYPE_ENC_TEXT);
                Protocol.sendBytes(receiver.out, yeniIv);
                Protocol.sendBytes(receiver.out, yenidenSifreli);
            } else {
                receiver.out.writeUTF(Protocol.TYPE_TEXT);
                receiver.out.writeUTF(duzMetin);
                receiver.out.flush();
            }
        }
        ackGonder("Sifreli metin iletildi");
    }

    // Guvenli PDF: parca parca coz, sunucuya kaydet, alicinin anahtariyla yeniden sifrele
    private void sifreliPdfIsle() throws Exception {
        String gelenAd = sender.in.readUTF();
        String temizAd = new File(gelenAd).getName();
        File kayitDosyasi = new File(Server.DOSYA_KLASORU, System.currentTimeMillis() + "_sec_" + temizAd);

        if (!sender.secureMode || sender.aesKey == null) {
            hataGonder("Once guvenli handshake yapilmali");
            return;
        }

        receiver.waitHandshake(5000);
        boolean aliciGuvenli = receiver.secureMode && receiver.aesKey != null;
        long toplamByte = 0;

        System.out.println("[" + sender.name + " -> " + receiver.name + "] (Guvenli) PDF aliniyor: " + temizAd);

        synchronized (receiver.out) {
            if (aliciGuvenli) {
                receiver.out.writeUTF(Protocol.TYPE_ENC_PDF);
                receiver.out.writeUTF(temizAd);
            }

            try (FileOutputStream fos = new FileOutputStream(kayitDosyasi)) {
                while (true) {
                    int devam = sender.in.readInt();
                    if (devam == 0) {
                        if (aliciGuvenli) {
                            receiver.out.writeInt(0);
                            receiver.out.flush();
                        }
                        break;
                    }

                    byte[] iv = Protocol.readBytes(sender.in);
                    byte[] encChunk = Protocol.readBytes(sender.in);
                    byte[] plainChunk = ServerCrypto.decryptAes(encChunk, sender.aesKey, iv);

                    fos.write(plainChunk);
                    toplamByte += plainChunk.length;

                    if (aliciGuvenli) {
                        byte[] yeniIv = ServerCrypto.generateIv();
                        byte[] reEncChunk = ServerCrypto.encryptAes(plainChunk, receiver.aesKey, yeniIv);
                        receiver.out.writeInt(1);
                        Protocol.sendBytes(receiver.out, yeniIv);
                        Protocol.sendBytes(receiver.out, reEncChunk);
                    }
                }
            }
        }

        System.out.println("Cozulen PDF kaydedildi: " + kayitDosyasi.getPath() + " (" + toplamByte + " byte)");
        ackGonder("Sifreli PDF iletildi: " + temizAd);
    }

    private void ackGonder(String bilgi) throws IOException {
        synchronized (sender.out) {
            sender.out.writeUTF(Protocol.TYPE_ACK);
            sender.out.writeUTF(bilgi);
            sender.out.flush();
        }
    }

    private void hataGonder(String bilgi) throws IOException {
        synchronized (sender.out) {
            sender.out.writeUTF(Protocol.TYPE_ERROR);
            sender.out.writeUTF(bilgi);
            sender.out.flush();
        }
    }
}