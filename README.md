## Proje Özeti
Bu proje, Karadeniz Teknik Üniversitesi Of Teknoloji Fakültesi Yazılım Mühendisliği Kriptoloji dersi kapsamında geliştirilen **Sunucu-İstemci tabanlı Güvenli Haberleşme** Java masaüstü uygulamasıdır.

* **Güvensiz Mod (`PLAIN`):** Metin mesajları ve PDF dosyaları şifrelenmeden iletilir; Wireshark üzerinde içerik açıkça gözlemlenir.
* **Güvenli Mod (`SECURE`):** İstemci ile sunucu arasında seçilen anahtar dağıtım yöntemiyle (**RSA-2048**, **Diffie-Hellman 2048**, **ECC / ECDH**, **Kyber / ML-KEM-768**) 128-bit AES oturum anahtarı paylaşılır. Metin ve PDF parçaları bu anahtarla şifrelenerek gönderilir; sunucu veriyi çözer (metni ekrana yazar, PDF'i kaydeder) ve diğer istemcinin kendi anahtarıyla yeniden şifreleyerek iletir.

## Görev Dağılımı
| Üye | Sorumluluk Alanı | Ana Dosyalar |
| :--- | :--- | :--- |
| Esra Karaca | Sunucu + Protokol + Güvenli Yönlendirme | `Protocol.java`, `ServerCrypto.java`, `Server.java`, `SecureRelayTest.java` |
| Sudenaz Koçak | İstemci Arayüzü + Metin ve PDF Gönderimi | `Client.java`, `ClientGUI.java`, `PlainRelayTest.java` |
| Zülal Çakır | Anahtar Dağıtım Yöntemleri + Manuel AES | `AES.java`, `KeyExchange.java` |

*(Wireshark paket yakalama analizleri ve teknik rapor grupça paylaşılmaktadır.)*

## Gereksinimler
* **Java Development Kit (JDK):** JDK 24 veya üzeri (`ML-KEM-768` / Kyber desteği harici kütüphane gerektirmeden yerleşik gelir).
* **Ağ Analizi:** Wireshark ve Npcap (Loopback desteği ile).
* **Ağ Ayarı:** İki bilgisayar aynı yerel ağda (veya Radmin VPN gibi bir sanal ağda) olmalı ve sunucu bilgisayarında TCP `5000` portu gelen bağlantılara açık olmalıdır.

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
İki ayrı terminalde istemci arayüzünü (veya konsol istemcisini) çalıştırıp Bilgisayar 1'in IP adresine bağlanın:
```bash
java ClientGUI
```

### 5. Otomatik Protokol Testi (4 Anahtar Yöntemi)
Sunucu çalışırken ayrı bir terminalde RSA, DH, ECDH ve Kyber ile şifreli metin ve PDF aktarımını test etmek için:
```bash
java SecureRelayTest
```
Ölçüm sonuçları (anahtar üretme süresi, değişim süresi ve paket boyutu) sunucu konsoluna ve `olcum_loglari.csv` dosyasına kaydedilir.

## Haberleşme Protokolü Özeti
1. **Oturum Başlatma (`HELLO`):** İstemci sırasıyla `HELLO`, çalışma modu (`PLAIN` veya `SECURE`) ve güvenli moddaysa yöntem adını (`RSA`, `DH`, `ECDH`, `KYBER`) gönderir.
2. **Anahtar Değişimi:** Sunucu açık anahtarını gönderir; istemci yönteme göre şifreli AES anahtarını, açık değerini veya ML-KEM kapsülünü döner. Sunucu `HANDSHAKE_OK` ile oturumu onaylar.
3. **Veri Aktarımı:**
   * Güvensiz mod: `TEXT` (metin) ve `PDF` (dosya adı, boyut, byte verisi).
   * Güvenli mod: `ENC_TEXT` (`IV` + şifreli veri) ve `ENC_PDF` (dosya adı + `1`/`0` işaretli parçalar halinde `IV` + şifreli blok).
4. **Onay ve Kapanış:** Her iletim sonrası gönderene `ACK` döner; oturum `EXIT` ile kapatılır.