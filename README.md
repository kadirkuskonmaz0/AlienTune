<div align="center">

# AlienTune

**FPV Drone'lar için Fizik Tabanlı PID Tuning, Blackbox Analiz & Saha Servis İstasyonu**

![Version](https://img.shields.io/badge/version-v0.1.0--beta-black?style=flat-square)
![Java](https://img.shields.io/badge/Java-JavaFX-2F2F2F?style=flat-square)
![Maven](https://img.shields.io/badge/build-Maven-1F1F1F?style=flat-square)
![Status](https://img.shields.io/badge/status-Beta-4A4A4A?style=flat-square)

*Sadece sayı tahmin etmek yerine; atalet momenti, Steiner kütle merkezi (CoG), faz marjı kontrol teorisi ve Blackbox verisiyle gerçek mühendislik tabanlı ayar.*

</div>

---

## Öne Çıkan Özellikler

* **Fizik & Kontrol Teorisi Motoru**
  * Roll/Pitch/Yaw atalet momenti ($I_{xx}, I_{yy}, I_{zz}$) hesabı
  * **Steiner (Paralel Eksen) Teoremi** ile batarya ve kamera dikey (Z ekseni) kütle merkezi katkısı
  * Aktüatör/filtre gecikmesi, faz marjı ($\phi_m$) ve Betaflight iç ölçekleme sabitleri
  * **Gelişmiş Parametre Override Paneli** ile tüm teorik/fiziksel değerlere doğrudan müdahale imkânı
* **Sürekli Uçuş Hissi (Continuous Flight Feel)**
  * *Smooth / Freestyle / Race* hazır ön ayarları (preset)
  * 3 ortogonal kontrol katsayısı: **Tepki Keskinliği ($s$)**, **Sönümleme/Yumuşaklık ($d$)**, **Kilitlenme/Otorite ($t$)**
  * Fizik/Blackbox tabanı ile kullanıcı tercihini harmanlayan **Ağırlık ($w$)** slider'ı
* **1000 Adımlık Sayısal Step Response Simülasyonu**
  * $dt = 0.0005\text{ s}$ (2 kHz) ayrık zamanda çalışan canlı PID döngüsü
  * **Rise Time**, **Overshoot (%)** ve **Settling Time** metrikleri
  * Canlı P / I / D bileşen görünümü
* **Blackbox CSV, FFT & System ID**
  * JTransforms tabanlı **FFT gürültü spektrumu** analizi
  * Least Squares **System ID** ile uçuş kaydından gerçek sistem dinamiği çıkarma
* **Canlı Seri Port (USB/COM), Yedekleme & Blueprint Arayüz**
  * `jSerialComm` ile doğrudan uçuş kontrolcüsüne bağlanma, karttan okuma (`OKU`), canlı bağlantı rozeti ve CLI/karta yazma
  * Tek dosya `.alientune.json` **Yedekle (Export) / Yedekten Yükle (Import)** sistemi
  * `pnputil` tabanlı Windows **DFU sürücü onarım** aracı
  * Çerçevesiz siyah tema, canlı **Üstten & Yandan Görünüm CoG Blueprint** şemaları

---

## Teknoloji Yığını

* **Dil & Arayüz:** Java, JavaFX (Frameless Dark Theme, Custom Canvas)
* **Derleme:** Maven
* **Kütüphaneler:** Jackson (JSON), `jSerialComm` (USB/COM), JTransforms (FFT)

---

## Kurulum ve Çalıştırma

### Gereksinimler
* **JDK 21+** (Windows üzerinde `jSerialComm` native erişimi için `--enable-native-access` destekli)
* **Maven 3.8+**

### Kaynak Koddan Çalıştırma
```bash
git clone [https://github.com/kadirkuskonmaz0/AlienTune.git](https://github.com/kadirkuskonmaz0/AlienTune.git)
cd AlienTune
mvn clean javafx:run
