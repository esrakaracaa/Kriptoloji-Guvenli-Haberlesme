import java.io.*;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Scanner;

public class Client {
    private static final String SERVER_IP = "localhost"; // Farklı PC ise sunucunun IP'si yazılır

    public static void main(String[] args) {
        try (Socket socket = new Socket(SERVER_IP, Protocol.PORT);
             DataInputStream in = new DataInputStream(socket.getInputStream());
             DataOutputStream out = new DataOutputStream(socket.getOutputStream());
             Scanner scanner = new Scanner(System.in)) {

            System.out.println("Sunucuya bağlanıldı (" + SERVER_IP + ":" + Protocol.PORT + ")");
            System.out.println("Metin göndermek için yazıp Enter'a basın.");
            System.out.println("PDF göndermek için: /pdf C:\\dosya\\yolu\\ornek.pdf");
            System.out.println("Çıkmak için: /cikis");
            System.out.println("--------------------------------------------------");

            // Sunucudan gelen metin, PDF ve ACK mesajlarını dinleyen thread
            Thread dinleyici = new Thread(() -> {
                try {
                    while (true) {
                        String tip = in.readUTF();

                        if (Protocol.TYPE_TEXT.equals(tip)) {
                            String gelenMesaj = in.readUTF();
                            System.out.println("\n[Karşı Taraf]: " + gelenMesaj);

                        } else if (Protocol.TYPE_PDF.equals(tip)) {
                            pdfAl(in);

                        } else if (Protocol.TYPE_ACK.equals(tip)) {
                            String onay = in.readUTF();
                            System.out.println("\n[Sistem Onayı]: " + onay);

                        } else if (Protocol.TYPE_EXIT.equals(tip)) {
                            System.out.println("\nBağlantı sonlandırıldı.");
                            break;
                        }
                    }
                } catch (IOException e) {
                    System.out.println("\nSunucu bağlantısı koptu.");
                }
            });
            dinleyici.setDaemon(true);
            dinleyici.start();

            // Klavyeden veri alıp sunucuya gönderen döngü
            while (true) {
                String girdi = scanner.nextLine();

                if (girdi.equalsIgnoreCase("/cikis")) {
                    out.writeUTF(Protocol.TYPE_EXIT);
                    out.flush();
                    break;
                }

                if (girdi.startsWith("/pdf ")) {
                    String dosyaYolu = girdi.substring(5).trim().replace("\"", "");
                    pdfGonder(out, dosyaYolu);
                } else if (!girdi.trim().isEmpty()) {
                    out.writeUTF(Protocol.TYPE_TEXT);
                    out.writeUTF(girdi);
                    out.flush();
                }
            }

        } catch (IOException e) {
            System.out.println("Sunucuya bağlanılamadı: " + e.getMessage());
        }
    }

    // PDF dosyasını Protocol.BUFFER_SIZE (4096 byte) parçalar halinde gönderir
    private static void pdfGonder(DataOutputStream out, String dosyaYolu) {
        File dosya = new File(dosyaYolu);
        if (!dosya.exists() || !dosya.isFile()) {
            System.out.println("Hata: Dosya bulunamadı -> " + dosyaYolu);
            return;
        }
        if (!dosya.getName().toLowerCase().endsWith(".pdf")) {
            System.out.println("Hata: Sadece .pdf dosyası gönderilebilir.");
            return;
        }

        try (FileInputStream fis = new FileInputStream(dosya)) {
            out.writeUTF(Protocol.TYPE_PDF);
            out.writeUTF(dosya.getName());
            out.writeLong(dosya.length());

            byte[] buffer = new byte[Protocol.BUFFER_SIZE];
            int okunan;
            while ((okunan = fis.read(buffer)) != -1) {
                out.write(buffer, 0, okunan);
            }
            out.flush();

            System.out.println("[PDF Gönderildi]: " + dosya.getName() + " (" + dosya.length() + " byte)");
        } catch (IOException e) {
            System.out.println("PDF gönderme hatası: " + e.getMessage());
        }
    }

    // Gelen PDF dosyasını 'gelen_dosyalar' klasörüne kaydeder
    private static void pdfAl(DataInputStream in) throws IOException {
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

        System.out.println("\n[PDF Alındı]: " + dosyaAdi + " -> " + hedefDosya.toAbsolutePath());
    }
}