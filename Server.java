import java.io.*;
import java.net.*;

public class Server {
    public static final String DOSYA_KLASORU = "sunucu_dosyalar";

    public static void main(String[] args) {
        // Gelen pdf dosyalari icin klasor olustur
        File klasor = new File(DOSYA_KLASORU);
        if (!klasor.exists()) {
            klasor.mkdirs();
        }

        try (ServerSocket serverSocket = new ServerSocket(Protocol.PORT)) {
            System.out.println("Sunucu baslatildi (Port: " + Protocol.PORT + "). Istemciler bekleniyor...");

            // 1. ve 2. istemci baglantilarini kabul et
            Socket client1 = serverSocket.accept();
            System.out.println("Client-1 baglandi -> IP: " + client1.getInetAddress().getHostAddress());

            Socket client2 = serverSocket.accept();
            System.out.println("Client-2 baglandi -> IP: " + client2.getInetAddress().getHostAddress());

            System.out.println("Iki istemci de baglandi. Guvensiz mod (Metin + PDF) aktif.");

            // Metin ve byte aktarimi icin streamleri ac
            DataInputStream in1 = new DataInputStream(client1.getInputStream());
            DataOutputStream out1 = new DataOutputStream(client1.getOutputStream());

            DataInputStream in2 = new DataInputStream(client2.getInputStream());
            DataOutputStream out2 = new DataOutputStream(client2.getOutputStream());

            // Her istemciyi ayri thread ile dinle
            new Thread(new ClientHandler(in1, out1, out2, "Client-1", "Client-2")).start();
            new Thread(new ClientHandler(in2, out2, out1, "Client-2", "Client-1")).start();

        } catch (IOException e) {
            System.out.println("Sunucu hatasi: " + e.getMessage());
        }
    }
}

class ClientHandler implements Runnable {
    private final DataInputStream senderIn;
    private final DataOutputStream senderOut;
    private final DataOutputStream receiverOut;
    private final String senderName;
    private final String receiverName;

    public ClientHandler(DataInputStream senderIn, DataOutputStream senderOut,
                         DataOutputStream receiverOut, String senderName, String receiverName) {
        this.senderIn = senderIn;
        this.senderOut = senderOut;
        this.receiverOut = receiverOut;
        this.senderName = senderName;
        this.receiverName = receiverName;
    }

    @Override
    public void run() {
        try {
            // Gelen mesaj tipine gore islem yap
            while (true) {
                String mesajTipi = senderIn.readUTF();

                if (Protocol.TYPE_TEXT.equals(mesajTipi)) {
                    metinIsle();
                } else if (Protocol.TYPE_PDF.equals(mesajTipi)) {
                    pdfIsle();
                } else if (Protocol.TYPE_EXIT.equals(mesajTipi)) {
                    System.out.println(senderName + " baglantiyi kapatti.");
                    break;
                } else {
                    System.out.println(senderName + " bilinmeyen tip gonderdi: " + mesajTipi);
                }
            }
        } catch (EOFException e) {
            System.out.println(senderName + " baglantisi sonlandi.");
        } catch (IOException e) {
            System.out.println(senderName + " baglantisi koptu: " + e.getMessage());
        }
    }

    private void metinIsle() throws IOException {
        String mesaj = senderIn.readUTF();
        System.out.println("[" + senderName + " -> " + receiverName + "] Metin: " + mesaj);

        // Metni aliciya ilet
        synchronized (receiverOut) {
            receiverOut.writeUTF(Protocol.TYPE_TEXT);
            receiverOut.writeUTF(mesaj);
            receiverOut.flush();
        }

        // Gonderene onay don
        ackGonder("Metin iletildi");
    }

    private void pdfIsle() throws IOException {
        String gelenAd = senderIn.readUTF();
        long dosyaBoyutu = senderIn.readLong();

        // Dosya yolunu temizle, sadece adini al
        String temizAd = new File(gelenAd).getName();
        File kayitDosyasi = new File(Server.DOSYA_KLASORU, System.currentTimeMillis() + "_" + temizAd);

        System.out.println("[" + senderName + " -> " + receiverName + "] PDF aliniyor: "
                + temizAd + " (" + dosyaBoyutu + " byte)");

        // Dosyayi sunucuya kaydet ve aliciya parca parca aktar
        synchronized (receiverOut) {
            receiverOut.writeUTF(Protocol.TYPE_PDF);
            receiverOut.writeUTF(temizAd);
            receiverOut.writeLong(dosyaBoyutu);

            try (FileOutputStream fos = new FileOutputStream(kayitDosyasi)) {
                byte[] buffer = new byte[Protocol.BUFFER_SIZE];
                long kalan = dosyaBoyutu;

                while (kalan > 0) {
                    int okunacak = (int) Math.min(buffer.length, kalan);
                    int okunan = senderIn.read(buffer, 0, okunacak);
                    if (okunan == -1) {
                        throw new EOFException("PDF aktarimi yarida kesildi");
                    }
                    fos.write(buffer, 0, okunan);
                    receiverOut.write(buffer, 0, okunan);
                    kalan -= okunan;
                }
                receiverOut.flush();
            }
        }

        System.out.println("PDF sunucuya kaydedildi: " + kayitDosyasi.getPath());
        ackGonder("PDF iletildi: " + temizAd);
    }

    private void ackGonder(String bilgi) throws IOException {
        synchronized (senderOut) {
            senderOut.writeUTF(Protocol.TYPE_ACK);
            senderOut.writeUTF(bilgi);
            senderOut.flush();
        }
    }
}