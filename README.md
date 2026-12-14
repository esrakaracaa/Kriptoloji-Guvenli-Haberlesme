## Proje Özeti
Bu proje, Karadeniz Teknik Üniversitesi Of Teknoloji Fakültesi Yazılım Mühendisliği Kriptoloji dersi kapsamında geliştirilen **Sunucu-İstemci tabanlı Güvenli Haberleşme** Java masaüstü uygulamasıdır.

- **Güvensiz Mod (`PLAIN`):** Metin mesajları ve PDF dosyaları şifrelenmeden iletilir; Wireshark üzerinde içerik açıkça gözlemlenir.
- **Güvenli Mod (`SECURE`):** İstemci ile sunucu arasında seçilen anahtar dağıtım yöntemiyle (**RSA-2048**, **Diffie-Hellman 2048**, **ECC / ECDH**, **Kyber / ML-KEM-768**) 128-bit AES oturum anahtarı paylaşılır. Metin ve PDF parçaları bu anahtarla AES-128 ile şifrelenerek gönderilir; sunucu veriyi çözer (metni ekrana yazar, PDF'i kaydeder) ve diğer istemcinin kendi anahtarıyla yeniden şifreleyerek iletir.

## Görev Dağılımı
| Üye | Sorumluluk Alanı | Ana Dosyalar |
| :--- | :--- | :--- |
| Esra Karaca | Sunucu + Protokol + Güvenli Yönlendirme | `Protocol.java`, `ServerCrypto.java`, `Server.java`, `SecureRelayTest.java` |
| Sudenaz Koçak | İstemci Arayüzü + Metin ve PDF Gönderimi | `Client.java`, `ClientGUI.java`, `PlainRelayTest.java` |
| Zülal Çakır | Anahtar Dağıtım Yöntemleri + Manuel AES + Benchmark | `AES.java`, `KeyExchange.java`, `CryptoBenchmarkAndVerify.java` |

*(Wireshark paket yakalama analizleri ve teknik rapor grupça paylaşılmaktadır.)*

## Gereksinimler
- **Java Development Kit (JDK):** JDK 24 veya üzeri (`ML-KEM-768` / Kyber desteği harici kütüphane gerektirmeden yerleşik gelir).
- **Ağ Analizi:** Wireshark ve Npcap (Loopback desteği ile).
- **Ağ Ayarı:** İki bilgisayar aynı yerel ağda (veya Radmin VPN gibi bir sanal ağda) olmalı ve sunucu bilgisayarında TCP `5000` portu gelen bağlantılara açık olmalıdır.

## Hangi Bilgisayarda Hangi Program Çalıştırılır?
İstemciler birbirine doğrudan bağlanmaz; tüm trafik sunucu üzerinden akar.

| Bilgisayar | Çalıştırılan Program | Görevi |
| :--- | :--- | :--- |
| **Bilgisayar 1 (Sunucu)** | `java Server` | TCP `5000` portunu dinler, açılışta kendi IPv4 adresini ekrana yazar, anahtar değişimini ve mesaj/PDF yönlendirmesini yapar, gelen PDF'leri `sunucu_dosyalar/` klasörüne kaydeder. |
| **Bilgisayar 2 (İstemciler)** | `java ClientGUI` veya `java Client` (2 ayrı pencere) | Bilgisayar 1'in konsolda yazan IPv4 adresine ve `5000` portuna bağlanarak metin ve PDF gönderir/alır. |

*(Tek bilgisayarda yerel test yapılırken sunucu adresi olarak `127.0.0.1` kullanılır.)*

## Kurulum, Derleme ve Çalıştırma

### 1. Depoyu Klonlama
```bash
git clone [https://github.com/esrakaracaa/Kriptoloji-Guvenli-Haberlesme.git](https://github.com/esrakaracaa/Kriptoloji-Guvenli-Haberlesme.git)
cd Kriptoloji-Guvenli-Haberlesme
```

### 2. Derleme
```bash
javac *.java
```

### 3. Bilgisayar 1'de Sunucuyu Başlatma
```bash
java Server
```
Terminalde görünen `IP: x.x.x.x | Port: 5000` bilgisini not alın.

### 4. Bilgisayar 2'de İstemcileri Başlatma
İki ayrı terminalde masaüstü istemci arayüzünü (veya konsol istemcisini) çalıştırıp Bilgisayar 1'in IP adresine ve `5000` portuna bağlanın:
```bash
java ClientGUI
```

### 5. Otomatik Protokol Testi (4 Anahtar Yöntemi)
Sunucu çalışırken ayrı bir terminalde RSA, DH, ECDH ve Kyber ile şifreli metin ve PDF aktarımını uçtan uca test etmek için:
```bash
java SecureRelayTest
```
Ağ üzerinden yapılan oturum ölçümleri sunucu konsoluna ve `olcum_loglari.csv` dosyasına kaydedilir.

### 6. Manuel AES Doğrulaması ve 10 Ölçüm Benchmark Testi
Kütüphanesiz kodlanan manuel AES-128 ile Java kütüphanesi (`javax.crypto`) çıktılarının aynı girdiyle karşılaştırmasını ve dört anahtar dağıtım yönteminin 10 ölçüm ortalamasını almak için:
```bash
java CryptoBenchmarkAndVerify
```

**Örnek Benchmark Çıktısı (10 Ölçüm Ortalaması):**

| Yöntem | Anahtar Üretme (ms) | Anahtar Değişimi (ms) | Paket Boyutu (byte) |
| :--- | :---: | :---: | :---: |
| RSA-2048 | 102.475 | 2.274 | 550 |
| DH-2048 | 0.897 | 0.872 | 1113 |
| ECC (ECDH) | 0.919 | 3.257 | 182 |
| Kyber (ML-KEM-768) | 0.852 | 2.438 | 2294 |

* **Manuel AES-128 Doğrulama Sonucu:** Aynı girdi, anahtar, çalışma modu, IV ve padding ile manuel AES ve kütüphaneli AES çıktıları birebir eşleşmektedir (`42FF03D9700E9F780A1EE8CA18358C6E`).

## Haberleşme Protokolü Özeti
1. **Oturum Başlatma (`HELLO`):** İstemci sırasıyla `HELLO`, çalışma modu (`PLAIN` veya `SECURE`) ve güvenli moddaysa yöntem adını (`RSA`, `DH`, `ECDH`, `KYBER`) gönderir.
2. **Anahtar Değişimi:** Sunucu açık anahtarını gönderir; istemci yönteme göre şifreli AES anahtarını, açık değerini veya ML-KEM kapsülünü döner. Sunucu `HANDSHAKE_OK` ile oturumu onaylar.
3. **Veri Aktarımı:**
   - Güvensiz mod: `TEXT` (metin) ve `PDF` (dosya adı, boyut, byte verisi).
   - Güvenli mod: `ENC_TEXT` (`IV` + şifreli veri) ve `ENC_PDF` (dosya adı + `1`/`0` işaretli parçalar halinde `IV` + şifreli blok).
4. **Onay ve Kapanış:** Her iletim sonrası gönderene `ACK` döner; oturum `EXIT` ile kapatılır.

## Wireshark Paket Analizi Kayıtları
Ağ trafiği `tcp.port == 5000` filtresiyle ayıklanarak `wireshark/` klasörü altına kaydedilmiştir:
- `wireshark/sunucu_guvensiz.pcapng`: Güvensiz modda düz metin ve protokol etiketlerinin açıkça okunduğu sunucu kaydı.
- `wireshark/sunucu_guvenli_rsa.pcapng`: Güvenli modda (RSA ve DH oturumları) el sıkışma ve AES-128 ile şifrelenmiş veri trafiğini gösteren sunucu kaydı.