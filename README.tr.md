![RideDeck · Gün batımında virajlı bir yol](https://raw.githubusercontent.com/yigitbuyukeren/yigitbuyukeren/f491e9c452f4cb57c9d64816d7b3a103a3c1ad79/assets/ridedeck.webp)

<p align="center">
  <a href="README.md" lang="en">English</a> · <strong>Türkçe</strong> &nbsp; / &nbsp;
  <a href="https://github.com/yigitbuyukeren/ridedeck/releases/latest"><strong>APK’yı indir</strong></a> ·
  <a href="docs/ARCHITECTURE.md">Mimari</a> · <a href="CONTRIBUTING.md">Katkıda bulun</a>
</p>

**RideDeck, Android için bir sürüş paneli.** Sıradaki dönüşü, GPS hızını ve müzik kontrollerini tek yatay ekranda gösterir. Telefonunu veya tabletini araca sabitle, hedefini seç ve Türkçe ya da İngilizce sesli yönlendirmeyi takip et.

RideDeck, Android çalıştıran uyumlu araç ekranlarında da kullanılabilir. Rota hesabında tek otomobil profili kullanır. CarPlay veya Android Auto entegrasyonu yoktur. Hesap açman gerekmez. Reklam ve kullanım analizi yoktur.

## İlk yolculuğun

1. **Uygulamayı kur.** Android 8.0 veya üzeri yüklü, ARM işlemcili cihazında [GitHub sürümlerini](https://github.com/yigitbuyukeren/ridedeck/releases/latest) aç ve imzalı APK’yı indir. SHA-256 doğrulama değerini ve güncelleme adımlarını [0.8.0 sürüm notlarında](https://github.com/yigitbuyukeren/ridedeck/releases/tag/v0.8.0) bulabilirsin.
2. **Ayarları park hâlindeyken yap.** Cihazı yatay konumda sabitle. Hız göstergesi ve navigasyon için hassas konuma izin ver. **Sürüşe hazır mı?** panelinden GPS, ağ, harita, ses ve izinleri kontrol et.
3. **Hedefini seç.** Bir yer ara veya favorilerinden birine dokun. Ücretli yollardan ya da otoyollardan kaçınmayı seçebilirsin. RideDeck bu tercihleri hatırlar.

## Benzinliğe uğramak kaç dakika ekler?

Navigasyon açıkken güvenli bir yerde dur. Yol üzerindeki bir istasyonu seç ve **Sapmayı hesapla** düğmesine dokun. Rotayı değiştirmeden önce tahmini ek süreyi ve mesafeyi gör. İstasyonu ara durak olarak eklersen vardığında **Yola devam** düğmesiyle asıl hedefine dönebilirsin.

| Yolculuk sırasında | Panelde ne görürsün? |
| --- | --- |
| Dönüş yaklaşırken | Küçük haritada sıradaki dönüş ve tahmini varış saati görünür. Sesli yönlendirme, mesajların okunmasından önce gelir. |
| Dönüşü kaçırdığında | RideDeck internet üzerinden yeni rota ister. İstek başarısız olursa önceki rota ekranda kalır. |
| Koşullar değiştiğinde | Gündüz ve gece temaları otomatik değişir. Hareket hâlinde ayarlar, arama kutusu ve telefon tuş takımı kilitlenir. |
| Park ettiğinde | **Yolculuk geçmişi** hareket süresini ve toplam süreyi ayrı gösterir. GPS sinyalinin kesildiği yerlerde iz çizgisi boş bırakılır. |

## İzinler ve gizlilik

Başlangıçta konum izni yeterli. Müzik kontrolü veya mesajların sesli okunması için bildirim erişimi verebilirsin. Rehber ve arama özellikleri ayrı izinler ister. Bazı işlevler için RideDeck’i varsayılan telefon uygulaması seçmen gerekir.

Yolculuk geçmişi ve kayıtlı yerler cihazda saklanır. Harita istekleri, arama metinleri, rota noktaları ve konuma dayalı sorgular üçüncü taraf hizmetlere gider. İstanbul geneli trafik endeksini istediğinde İBB’ye koordinat içermeyen bir sorgu gönderilir. Bu hizmetler IP adresini görebilir. RideDeck, MapLibre, OpenStreetMap verileri, OpenFreeMap, Nominatim ve Valhalla kullanır. [Veri kaynakları ve lisanslar](NOTICE)

**İnternet yokken** harita yüklenmese bile kayıtlı GPS izini görebilirsin. Rota hesaplamak veya rotayı yenilemek için internet gerekir. Önceden indirilmiş bölgeler korunur. Yeni harita indirmeleri şimdilik kapalıdır.

> [!WARNING]
> **SOS deneyseldir ve varsayılan olarak kapalıdır.** Olası bir kazadan sonra iptal edebileceğin geri sayım bittiğinde RideDeck, seçtiğin en fazla üç kişiye SMS göndermeyi dener. Konum varsa mesaja ekler. SMS izni ve çalışan bir SIM gerekir. Algılama ve mesaj teslimi gerçek sürüşte doğrulanmadı. Acil durum hizmetleri yerine SOS’a güvenme.

## Geliştirme sürümündeki yenilikler

Yenilenen panel ve aşağıdaki özellikler henüz [0.8.0 APK’sında](https://github.com/yigitbuyukeren/ridedeck/releases/tag/v0.8.0) yer almıyor.

- Yönlendirme sırasında dönüş ve varış bilgileri geniş haritada görünür. Hedefi değiştirmek için dur, haritaya uzun bas ve seçimini onayla.
- GPS takibi ve yolculuk kaydı ayrı gösterilir. Geçmiş ekranında kısa bir sürüşün neden kaydedilmediğini görebilirsin.
- **Ayarlar → Genel → Park yerim** bölümünde tek bir konumu elle saklayabilir veya silebilirsin. **Araca rota** seçeneği konumu rota hizmetine gönderir.

## Kaynak koddan derleme

JDK 17 ve [uygulamanın derleme ayarlarında](app/build.gradle.kts) belirtilen Android SDK Platform 37.2’yi kullan. SDK yolunu Android Studio’da tanımla veya `ANDROID_HOME` değişkenini ayarla. Gradle wrapper depoda hazır. Harita için API anahtarı gerekmez.

```sh
git clone https://github.com/yigitbuyukeren/ridedeck.git
cd ridedeck
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Windows’ta `.\gradlew.bat` kullan. Debug APK’sı `app/build/outputs/apk/debug/app-debug.apk` yolunda oluşur. Debug sürümü x86_64 emülatörleri de destekler. Yayın APK’sı ARM64 ve ARMv7 içindir.

## Proje rehberi

- [Ayrıntılı özellikler](docs/FEATURES-REFERENCE.md) · [Geliştirme durumu](docs/STATUS.md) · [Yayın hazırlığı](docs/RELEASE_READINESS.md)
- [Destek](SUPPORT.md) · [Çeviri rehberi](docs/TRANSLATING.md) · [Güvenlik sorununu gizli bildir](SECURITY.md)

[Apache Lisansı 2.0](LICENSE) · Harita verileri © [OpenStreetMap katkıcıları](https://www.openstreetmap.org/copyright)
