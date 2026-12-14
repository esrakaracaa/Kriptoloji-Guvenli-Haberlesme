# Sunucu–İstemci Güvenli Haberleşme Projesi

**Karadeniz Teknik Üniversitesi — Of Teknoloji Fakültesi — Yazılım Mühendisliği Bölümü**  
**Ders:** Kriptoloji (2026–2027 Güz Dönemi)  
**Öğretim Üyesi:** Dr. Hakan Aydın  

**Grup Üyeleri:**
- Esra Karaca — 445849
- Sudenaz Koçak — 445900
- Zülal Çakır — 445871

---

## Proje Özeti
Bu proje, merkezi bir sunucu üzerinden iki istemcinin metin mesajı ve PDF dosyası paylaşabildiği, **güvensiz** ve **güvenli** çalışma modlarını destekleyen Java masaüstü uygulamasıdır. İstemciler birbirine doğrudan bağlanmaz; tüm trafik sunucu üzerinden yönlendirilir.

- **Güvensiz Mod (`PLAIN`):** Metin mesajları ve PDF dosyaları şifrelenmeden iletilir; Wireshark üzerinde içerik açıkça okunur.
- **Güvenli Mod (`SECURE`):** Her istemci ile sunucu arasında seçilen anahtar dağıtım yöntemiyle (**RSA-2048**, **Diffie-Hellman 2048**, **ECC / ECDH**, **Kyber / ML-KEM-768**) bağımsız bir 128-bit AES oturum anahtarı paylaşılır. Metin ve PDF parçaları kütüphanesiz kodlanan manuel **AES-128** ile şifrelenerek gönderilir; sunucu veriyi çözer (metni ekrana yazar, PDF'i kaydeder) ve diğer istemcinin kendi anahtarıyla yeniden şifreleyerek iletir.

---

## Proje Dosya Yapısı
```text
Kriptoloji-Guvenli-Haberlesme/
├── Protocol.java                           # Protokol komutları ve 4-byte uzunluk önekli çerçeveleme
├── Server.java                             # TCP 5000 sunucusu, istemci eşleştirme ve yönlendirme
├── ServerCrypto.java                       # Sunucu tarafı anahtar değişimi ve ölçüm loglama
├── Client.java                             # Konsol tabanlı istemci uygulaması
├── ClientGUI.java                          # Java Swing masaüstü istemci arayüzü
├── KeyExchange.java                        # RSA-2048, DH-2048, ECDH ve ML-KEM-768 (Kyber) implementasyonu
├── AES.java                                # Kütüphanesiz sıfırdan kodlanan manuel AES-128
├── CryptoBenchmarkAndVerify.java           # Manuel vs. kütüphaneli AES doğrulaması ve 10 ölçüm ortalaması
├── PlainRelayTest.java                     # Güvensiz mod otomatik yönlendirme testi
├── SecureRelayTest.java                    # 4 anahtar yöntemiyle güvenli mod otomatik testi
├── Kriptoloji_Guvenli_Haberlesme_Raporu.pdf # 6–10 sayfalık teknik proje raporu
├── wireshark/                              # Sunucu ve istemci Wireshark (.pcapng) paket kayıtları
│   ├── sunucu_guvensiz.pcapng
│   ├── sunucu_guvenli_rsa.pcapng
│   ├── istemci_guvensiz.pcapng
│   ├── istemci_guvenli.pcapng
│   ├── istemci2_güvensiz.pcapng
│   └── istemci2_guvenli.pcapng
└── README.md
```

---

## Görev Dağılımı
| Üye | Öğrenci No | Sorumluluk Alanı | Ana Dosyalar |
| :--- | :---: | :--- | :--- |
| **Esra Karaca** | 445849 | Sunucu + Protokol + Güvenli Yönlendirme + Sunucu Wireshark | `Protocol.java`, `ServerCrypto.java`, `Server.java`, `SecureRelayTest.java`, `wireshark/sunucu_*.pcapng` |
| **Sudenaz Koçak** | 445900 | Masaüstü İstemci Arayüzü (Swing GUI) + Metin/PDF Gönderimi + İstemci-1 Wireshark | `Client.java`, `ClientGUI.java`, `PlainRelayTest.java`, `wireshark/istemci_*.pcapng` |
| **Zülal Çakır** | 445871 | Anahtar Dağıtım Yöntemleri + Manuel AES-128 + Benchmark + İstemci-2 Wireshark | `AES.java`, `KeyExchange.java`, `CryptoBenchmarkAndVerify.java`, `wireshark/istemci2_*.pcapng` |

*(Teknik PDF raporu ve paket analizleri grupça ortak olarak hazırlanmıştır.)*

---

## Gereksinimler
- **Java Development Kit (JDK):** JDK 24 veya üzeri (`ML-KEM-768` / Kyber desteği harici `.jar` kütüphanesi gerektirmeden yerleşik olarak gelir).
- **Ağ Analizi:** Wireshark ve Npcap.
- **Ağ Ayarı:** Sunucu ve istemci bilgisayarları aynı yerel ağda (veya Radmin VPN gibi bir sanal ağda) olmalı ve sunucu bilgisayarında **TCP `5000`** portu gelen bağlantılara (Windows Güvenlik Duvarı Inbound Rule) açık olmalıdır.

---

## Hangi Bilgisayarda Hangi Program Çalıştırılır?
| Bilgisayar | Çalıştırılan Program | Görevi |
| :--- | :--- | :--- |
| **Bilgisayar 1 (Sunucu)** | `java Server` | TCP `5000` portunu dinler, anahtar değişimini ve mesaj/PDF yönlendirmesini yapar, gelen PDF'leri `sunucu_dosyalar/` klasörüne ve oturum ölçümlerini `olcum_loglari.csv` dosyasına kaydeder. |
| **Bilgisayar 2 ve 3 (İstemciler)** | `java ClientGUI` veya `java Client` | Sunucu bilgisayarının yerel ağ / VPN IPv4 adresine ve `5000` portuna bağlanarak metin ve PDF gönderir/alır. |

*(Tek bilgisayarda yerel test yapılırken sunucu adresi olarak `127.0.0.1` kullanılır.)*

---

## Kurulum, Derleme ve Çalıştırma

### 1. Depoyu Klonlama
```bash
git clone [https://github.com/esrakaracaa/Kriptoloji-Guvenli-Haberlesme.git](https://github.com/esrakaracaa/Kriptoloji-Guvenli-Haberlesme.git)
cd Kriptoloji-Guvenli-Haberlesme
```

### 2. Derleme
Harici bağımlılık olmadığı için tüm sınıflar tek komutla derlenir:
```bash
javac *.java
```

### 3. Bilgisayar 1'de Sunucuyu Başlatma
```bash
java Server
```
Sunucu `5000` portunda 2 istemci beklemeye başlar. Birden fazla ağ bağdaştırıcısı (ör. VirtualBox sanal ağı) varsa istemcilere `ipconfig` çıktısındaki aktif **Wi-Fi** veya **Radmin VPN** IPv4 adresi verilmelidir.

### 4. İstemcileri Başlatma
Masaüstü arayüzü ile bağlanmak için iki ayrı pencerede (veya iki ayrı istemci bilgisayarında) şu komutu çalıştırın:
```bash
java ClientGUI
```
*(İsteğe bağlı olarak konsol istemcisi `java Client` ile de başlatılabilir.)*

### 5. Otomatik Protokol Testleri (Güvensiz ve Güvenli Mod)
Sunucu çalışırken ayrı bir terminalde uçtan uca yönlendirme testlerini çalıştırmak için:
```bash
java PlainRelayTest
java SecureRelayTest
```
Canlı soket oturumlarına ait süre ve paket boyutu ölçümleri sunucu konsoluna ve `olcum_loglari.csv` dosyasına yazılır.

### 6. Manuel AES-128 Doğrulaması ve 10 Ölçüm Benchmark Testi
Kütüphanesiz kodlanan `AES.java` ile Java kütüphanesi (`javax.crypto`) çıktılarının aynı girdiyle karşılaştırmasını ve dört anahtar dağıtım yönteminin 10 ölçüm ortalamasını almak için:
```bash
java CryptoBenchmarkAndVerify
```

**Elde Edilen Benchmark Sonuçları (10 Ölçüm Ortalaması):**

| Yöntem | Anahtar Üretme (ms) | Anahtar Değişimi (ms) | Paket Boyutu (byte) |
| :--- | :---: | :---: | :---: |
| **RSA-2048** | 102.475 | 2.274 | 550 |
| **DH-2048** | 0.897 | 0.872 | 1113 |
| **ECC (ECDH)** | 0.919 | 3.257 | 182 |
| **Kyber (ML-KEM-768)** | 0.852 | 2.438 | 2294 |

*(Not: Canlı TCP soket oturumlarında 4-byte uzunluk öneki çerçevelemesi nedeniyle iki yönlü toplam paket boyutları +8 byte farkla 558, 1121, 190 ve 2302 byte olarak gözlemlenmektedir.)*

- **Manuel AES-128 Doğrulama Sonucu:** Aynı düz metin, 128-bit anahtar, çalışma modu, IV ve padding ile manuel AES ve kütüphaneli AES çıktıları birebir eşleşmektedir (`Sifreli cikti birebir ayni mi: true`, `Cozulen metin ayni mi: true`, ilk 16 byte hex: `42FF03D9700E9F780A1EE8CA18358C6E`).

---

## Haberleşme Protokolü Özeti
1. **Oturum Başlatma (`HELLO`):** İstemci sırasıyla `HELLO`, çalışma modu (`PLAIN` veya `SECURE`) ve güvenli moddaysa yöntem adını (`RSA`, `DH`, `ECDH`, `KYBER`) gönderir.
2. **Anahtar Değişimi:** Sunucu açık anahtarını gönderir; istemci yönteme göre şifreli AES anahtarını, açık değerini veya ML-KEM kapsülünü döner. Sunucu `HANDSHAKE_OK` ile oturumu onaylar.
3. **Veri Aktarımı:**
   - **Güvensiz mod:** `TEXT` (düz metin) ve `PDF` (dosya adı, boyut, ham byte verisi).
   - **Güvenli mod:** `ENC_TEXT` (`IV` + AES-128 şifreli veri) ve `ENC_PDF` (dosya adı + `1`/`0` devam/bitiş bayraklı parçalar halinde `IV` + şifreli blok).
4. **Onay ve Kapanış:** Her iletim sonrası gönderene `ACK` döner; oturum `EXIT` ile sonlandırılır.

---

## Wireshark Paket Analizi Kayıtları
Sunucu ve iki istemci bilgisayarından alınan `.pcapng` kayıtları `wireshark/` klasöründe yer almaktadır:

| Dosya | Taraf | Mod ve İçerik |
| :--- | :---: | :--- |
| `wireshark/sunucu_guvensiz.pcapng` | Sunucu | Güvensiz mod (`PLAIN`) düz metin ve `ACK` trafiği (`tcp.port == 5000`) |
| `wireshark/sunucu_guvenli_rsa.pcapng` | Sunucu | Güvenli mod (`SECURE`) RSA-2048 / DH-2048 el sıkışma ve AES-128 şifreli mesaj trafiği |
| `wireshark/istemci_guvensiz.pcapng` | İstemci-1 | Güvensiz mod (`PLAIN`) istemci tarafı paket kaydı |
| `wireshark/istemci_guvenli.pcapng` | İstemci-1 | Güvenli mod (`SECURE`) istemci tarafı şifreli trafik kaydı |
| `wireshark/istemci2_güvensiz.pcapng` | İstemci-2 | Güvensiz mod (`PLAIN`) ikinci istemci paket kaydı |
| `wireshark/istemci2_guvenli.pcapng` | İstemci-2 | Güvenli mod (`SECURE`) ikinci istemci şifreli trafik kaydı |