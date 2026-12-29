# Proje durumu

Güncel kurallar kökteki `AGENTS.md`, saha/yayın kapıları [RELEASE_READINESS.md](RELEASE_READINESS.md) içindedir. Aşağıdaki tarihli kayıtlar yeniden çalıştırılmış test sonucu değildir.

**Son güncelleme:** 2026-12-30

## Güncel özet

- **Sürüm ve yayın:** `versionName 0.8.0`, `versionCode 10` (`app/build.gradle.kts`); imzalı `v0.8.0` kararlı (prerelease değil) GitHub sürümü 2026-12-21'de yayımlandı. Release imzası `0.6.x`/`0.7.x` ile aynıdır (`0.5.0` ve öncesinden geçiş için kaldırıp kurma gerekir).
- **Son yayın doğrulaması (21 Aralık 2026 — `v0.8.0`):** Debug + release JVM **866/866 PASS** (toplam 1.732, 0 hata/atlama), `lintDebug`/`lintRelease` **0 hata** (87/88 uyarı), `assembleRelease` + `bundleRelease` + `assembleDebugAndroidTest` **PASS**, `apksigner` imza, 16 KB ELF/zipalign, ARM-only ABI, probe asset ve fastlane metadata **PASS**. Full CI x86_64 API 35 instrumentation **209 test, 0 hata** (`87fddfb`, uygulama kodu `v0.8.0` ile aynı; etiket koşusu aralıklı kırmızıydı, ayrıntı [RELEASE_READINESS.md](RELEASE_READINESS.md)).
- **Ürün kapsamı:** Tek genel araç profili `VehicleProfile.AUTO` kullanılır (Valhalla `auto` costing, 240 km/sa gösterge üst sınırı, 5,0 g kaza darbesi eşiği, 30 km/sa hareket eşiği, `crashNeedsTilt = false`, yalnız benzin durağı). RideDeck, CarPlay/Android Auto'dan ilham alan bağımsız bir Android araç içi sürüş panelidir; CarPlay veya Android Auto entegrasyonu/projeksiyonu değildir. Araç seçici yoktur; eski araç/asistan/widget verisi göç kodu kaldırılmıştır. Ayarlar 6 bölüme ayrılmıştır (Genel, Görünüm, Harita, Ses ve bildirimler, Güvenlik, İzinler ve sistem).
- **Çevrimdışı harita:** Yeni çevrimdışı indirmeler sağlayıcı uyumluluğu doğrulanana kadar durduruldu; önceden indirilmiş alanlar korunur.
- **Açık kapılar:** Release varyantı/ABI/imza paketi, 16 KB runtime, tam instrumentation matrisi, fiziksel cihaz, gerçek sürüş/GPS, gerçek SMS/arama/Bluetooth ses (eller serbest), Doze/OEM, fiziksel kilit ekranı, pil/ısı/jank, bağımlılık doğrulaması, mağaza/Data safety ve sağlayıcı toplam kotası **UNVERIFIED/OPEN**; kamuya açık 1.0 kararı **NO-GO**. Güncel tablo: [RELEASE_READINESS.md](RELEASE_READINESS.md).

## 2026-12-30 — RideDeck Sim (ayrı deneme APK’sı)

[İsteğe bağlı test derlemesinde](DEVELOPMENT.md#evde-sesli-navigasyon-denemesi) hazır İzmir rotası ve seçilen rota önizlemesi Kore sesiyle oynatılabilir. Android 15 API 35 emülatöründe konum izni olmadan demo, ilerleme, varış ve kapatma kontrol edildi. Seçili rota önizlemesi ve gerçek yolculuktan ayrılması için `SimulationTileTest`, ses çıkışı için `KorePlaybackTest` geçti.

## 2026-12-30 — Türkçe navigasyon sesi (henüz yayımlanmadı)

[79 Kore kaydı](VOICE-TR.md) Türkçe yönlendirme için uygulamaya eklendi. Kayıtlar 24 kHz mono PCM, toplam 5.883.870 bayt. Seslendirme için ağ bağlantısı gerekmez. Cadde ve sokak adları sesli komutlara girmez. RideDeck API 35 emülatöründe ayrı test kimliğiyle çalışan `KorePlaybackTest` mesafe ve dönüş kaydının Android AudioTrack üzerinde tamamlandığını doğruladı. Fiziksel araç ve Bluetooth çıkışı bu testin kapsamı dışındadır.

## 2026-12-29 — Müzik oturumu yokken (henüz yayımlanmadı)

- Park hâlinde ana panelde plak ve oynatıcı adı görünür. Plak ve uygulama adı kaynak ekranını açar. Birden çok oynatıcı varsa seçim ile oynatma ayrı işlemlerdir. Tek oynatıcıda doğrudan açma kısayolu vardır. Yönlendirmede oturum yokken harita alanı geniş kalır.
- Oturum başlayınca kapak ve oynatma kontrolleri görünür. Duraklatma, kaynak seçimine dönmez. Sürüşte seçim kapalıdır ve harici uygulama öne getirilmez.
- **Doğrulama** · Debug ve release JVM testleri ayrı ayrı 991/991 geçti. API 35 emülatöründe 31 arayüz testi geçti. Büyük yazıda oynat düğmesi 64 dp sınırının hemen altında ölçüldüğü için alt sınır 68 dp’ye çıkarıldı. Tek kaynak görünümü emülatörde, çoklu seçim ve oturum geçişi örnek verilerle kontrol edildi. ARM APK v2 imzası 0.8.0 sertifikasıyla eşleşti. ZIP ve ELF 16 KB hizalama kontrolleri geçti. Harici oynatıcıların gerçek sesle devam davranışı doğrulanmadı.

## 2026-12-29 — Pano, müzik, telefon ve yolculuklar (henüz yayımlanmadı)

- Parkta **Yer ara** hedef klavyesini açar. Sürüş sırasında arama girişi kapalıdır. Kadrandaki canlı kayıt özeti kaydedilmiş yolculuklarla aynı mesafe ve hareket hesabını kullanır.
- Müzik ekranında ses ayarı kapağın altındadır. Yaklaşan dönüş oynatma durumuyla aynı satırı paylaşır. Uygun podcast oturumlarında 15 saniye ileri ve geri sarma desteklenir.
- Telefon ekranında favoriler, gerçek cevapsız çağrı filtresi ve numara seçimi var. Kişiler ad veya numarayla aranabilir. Tuş takımı T9 ile ad eşleştirir. Kişi önerisi numarayı doldurur, arama için ayrı dokunuş gerekir.
- Yolculuklarda 7 ve 30 günlük grafik, listeyle birlikte cihazdaki GPS izinin önizlemesi ve ayrı kayıt koşulları var. Sürüşte geçmiş ve silme işlemleri gizlenir.
- **Doğrulama** · JDK 17 ile debug JVM 988/988, lintDebug 0 hata, 94 uyarı ve 3 ipucu. Debug APK ve Android test paketi derlendi. API 35 emülatöründe değişen ekranlara yönelik 73 test geçti. İlk koşuda ses düğmesinin sınır ölçümü ve test penceresinin yönü sorun çıkardı. Ses hedefi 68 dp yapıldı, yolculuk ayrıntı düğmesi sabitlendi ve geniş pencere testi ayrı kuruldu. Son koşuda sürüşe geçerken özet, geçmiş kilidi ve kesintili GPS izi de doğrulandı. Gerçek cihaz, saha ve yayın kontrolleri bu çalışmanın dışında.

## 2026-12-29 — Kalıcı kişisel güzergâh hafızası ve otomatik ETA (henüz yayımlanmadı)

- **Kalıcı hız hafızası** · `trips.db` v3 (`speed_memory`) tablosu tamamlanan sürüşlerden yönlü yol hücresi hızlarını cihaz içinde saklar (son 90 gün), mevcut geçmişi açılışta geriye dönük doldurur ve sürüş/geçmiş silindiğinde temizler.
- **Otomatik ETA** · Rota önizlemesi, alternatif seçimi, sürüş başlangıcı ve yeniden rota sırasında tüm rota (200 km’ye kadar) için en az 3 farklı günden eşleşen gecikme otomatik hesaplanıp önizleme ve sürüş varış süresine yansıtılır; canlı yavaşlama penceresiyle çift sayılmaz ve sıkışık kesim geçildikçe azalır.
- **Sadeleştirme** · Rota kartındaki İBB şehir endeksi ve debug simülasyon (1×/4×) düğmeleri kaldırıldı.
- **Doğrulama** · 975 debug JVM testi, Lint (0 hata), Android API 35 emülatöründe 6 navigasyon paneli testi ve imzalı release APK derlemesi geçti. Gerçek sürüş doğrulaması ve mağaza yayını yapılmadı.

## 2026-12-29 — Trafik ve varış tahmini (henüz yayımlanmadı)

- **Sürüş** · Güncel ilerleme, geçilen kesimin planlanan süresiyle karşılaştırılıyor. Son 60–90 hareket saniyesi tahmini en fazla beş dakikalık bölümde etkiliyor. Ek süre üç dakikayla sınırlı.
- **Dururken** · Önizlemede isteğe bağlı geçmiş karşılaştırması ilk 10 km içinde en az üç farklı günde eşleşen 500 metrelik kesimleri kullanıyor. Kayıtlar cihazda kalıyor. İstanbul çevresinde İBB şehir endeksi ayrı bir düğmeyle sorgulanıyor. Bu sorguya rota ve konum eklenmiyor.
- **Doğrulama** · 972 debug JVM testi ve Android API 35 emülatöründe 6 navigasyon paneli testi geçti. Panel testlerinde örnek veri kullanıldı. İBB servisinin anahtarsız JSON yanıtı ayrıca HTTP üzerinden doğrulandı.
- **Sınırlar** · İlerideki yol kesimlerine ait canlı hız ve olay akışı yok. Otomatik trafik yönlendirmesi yapılmıyor. Gerçek sürüşte tahmin doğruluğu, fiziksel cihaz ve uygulamadan canlı İBB sorgusu henüz doğrulanmadı.

## 2026-12-29 — Navigasyon panelleri (henüz yayımlanmadı)

- **Sürüş** · Sağ ve sol dönüşlerde kalın, kavisli ok kullanılıyor. Mesafenin sayısı biriminden büyük. Yaklaşma çizgisi ilk dönüşe ait bölümde, sonraki manevra ayrı bir satırda. Yolculuk özeti sığdığı yerde varış, süre ve kalan mesafeyi ayrı sütunlara ayırıyor.
- **Planlama ve varış** · Arama geçmişi, kayıtlı yerler, rota seçimi, benzinlikler ve varış panelleri aynı koyu renkleri kullanıyor. Seçilen rota hem onay simgesi hem çerçeveyle belirtiliyor. Varışta hedef adı da görünüyor. Sürüş kilidi ve bitirme onayı korundu.
- **Kontrol** · Debug JVM 964/964, lint 0 hata, 91 uyarı, 3 ipucu. API 35 emülatöründe ilk koşuda 43 arayüz testinin 42'si geçti. Büyük yazıda Kaydet hedefi 64 dp altında ölçüldü. İkincil rota düğmeleri 68 dp'ye çıkarıldı ve ilgili 10 testin tümü geçti. 4× sürüşte dönüş ve varış, ayrıca arama, rota ve yakıt ekranları kontrol edildi. Fiziksel araçta okunabilirlik denenmedi.

## 2026-12-29 — Kapalı alanda konum ve rota başlangıcı (henüz yayımlanmadı)

- **İlk açılış** · Harita güncel uydu ölçümü gelmeden ağdan, sistemin birleşik konumundan veya yakın zamandaki son konumdan açılabilir. Mavi nokta ve halka tahmini konumu gösterir. Konum bulunduğunda hız ölçülemiyorsa kadranda `--` kalır.
- **Başlat** · Kullanıcının seçtiği hedef için rota, yaklaşık konum izniyle de açılır. Hassas konum doğrulanınca gerekirse rota yenilenir. Tekrar **Başlat** gerekmez. Yaklaşık konum tek başına sesli dönüş, sürüş kaydı, otomatik varış veya SOS verisi üretmez.
- **API 35** · İlk denemede Android'in yaklaşıklaştırdığı GPS noktası atlandığı için kart yeniden izin istiyordu. Düzeltmeden sonra sadece yaklaşık izinle 94. Cadde rotası açıldı. Tam konum izni geri verilince ilk dönüş otomatik geldi ve başlangıç konumunun değişmesiyle 3,1 km'lik rota 1,9 km olarak yenilendi. Yolculuk geçmişi değişmedi.
- **Kontroller** · 964/964 debug JVM testi ve ilgili 14 Android testi geçti. Sürekli kare çizen ekranın boşta kalmasını bekleyen ilk arayüz testi zaman aşımına uğradı. Test saati elle ilerletilince konumdan yön okuna geçiş ve hız kartı kontrolleri geçti. Debug APK derlendi. Lint 0 hata, 91 uyarı, 3 ipucu. Fiziksel telefonda iç mekân ve sürüş doğrulaması açık.

## 2026-12-29 — Hız göstergesi ve kavşak takibi (henüz yayımlanmadı)

- **Hız** · Kadran ve harita normal hız artışlarını GPS ölçümleri arasına yayar. Frenlemede gösterge beklemez. Limit uyarısı, kaza algılama ve yolculuk kaydı için kullanılan hız değişmedi. API 35 emülatöründe 0–60 km/sa hızlanma kaydında tüm tam sayılar sırayla göründü. Önceki kayıtta gösterge 39'dan 41'e atlıyordu.
- **Navigasyon** · İnce beyaz kılavuz kavşağın iki kolunu metreyle ölçer ve çıkış yönünü okla gösterir. Geçilen yol konum okuyla birlikte griye döner. Takip kamerası dönüşü yakındaki yolun yönüne göre izler. Ankara'da 1× kayıtta bir sağ ve iki sol dönüş kontrol edildi. Düz kesimde her kayıttan 45 karede ölçülen ok ile rota arasındaki mutlak açı farkının ortancası 13,1°'den 0,2°'ye indi.
- **Varış** · 1,9 km'lik rota 4× simülasyonda tamamlandı. Son hedefte **Tamam** tek dokunuşla aramaya döndü. Etkin yolculuğu veya ara durakta kalan rotayı bitirirken onay korunuyor.
- **Yerel kontrol** · Debug JVM 948/948, atlanan yok. Lint 0 hata, 91 uyarı, 3 ipucu. Debug APK derlendi ve API 35'te ilgili 10 Android testi geçti. Fiziksel cihaz ve gerçek sürüş denenmedi.

## 2026-12-28 — Navigasyon yenilemesi (henüz yayımlanmadı)

- **Dönüş kartı** · Haritada ve ana ekranda aynı mavi kart kullanılır: ok, mesafe, yol tabelası veya yol adı ve kullanılacak şeritler. Dönel kavşak, feribot ve adsız yolda tam cümle kalır. Hedefe 100 m kalana kadar "vardınız" yerine hedefin adı yazar.
- **Yolun ilerisi** · Daha düşük hız sınırı, tünel, ücretli yol ve hızlı girilen keskin viraj, işareti ve uzaklığıyla gösterilir. Viraj rota çizgisinden telefonda hesaplanır. Sesli uyarı Ayarlar > Harita'dan kapatılır.
- **Paneller** · Arama, rota önizleme, yer kaydetme, benzinlik ve varış panelleri aynı renk, köşe ve 64 dp satır ölçüsünü kullanır. Gece haritasındaki yer adları okunur renktedir. Araç ve rota, panel ile düğmelerin arasında kalan görünür alana ortalanır.
- **Düzeltilen hatalar** · **Tüm rotayı göster** rotanın tamamını göstermiyordu. Önizlemede araç **Kapat** düğmesinin altında kalabiliyordu. Kart, hedefe 900 m varken vardığını söylüyordu.
- **Yerel kontrol** · Debug JVM 924/924, atlanan yok; Lint 0 hata, 91 uyarı, 3 ipucu. Debug ve cihaz testi APK'ları derlendi.
- **Arayüz testleri** · API 35 emülatöründe ilgili 12 sınıftaki 84 testin hepsi son derlemede geçti. İlk turda 81'i geçti; kalan 3'ü emülatörün grafik servisi yavaşladığı için düştü (Ayarlar ekranında bile tek kare 1–2 sn, ekran görüntüsü sınırı 2 sn). Emülatör süreci yenilenince aynı APK ile üçü de geçti.
- **Emülatörde gezilen akışlar** · Arama, benzinlik, önizleme, simüle sürüş (şerit, hız sınırı değişimi, viraj, tünel), varış ve durdurma; Türkçe/İngilizce, gece görünümü ve 800×360 dp ekran.
- **Sınırlar** · Şerit ve tabela verisi yalnız OpenStreetMap'te işlenmiş kavşaklarda çıkar. Canlı trafik kaynağı yoktur. Sürüm ve imza değişmedi.

## 2026-12-28 — Panel ve sürüş kontrolleri (henüz yayımlanmadı)

- **Panel ve ayarlar** · Sol menüde renkli kare simgeler, hız kartında kalın kadran ve park hâlinde eşit yükseklikte iki kart bulunur. Simgelerin erişilebilir adları korunur. GPS izni ve sinyal kaybı uyarıları kadranın üstünde yer alır. Yönlendirmede harita genişler. Etkin oynatma oturumu kısa bir satıra sığar. İlk açılışta hassas konum açıklanır. Altı ayar bölümüne **Tüm ayarlar** üzerinden erişilebilir. SOS kartı eksik kurulum adımını gösterir.
- **Navigasyon** · Sürüş kilidi haritaya uzun basarak hedef değiştirmeyi, geçmiş işlemlerini ve izin kurulumunu engeller. Dururken değiştirilen hedef veya ara durak için yeni rota doğrulanana kadar yönlendirme korunur. Konum ve rota doğrulanmadan yeni takip oturumu açılmaz. Uzak veya eski başlangıç için **Rotayı güncelle** bulunur. Yeni manevra eski başlangıç hatasını temizler. Harita uyarıları, varış kartı ve telif satırı ayrı alan kullanır.
- **Arama ve konum** · Yazı değişince eski sonuçlar temizlenir. Son hedeflerin silinmesi anında başlar, geri alma beş saniye açıktır. Konum izni, kapalı GPS ve sinyal bekleme durumları ayrılır. İstasyon listesinde kuş uçuşu, rota önizlemesinde yol mesafesi görünür.
- **Yolculuk ve park** · GPS takibi ve geçmiş kaydı ayrı durumlar olarak gösterilir. Kısa sürüşlerde mesafe ve hareket süresi koşulları açıklanır. **Park yerim** tek konumu elle kaydeder. Dönüş rotası bu noktayı son hedeflere kopyalamaz.
- **Yerel kontrol** · Debug JVM 890/890 geçti, 0 hata ve 0 atlama. Android Lint 0 hata, 87 uyarı ve 3 ipucu verdi. Debug APK ve test APK derlendi.
- **Cihaz testleri** · API 35 üzerinde iki koşuda 138 farklı arayüz testi geçti. İlk koşu 122 testten sonra Android sistem süreci yeniden başladığı için kesildi. Kalan testler ve değişen ekranlar için güncel APK ile yapılan ikinci koşuda 29/29 geçti. İki koşuda tekrarlanan 13 test toplamda bir kez sayıldı.
- **Klasik panel kontrolü** · Panel, müzik, harita, telefon, izin ve yolculuk ekranlarındaki 97 farklı arayüz testi API 35’te geçti. İlk koşu 95/97 bitti. Kalan iki test, ölçüm düzeltmesi ve emülatörün yeniden başlatılmasından sonra geçti. Saat boşluğu değişince 9 panel testi son APK ile yinelendi. Park ekranı gece/gündüz ve TR/EN olarak, yönlendirme ve sürüş kilidi 58 km/sa simülasyonla emülatörde görüldü.
- **Son hedefler** · Emülatörde örnek istasyon silindi, geri alındı ve tekrar silindi. Beş saniye dolmadan haritadan çıkıldı. Uygulama yeniden başlatıldığında hedef listesi boştu. Aynı istasyon için listede 730 m kuş uçuşu, rota önizlemesinde 3,0 km yol mesafesi gösterildi.
- **Elle kontrol** · Android 15 (API 35) emülatöründe Ankara konumuyla gündüz/gece paneli, park noktası kaydetme ve silme, kayıt kapalıyken GPS takibi, uzak başlangıcın reddi, rotayı güncelleme ve yönlendirme denendi. 58 km/sa simülasyonunda uzun basış hedefi kesmedi, müzik kurulumu açılmadı ve telefon tuşları kilitlendi.
- **Sınırlar** · Gerçek araç, fiziksel cihaz, SMS teslimi, Bluetooth ve tam yayın matrisi bu çalışmada sınanmadı. Sürüm ve imza değişmedi.

## 2026-12-21 — v0.8.0 bağımsız araç içi sürüş paneli

**Kapsam:** `v0.7.1` sonrasındaki bağımsız araç paneli refactor'ü (`7aadca8`, tek `VehicleProfile.AUTO`), bağımlılık yükseltmeleri (`0c98aed`: Gradle 9.9.3, AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.11.01) ve erişilebilirlik/durum/hareket düzeltmeleri (`071458c`) `0.8.0` / `versionCode 10` olarak yayımlandı.

**Yayın öncesi düzeltmeler:**
- `RouteGeometrySnapshot.VERSION` 1 → 2: `0.7.x` motosiklet costing'li önbellek rotası güncelleme sonrası geri yüklenmez; `ActiveTrip` korunur ve rota ağdan araç costing'iyle yeniden istenir (+1 JVM testi).
- `LocalSosActive`: SOS ekranı açıkken onay diyalogları (yer/acil kişi silme, navigasyon/sürüş durdurma, yolculuk silme) çizilmez; durumları korunur, SOS bitince geri gelir. Diyaloglar ayrı pencerede açıldığı için geri sayımı ve iptal kontrolünü örtebiliyordu.
- `gradle.properties`: `android.onlyEnableUnitTestForTheTestedBuildType=false`. AGP 9 varsayılanı release JVM testlerini kapatıyordu; haftalık Full CI 30 Kasım'dan beri `testReleaseUnitTest` raporu olmadığı için başarısızdı.
- Yerel `local.properties` (`sdk.dir`) Türkçe karakterli kullanıcı yolu nedeniyle lint `PropertyEscape` hatası veriyordu; ASCII 8.3 kısa yol kullanıldı (Git'e girmez).

**Testler:** Debug + release JVM **866/866 PASS** (toplam 1.732); lint **0 hata**; imza/16 KB/ABI/AAB/fastlane (`changelogs/10.txt`) **PASS**.

**Yayın:** `RideDeck-0.8.0.apk` aynı v2 imza sertifikasıyla imzalandı; sertifika SHA-256 `9d9164ef8c679f2909e2a851d1327839c684cad238ca0932488a9f8d0f622427`, APK SHA-256 GitHub sürüm notundadır.

## 2026-11-26 — v0.7.1 harita/navigasyon hizalama ve kontrast düzeltmeleri

**Kapsam:** `v0.7.0` sonrasında yapılan harita konum oku hizalaması (`RouteSnap` 35 m ileri yol yönü, `SmoothFollow` ve `MiniMap` akıcı takip), karanlık harita kontrastı (`MapScreen`), yatay ekran kesiği (`displayCutout`) kenar boşlukları (`SymmetricInsets`) ve navigasyon kartı görünürlüğü (`NavCard`) iyileştirmeleri `0.7.1` / `versionCode 9` olarak yayımlandı.

**Testler:** Debug + release JVM **848/848 PASS** (toplam 1.696, 0 hata/atlama); lint **0 hata** (debug 105 / release 104 uyarı); 16 KB ELF/zipalign/ABI/AAB ve fastlane metadata (`changelogs/9.txt`) **PASS**; emülatör instrumentation yerelde yeniden çalıştırılmadı (`v0.7.1` etiketi GitHub Full CI koşusunu tetikler).

**Yayın:** `RideDeck-0.7.1.apk` aynı v2 imza sertifikasıyla imzalandı; sertifika SHA-256 `9d9164ef8c679f2909e2a851d1327839c684cad238ca0932488a9f8d0f622427`, APK SHA-256 `6922b84fe938c28649d429eb2dbd8dc7ed60443c48d1ba4f64ab9afa1300c1fa`.

**UNVERIFIED:** Gerçek TTS sesinin kulakla TR/EN doğrulanması, fiziksel cihaz/gerçek sürüş/GPS, gerçek SMS/arama/interkom, Doze/OEM ve kilit ekranı, 16 KB runtime, mağaza/Data safety ve sağlayıcı toplam kotası.

## 2026-11-18 — v0.7.0 çalışma zamanı dil geçişi

**Kapsam:** Android uygulama dili (sistem veya Android 13+ uygulama dili menüsü) süreç yaşarken değiştiğinde TTS ve navigasyonun yeni dili kullanması sağlandı. Sürüm `0.7.0` / `versionCode 8`; `v0.6.0`, `v0.6.1-beta.1` ve önceki release'ler değiştirilmedi.

**Düzeltme:** `GuidanceLanguage` uygulamanın `Resources.configuration` yerelini okur (Android 13+ per-app locale; `tr` → `tr-TR`, diğer tüm diller → `en-US`). `Voice.applyLanguage` canlı `TextToSpeech` motorunu yeniden oluşturmadan yeni locale ve sesle hedefler; aktif `SpeechPriority.SOS` anonsu kesilmez. `RideNavigation`, `Application` yapılandırma callback'ini dinleyip TTS'i hedefler ve navigasyonu tetikler; `NavigationController.onGuidanceLanguageChanged` rota metinlerini yeni dilde yeniden ister, başarısız yenileme eski rotayı kullanılabilir bırakır. `RouteRepository` rota, Nominatim arama ve ters geocode isteklerinde uygulama dilini kullanır; konuşulan ondalık ayırıcı da uygulama diline bağlıdır.

**Testler:** Debug + release JVM **848/848 PASS**; lint **0 hata**; instrumentation **209 testte 208 PASS + 1 atlandı**, atlanan izin testi ayrı **1/1 PASS**; TR/EN ve DE/FR → İngilizce fallback testleri PASS; `en-US` → `tr-TR` geçişinde PID değişmedi ve çökme görülmedi.

**Yayın:** `RideDeck-0.7.0.apk` aynı v2 imza sertifikasıyla imzalandı; sertifika SHA-256 `9d9164ef8c679f2909e2a851d1327839c684cad238ca0932488a9f8d0f622427`, APK SHA-256 `08e264b2c6a1235418aa89ed4646074dca71677a4ca01e5ea031811d084b845d`.

**UNVERIFIED:** Gerçek TTS sesinin kulakla TR/EN doğrulanması, fiziksel cihaz/gerçek sürüş/GPS, gerçek SMS/arama/interkom, Doze/OEM ve kilit ekranı, 16 KB runtime, mağaza/Data safety ve sağlayıcı toplam kotası.

## 2026-11-18 — İngilizce varsayılan dil ve Android 13+ dil seçimi (PR #14)

- Varsayılan kaynaklar İngilizceye taşındı (`values/`), Türkçe `values-tr/` altına alındı, `values-en/` kaldırıldı. Desteklenmeyen diller (DE/FR) İngilizceye düşer.
- `res/xml/locales_config.xml` ve `android:localeConfig` eklendi (Android 13+ uygulama dili menüsünde `en`/`tr`).
- 5 grupta toplam **470** string/plurals anahtarı iki dilde birebir eşleşir; yer tutucu farkı yoktur.
- Sonuçlar: Debug+release JVM **832/832**, lint **0 hata**, x86_64 API 35 instrumentation **207 PASS + 1 atlandı** (atlanan izin testi ayrı **1/1 PASS**), uzak CI `build` + `instrumentation` **PASS**.

## 2026-11-17 — 1.0 denetim düzeltme dalgası (PR #13)

- **SOS:** Kilit ekranı üstünde bildirim, tam ekran bildirim (FSI), uyandırma kilidi, bildirimden **İyiyim**/**Kapat** eylemleri, SMS izni/SIM hazırlığı. Gerçek SIM/SMS/OEM FSI **doğrulanmadı**.
- **Navigasyon:** Yanlış yön/U dönüşü algılama, erken varış koruması, rota tazeliği, merkezi `ProviderHttp` hız sınırlama, hava/hız limiti hata geri çekilmesi.
- **Servis:** Ön plan servisi yarışı düzeltmesi, referans sayımlı tek GPS akışı (`LocationArbiter`), `Palette` hesabının ana iş parçacığından çıkarılması.
- **Gizlilik/veri:** `MessagePrivacy` kilit ekranı politikası, `dataExtractionRules`, toplu yolculuk silme, SQLite v2 indeks geçişi ve bozulma yedeği.
- **Sağlayıcı koşulları:** Nominatim (global 1 istek/sn, UA), FOSSGIS/Valhalla (2 bağlantı, 1 istek/sn, UA, `X-Client-Id`), OpenFreeMap (3.000 karo / 50 MB / 4 paralel; indirmeler kapalı). Uygulama içi throttle global uyumu kanıtlamaz (**BLOCKED/UNVERIFIED**).
- Sonuçlar: Debug+release JVM **831/831**, lint **0 hata**, instrumentation **203 PASS + 1 atlandı** (izin testi ayrı **1/1 PASS**), 16 KB statik ELF/ZIP **PASS**.

## Tarihsel kayıtlar

12 Kasım 2026 ve öncesi geliştirme dalgaları (`0.4.0–0.6.0`, 29 Ekim denetimi, 11–12 Kasım yerel kabul dalgaları ve Ekim 2026 günlükleri) Git geçmişinde korunmaktadır. Güncel karar ve açık kapılar için [RELEASE_READINESS.md](RELEASE_READINESS.md) dosyasına bakın.
