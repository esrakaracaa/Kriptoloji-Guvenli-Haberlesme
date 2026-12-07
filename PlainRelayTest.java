import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

public class PlainRelayTest {

    public static void main(String[] args) {
        KeyExchange keyExchange = new KeyExchange(KeyExchange.Method.NONE);
        byte[] key = keyExchange.generateSessionKey();
        AES aes = new AES(false, key);

        String sampleText = "Merhaba, bu guvensiz mod metin testidir.";
        byte[] textBytes = aes.textToBytes(sampleText);
        byte[] relayedTextBytes = aes.decrypt(aes.encrypt(textBytes));
        String receivedText = aes.bytesToText(relayedTextBytes);

        System.out.println("Metin eslesiyor mu: " + sampleText.equals(receivedText));
        System.out.println("Gelen metin: " + receivedText);

        if (args.length > 0) {
            Path inputPdf = Paths.get(args[0]);
            Path outputPdf = Paths.get("test_cikti_" + inputPdf.getFileName().toString());
            try {
                byte[] pdfBytes = Files.readAllBytes(inputPdf);
                byte[] relayedPdfBytes = aes.decrypt(aes.encrypt(pdfBytes));
                Files.write(outputPdf, relayedPdfBytes);

                System.out.println("Orijinal PDF byte: " + pdfBytes.length);
                System.out.println("Aktarilan PDF byte: " + relayedPdfBytes.length);
                System.out.println("Byte birebir ayni mi: " + Arrays.equals(pdfBytes, relayedPdfBytes));
                System.out.println("Cikti dosyasi: " + outputPdf.toAbsolutePath());
            } catch (IOException e) {
                System.out.println("PDF test hatasi: " + e.getMessage());
            }
        } else {
            System.out.println("PDF testi icin komut satirinda bir .pdf dosya yolu verebilirsin.");
        }
    }
}