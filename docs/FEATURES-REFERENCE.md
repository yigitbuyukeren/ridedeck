# RideDeck — Ayrıntılı özellikler ve teknik notlar

> [!NOTE]
> Bu belge `main` dalındaki güncel davranışı anlatır. Yenilenen panel henüz yayımlanmadı. [İndirilebilir son sürüm 0.8.0](https://github.com/yigitbuyukeren/ridedeck/releases/tag/v0.8.0) (`versionCode 10`). Saha ve yayın kontrolleri için [RELEASE_READINESS.md](RELEASE_READINESS.md) belgesine bakın.

Bu sayfa; özellik davranışlarını, bilinen sınırlamaları, SOS/gizlilik açıklamalarını ve harita sağlayıcısı notlarını ayrıntılı olarak saklar. Mimari ve veri akışı için [ARCHITECTURE.md](ARCHITECTURE.md), güvenlik bildirimi için [SECURITY.md](../SECURITY.md).

---

### 🧭 Özellikler

Ayrıntılar için başlıklara dokun.

<details>
<summary><b>Genel araç profili</b></summary>

- Uygulama tek genel araç profili (`VehicleProfile.AUTO`) kullanır; araç seçim ekranı ve Ayarlar'daki araç seçimi kaldırıldı
- Rota her zaman Valhalla `auto` costing'i ile hesaplanır; otoyolsuz ve ücretsiz yol seçenekleri hatırlanır
- ⛽ düğmesi benzinlik arar; benzinlik, ara durak ve rota üzerindeki duraklar genel araç akışında çalışır
- Kaza algılama eşiği 5,0 g, hareket eşiği 30 km/sa ve hız göstergesi üst sınırı 240 km/sa'dır; `crashNeedsTilt = false` olduğu için eğim aranmaz; arayüz yatay araç içi düzenindedir

</details>

<details>
<summary><b>Gösterge ve sürüş</b></summary>

- GPS hız göstergesi, saat, şarj düzeyi ve pil sıcaklığı ile ortam ışığına göre otomatik gündüz/gece teması. Kadran ve harita, normal hız artışlarını ölçüm aralığının en fazla %72’sine (en çok 720 ms) yayar. Hız düştüğünde, ilk ölçümde ve sinyal geri geldiğinde gösterge beklemez. Geçiş son geçerli hızı aşmaz. GPS filtresi gürültüyü azaltır ve imkânsız sıçramaları bir kez tutar. Sinyal kesilince son değer kısa süre kalır. Ölçülemeyen hız `--` olarak görünür. Hız olmadan da konum bulunabilir. Kaza algılama, yolculuk kaydı ve limit uyarısı ham GPS hızını kullanır.
- **Yer ara** park hâlinde hedef klavyesini açar. Ana panelde güncel konum varken harita ve hava durumu gösterilebilir. Bir hedef seçilmeden rota çizilmez. Yakın bir kayıtlı yer konumla eşleşirse adresi kartta görünür. Güç tasarrufunda küçük harita yerine sade bir zemin kullanılır.
- Hız kartından **Yolculuklar** açılır. Kayıt sırasında kadranın altında kat edilen mesafe, geçen süre ve hareket hâlindeki ortalama hız görünür. Sürüşte geçmiş ve silme işlemleri kilitlenir. **Takibi başlat** ile GPS takibi açılır. GPS takibi ekran kapalıyken de konum almayı sürdürür. **Yolculukları kaydet** kapalıysa GPS takibi geçmişe kayıt eklemez.
- Kayıt açıkken en az 8 km/sa hızda art arda üç GPS ölçümü kaydı başlatır. Bir yolculuğun geçmişte kalması için en az 300 m yol ve 60 saniye hareket gerekir. Sonuç kartı toplam süreyi, hareket süresini ve mesafeyi ya da kaydın elenme nedenini gösterir. Geçmiş boşsa haftalık ve aylık toplamlar gizlenir.
- **Ayarlar → Genel → Park yerim** güncel hassas GPS konumunu yalnız kullanıcı kaydedince saklar. Tek noktayı güncelleyebilir, silebilir veya park hâlinde **Araca rota** ile dönüş rotası isteyebilirsin. Bu işlem park yerini son hedeflere eklemez. Rota istediğinde koordinatlar rota hizmetine gider.
- Parkta son 7 günün günlük veya son 30 günün beşer günlük mesafe grafiği açılır. Yolculuklar başladığı yerel güne yazılır. Takvim haftası ve ay toplamları ayrı gösterilir. **Tümü** ile listeye ve rota önizlemesine, **Özet** ile grafiğe dönülür. Dar ekranda ayrıntı ayrı açılır.
- Yolculuk detayı: toplam süre ve GPS'ten türetilen hareket süresi ayrı gösterilir; silme onay ister; onaydan sonra tarihli başarı/başarısızlık sonucu gösterilir, başarısız silmede kayıt korunur. Listede görünen sürüşlerin GPS çizgileri cihazdaki kayıtlardan hazırlanır. Küçük önizleme en fazla 180 nokta içerir ve harita karosu istemez. **Haritada göster** tam haritayı açar. Çizim en çok 2.000 noktaya örneklenebilir; GPS boşlukları çizgiyle birleştirilmez. Aynı zaman damgası ve konuma sahip yinelenen kayıtlar çizgiye eklenmez; sahte GPS boşluğu oluşturmaz. Çevrimiçi altlık stili yüklense de karolar eksik kalırsa uyarı gösterilir ve kayıtlı GPS izi görünür kalır. Çevrimiçi altlık yüklenmezse iz yerel bir arka planda gösterilir; bu çevrimdışı harita/rota hesabı değildir. Önbellek önizlemesinde kayıtlı bölgelerin sınır birleşimi parça parça denetlenir ve uyarı gösterilir; bu yalnızca metadata sınırıdır, karo varlığını kanıtlamaz. Eksik veya şüpheli veri güvenli biçimde bilinmiyor kalır; çevrimdışı rota hesabı yapılmaz.
- Rota, benzinlik, hız limiti ve hava durumu servis depoları merkezi iptal edilebilir HTTP katmanını kullanır; istek iptali ağ çağrısını da kapatır ve yavaş yanıt diğer kullanıcı eylemlerini bekletmez. Harita motorunun karo istekleri bu katmanın dışındadır. Yerel gecikme testleri gerçek sağlayıcı/Android ağ davranışının saha kanıtı değildir.
- **Sürüşe hazır mı?** paneli ilk izin ekranından isteğe bağlı olarak veya Ayarlar → Genel üzerinden açılır. Konum/GPS, ağ, harita, ses ve izin durumlarını nedenleriyle gösterir; sürüşü başlatmayı engellemez ve hareket hâlinde ayar erişimi mevcut kilide tabidir. İzin bilgileri ekrana her dönüşte (RESUMED) tazelenir; eksik SMS izni satırı yalnız uygulamanın izin ayarlarını açar, gerçek SMS göndermez. Bilinmeyen yerel karo deposu hazır sayılmaz; SOS yapılandırması mesaj teslimi veya güvenlik garantisi değildir.
- Ayarlar kartları ortak yarıçap, iç boşluk ve başlık/açıklama ölçülerini kullanır; altı sayfa aynı kart ritmini korur.
- Soldaki renkli simgeler navigasyonu, müziği, telefonu ve park hâlinde ayarları açar. Hız kadranının yanındaki iki kart park hâlinde eşit alan paylaşır. İzin ve sinyal uyarıları kadran yazılarından ayrıdır. Ekranlar arası geçiş animasyonları ısı koruması açıkken kapanır.
- Yatay düzen iki yönde de aynıdır: telefon 180° çevrilince çentik bir yandan öbür yana geçse de arayüz kaymaz; güvenli boşluk iki yana eşit verilir
- Türkçe ve İngilizce arayüz; sesli yönlendirme uygulama diline göre konuşur (Android 13+ per-app locale dahil; Türkçe uygulamada Türkçe talimat ve ses, desteklenmeyen dillerde İngilizce)

</details>

<details>
<summary><b>Navigasyon</b></summary>

- **Sürüşte yavaşlama** · En az 60 saniye hareket ve 60 m ilerleme sonrasında GPS ile eşleşen son 90 hareket saniyesi aynı kesimin planlanan süresiyle karşılaştırılır. Tahmin en fazla sonraki beş dakikayı etkiler. Ek süre en fazla üç dakikadır. Bir dakikadan itibaren haritada gösterilen fark varış süresine dahildir. Beklerken hesap sabit kalır. Bu ölçüm ilerideki trafiği göstermez.
- **Kişisel güzergâh hafızası ve otomatik ETA** · Tamamlanan sürüşlerden çıkarılan yönlü yol hücresi hızları cihazdaki yerel SQLite veritabanında (`trips.db` v3, son 90 gün) saklanır; mevcut kayıtlar ilk açılışta otomatik aktarılır, bir sürüş veya tüm geçmiş silindiğinde ilgili hız hafızası da silinir. Rota hesaplandığında, değiştirildiğinde veya yeniden rota çıktığında tüm rota boyunca (200 km’ye kadar) aynı yön, hafta içi/sonu ve ±1 saat aralığında en az 3 farklı gün verisi eşleşirse tekrarlayan gecikme önizleme ve sürüş varış süresine (ETA) otomatik eklenir; canlı yavaşlama düzeltmesiyle çift sayılmaz ve sıkışık kesim geçildikçe azalır.
- **Kayıtlı sürüşlerle karşılaştır** · Yolculuk kaydı açıkken durduğun yerde hassas konumla hesaplanan rota önizlemesinden isteyebilirsin. Son altı haftadaki en çok 24 uygun yolculukta, ilk 10 km boyunca 500 m’lik bölümler karşılaştırılır. En az üç farklı günde aynı yönde, benzer saatte (±1 saat), hafta içi veya hafta sonu eşleşmesi aranır. Bir dakikayı bulan en büyük tipik gecikme ayrı gösterilir. Kayıtlar cihazda kalır. Yakın paralel yollar, GPS hataları ve duraklamalar tahmini etkileyebilir.

- Gömülü harita ve sesli yönlendirme: MapLibre + OpenStreetMap (OpenFreeMap), Nominatim arama, Valhalla `auto` rotası, rota dışına çıkınca yeniden hesaplama. Tam ekran harita telefonun ekran yenileme hızında (90/120 Hz) çizilir; yalnızca ısınma koruması açıkken kısılır
- Türkçe navigasyon [79 yerel Kore kaydını](VOICE-TR.md) kullanır. Cadde ve sokak adları ekranda kalır. Metrik ölçülerde uzak uyarı, yakında dönüş ve süre yeterliyse son tekrar çalar. Mil seçildiğinde metrik mesafe okunmaz. Yakın iki manevra “ardından” ile birleşebilir. İngilizce yönlendirme, ters yön uyarısı, SOS ve diğer bağımsız sesler sistem TTS'ini kullanır.
- Mesaj ve hava uyarıları dönüş talimatını kesmez. Rota isteği sürüş yönünü taşır. Yeniden hesaplama kesintisinde bir kez uyarılır, eski rota gösterilir. Varış rota sonunda, hedefte durunca veya kapalı otoparkta konum kaybolunca belirlenebilir. Görüşmede talimat yerine titreşim verilir, görüşme bitince hâlâ geçerli olan talimat okunur.
- Uydu sinyali gelmeden de Android’in sağladığı ağ konumuyla veya yakın zamandaki son konumla harita açılır. Mavi noktanın çevresindeki halka tahmini doğruluk alanını gösterir. Yaklaşık konum izniyle de yer arayabilir, rota seçebilir ve **Başlat** ile rotayı açabilirsin. Telefon kullanılabilir bir konum vermiyorsa harita yeni bir ölçüm bekler.
- Hassas konum gelince RideDeck başlangıcı kontrol eder. Gerekirse yolu yeni konumdan tekrar hesaplar. Sürüş takibi, dönüş anonsları ve otomatik varış bu doğrulamadan sonra devreye girer. Sadece yaklaşık konum izni verdiysen hız ve bu özellikler için Android ayarlarından **Tam konum** iznini açman gerekir.
- Arama panelinde son hedeflerin mesafesi yer adının yanında görünür. Kayıtlı yer, geçmiş ve arama sonuçları ayrı simgelerle gösterilir. Rota önizlemesinde süre ve mesafeye göre seçim yapılabilir. Seçili rota onay işareti ve mavi çerçeveyle belirtilir. Başlat ve vazgeç düğmeleri kaydırılan bölümün dışında kalır.
- Dönüş kartında büyük ok, mesafe ve cadde adı bulunur. Kavşağa son 500 metrede ilerleme çubuğu görünür. Yakın ikinci dönüş ayrı bir satırda gösterilir. Yolculuk özetinde varış saati, süre ve kalan mesafe geniş ekranda üç sütunda, daha dar alanda satırlar hâlinde görünür.
- Kavşakta beyaz kılavuz mavi rota üzerinde gidilecek kola doğru uzanır. Araç ilerledikçe arkada kalan yol griye döner. Takip kamerası yolun yönüne göre döner ve sürüşte konum oku ekranın üstünü gösterir.
- Varış paneli ulaşılan yerin adını gösterir. Son hedefte **Tamam** varış özetini kapatır. Ara durakta veya etkin yönlendirmede **Bitir** için onay gerekir.
- Rota seçenekleri: otoyolsuz ve ücretsiz yol, seçim hatırlanır
- Kayıtlı yerler: Ev, İş ve favoriler; büyük karolarla tek dokunuşla rota, dashboard'da "Eve git"
- Yakındaki benzinliklerde kuş uçuşu mesafe gösterilir. İstasyon seçince rota önizlemesinin üst bölümünde yol mesafesi, süre ve tahmini varış görünür. Yönlendirme sırasında durduğunda bir istasyonu ara durak yapabilir ve oraya varınca **Yola devam** ile asıl hedefine dönebilirsin.
- Benzinlik için **Sapmayı hesapla** yalnız dururken, seçilen istasyon için yönlendirilmiş taban çizgisine göre yaklaşık (`≈`) ek süre/mesafe üretir; sabit bağlamda 25 m'ye kadar köken kayması yeniden kullanılır. Rehberliği kendiliğinden başlatmaz veya rotayı değiştirmez; hesaplanamazsa sahte değer göstermez
- Dönüş kartı, haritada varsa yol tabelasını gösterir: çıkış numarası, yol kodu ve yönler. Tabela yoksa yol numarası ve yolun adı yazar; dönel kavşak, feribot ve adsız yolda tam cümle kalır. Hedefe 100 m kalana kadar hedefin adı görünür. Şerit bilgisi olan kavşaklarda son 2 km içinde kullanılacak şeritler parlak çizilir. Türkiye'de şerit verisi seyrektir; veri yoksa satır çıkmaz.
- **Yolun ilerisi**: yaklaşan daha düşük hız sınırı, tünel ve ücretli yol haritada ve ana ekranda işareti, adı ve uzaklığıyla görünür. Bilgi rota başında bir istekle alınır (her durak arası için bir). Rota önizlemesi ücretli yolu ayrıca belirtir.
- **Viraj uyarısı**: virajın yarıçapı rota çizgisinden telefonda hesaplanır. Yalnız o virajın rahat hızının üstündeyken görünür, 10 km/sa üstünde sesli uyarır. Bu bir tahmindir; yol yüzeyi, hava ve eğim hesaba katılmaz. Ayarlar > Harita'dan sesi kapatılır.
- Yolun hız limiti ve aşınca sesli uyarı; rota üzerindeyken sınır önceden bilinen rota verisinden gelir ve yol değişince hemen yenilenir. Rota verisi yoksa veya rotadan çıkılmışsa son konum noktalarıyla sorulur; 60 saniyeden eski ölçüm veya eski oturumdan geç gelen yanıt güncel limit gibi gösterilmez
- Hareket hâlinde arama, hedef değiştirme, geçmiş yönetimi ve izin kurulumu kilitlenir. Yönlendirme sırasında durduğunda haritaya uzun basarak yeni hedefi onaylayabilir veya durak ekleyebilirsin. Yeni rota doğrulanana kadar mevcut yönlendirme sürer.
- Rota yaşını ve başlangıç konumunu doğruladıktan sonra GPS takibi başlatılır. Eski veya uzaktaki rota için **Rotayı güncelle** seçeneği sunulur. Reddedilen başlangıç daha önce elle başlatılan takibi kapatmaz.
- Arama metnini değiştirdiğinde önceki sonuçlar kalkar. **Ara** ile yeni sorgu gönderilir. **Geçmişi sil** son hedefleri hemen kaldırır. Haritadan ayrılmadan beş saniye içinde geri alabilirsin.
- Yazım hatası toleransı: sonuç çıkmazsa düzeltilmiş yazımlar (Türkçe harfler, eksik veya yer değiştirmiş harf) en çok üç kez, saniyede en fazla bir istekle denenir; yine bulunamazsa "Bunu mu demek istedin?" önerisi gelir. Önerilen yer sormadan rotaya girmez. Seçtiğin son hedefler yalnızca telefonda tutulur (Ayarlar > Genel'den kapatılır, "Geçmişi sil" ile silinir)
- Yönlendirmede ana ekran haritaya daha fazla alan ayırır. Dönüş kartı, varış saati ve kalan mesafenin yanında geniş ekranda süre ve rota bitirme düğmesi bulunur. Etkin müzik oturumu için kısa oynatma çubuğu kullanılabilir.
- Süreç ölümü sonrası kalan rota geometrisi yalnız önizleme olarak geri gelir; **Başlat** taze ve hassas GPS rotanın ilk 50 m dilimindeyse açılır. Aksi hâlde **Rotayı güncelle** ile açıkça taze rota istenir; çevrimdışı rota hesaplama/yeniden hesaplama yapılmaz
- Arama kutusu için uygulamanın kendi Türkçe klavyesi

</details>

<details>
<summary><b>Uygulamalar, kartlar ve ses</b></summary>

- Dock'taki dişli düğmesi Ayarlar'ı açar; sürüş sırasında ayarlar kilitlenir.
- Ayarlar altı bölüme ayrıldı: Genel, Görünüm, Harita, Ses ve bildirimler, Güvenlik, İzinler ve sistem. **Tüm ayarlar** düğmesi altı bölümü birlikte gösterir. Üstteki bölüm şeridi yatay kayar, içerik tek sütunda, geniş ekranda ortalanmış ve en fazla 820 dp genişliğinde gösterilir. Genel'de birim seçimi iki düğmeyle yapılır, Harita'da konum işareti renkleri tek satırdadır, Ses'te yalnız konuşma hızı ayarlanır; yolculuk geçmişi ana ekran hız kartından açılır.
- Ana ekran düzeni hız kartının yanında harita ve müzik kartıyla kurulur; kart seçimi Ayarlar'dan kaldırıldı, Görünüm'de yalnız gündüz/gece teması seçilir. Gün batımı kartı kaldırıldı. Yeni uygulama ekleme de kaldırılmıştır.
- Rota kartında "Navigasyon uygulamasında aç" (Google Haritalar, Waze, Yandex Navi derin bağlantıları, yalnızca dururken); rota hâlâ RideDeck'te hesaplanır, yol kesimi bazında canlı trafik için bu uygulamalara geçilebilir
- Kilometre/mil seçimi (Ayarlar > Genel): hız, mesafe, hız limiti ve rota sesleri; kilometre veya mil düğmesine doğrudan dokunulur
- Düğmelere basınca hafif dokunma titremesi (Ayarlar > Genel'den kapatılır); telefonun "dokunma geri bildirimi" ayarı kapalıysa yine de titremez
- Mesaj uygulamalarını tek tek sessize alma (Ayarlar > Ses ve bildirimler'deki uygulama listesi)

</details>

<details>
<summary><b>Güvenlik</b></summary>

- Hava durumu: sıcaklık, 1 saat içinde yağmur ve buzlanma uyarısı; başarısız yenilemede eski tahmin süresiz tutulmaz, 30 dakikalık tazelik sınırı sonraki kontrolde uygulanır
- Isınma koruması: telefon 42°C'yi aşınca ekran kısılır ve harita yavaşlar, araç durunca ekran kararır
- SOS (varsayılan kapalı): otomatik kaza algılama (5,0 g sert darbe, 30 km/sa hareket eşiği ve hareketsizlik; eğim koşulu yok) veya uzun basmalı düğme. Çukur/kırmızı ışık kaynaklı yanlış alarmları azaltan filtreler var; bilinmeyen GPS hızı duruş sayılmaz. Geri sayımdan sonra en fazla 3 kişiye konum linkli bir mesaj gönderimi denenir; arama ve otomatik tekrar gönderim yok. Onaylanan, başarısız ve belirsiz sonuçlar kişi bazında ayrılır; alıcıya teslim garantisi verilmez.
- Geri sayım ekran kapalıyken kilit ekranı üstünde bildirim, tam ekran bildirim ve uyandırma kilidiyle öne alınmaya çalışılır; bildirim yoksa uygulama açılmaya çalışılır (Android 10+ yalnız üstte gösterme izni varsa), FSI reddedilirse yüksek öncelikli bildirim kalır; ses/titreşim ve SMS yolu sürer. Bildirimde geri sayım için **İyiyim**, sonuç için **Kapat** eylemi vardır. SMS izni/SIM yoksa hazırlık paneli bunu açıkça söyler. Gerçek kilit ekranı, SIM ve OEM davranışı doğrulanmadı.

</details>

<details>
<summary><b>Telefon ve medya</b></summary>

- **Son aramalar** üzerinde üç favoriye kadar hızlı arama vardır. Geçmiş satırlarında yalnız ahize arama başlatır. **Cevapsız** filtresi ve sayacı reddedilen ya da engellenen çağrıları içermez.
- **Rehber** kişi adlarını Türkçe sıralar. Harf ve favori filtreleri vardır. Parkta isim veya numara yazılabilir. Birden fazla numarası olan kişide ahizeye dokununca hangi hattın aranacağı seçilir. Aynı adı taşıyan farklı kişiler Android kişi kimliğiyle ayrılır.
- **Tuş takımı** park hâlinde üç rakamdan itibaren numara ve T9 isim eşleşmeleri gösterir. Örneğin 232, Ada ile eşleşir. Bir öneri veya son aranan kişi seçilince numara dolar. Çağrıyı yalnız **Ara** başlatır. Sıfıra uzun basmak başa + ekler, silmeye uzun basmak alanı temizler. Sürüş sırasında tuş takımı ve rehbere yazma kilitlidir.
- RideDeck'i varsayılan telefon uygulaması yaparsan arama ekranı da uygulamanın içinde: sessiz, ses yolu (telefon, hoparlör, Bluetooth), ses seviyesi, görüşme tuş takımı
- Ses yolu seçimi sistemin bildirdiği kullanılabilir yollarla sınırlıdır ve onaylandığında güncellenir. Görüşme sırasında TTS anonsları kesilir; Bluetooth kulaklık/araç ses bağlantısı koparsa otomatik müzik devamı durdurulur.
- **Müzik** ekranında kapağın altında ses seviyesi ve ayar düğmeleri, sağda oynatma kontrolleri bulunur. Yüzde, ses değiştirildiğinde kısa süre görünür. Kapak kaydırılarak parça değiştirilebilir. Yönlendirmede uygun bir dönüşe son 500 metre kala oynatma durumu satırı yaklaşan dönüşü gösterir.
- Oynatıcı podcast türünü bildiriyor ve sarma destekliyorsa 15 saniyelik geri ve ileri düğmeleri görünür. Türü belirtilmeyen kayıtta bu mod park hâlinde elle seçilebilir. Manuel seçim parça veya oturum değişince sıfırlanır. Bildirim erişimi gerekir.
- Oturum yokken park hâlindeki ana panelde plak ve oynatıcı adı görünür. Plak veya ad tam ekran müziği açar. Birden çok uyumlu uygulama varsa parkta kaynak seçebilirsin. Seçim müziği başlatmaz. Tek uygulama varsa **Uygulamayı aç** onu oynatma komutu vermeden açar. Android’de yüklü bir oynatıcı bulunamazsa **Oynat** görünmez.
- **Oynat** seçili kaynağı ya da son kullanılan oynatıcıyı sürdürmeyi dener. Oynatıcının oturumu yoksa devam edebilmesi uygulamaya bağlıdır. Sürüşte başka bir uygulama öne getirilmez. Rota açıkken müzik oturumu yoksa harita genişler. Müzik duraklatılınca kapak ve kontroller kalır.
- Mesajları sesli okuma (yalnızca RideDeck ekrandayken)
- Diğer uygulamaların üstünde hız/saat şeridi

</details>

### 🚧 Bilinen sınırlamalar

- **Sahada doğrulanmayanlar:** kaza algılama eşikleri (gerçek kazada denenmedi), gerçek SMS gönderimi ve SIM/operatör davranışı, kilit ekranı/Doze/OEM, varsayılan telefon uygulamasıyken arama ses yolu ve Bluetooth ses/eller serbest, araç içi montajda ısınma ve mini harita pil etkisi, Android 8–10 davranışı, 16 KB runtime, mağaza/Data safety ve sağlayıcı toplam kotası. Güncel liste: [docs/STATUS.md](STATUS.md) ve [docs/RELEASE_READINESS.md](RELEASE_READINESS.md).
- Navigasyon, yer arama ve hava durumu **internet gerektirir**. Önceden indirilmiş harita alanları korunur; **yeni çevrimdışı indirmeler ve mevcut bölge devamı kapalıdır**. [OpenFreeMap koşulları](https://openfreemap.org/tos/) 17 Kasım 2026'da doğrulandı: indirme başına 3.000 karo veya 50 MB, en çok 4 paralel istek ve uygulamayı tanımlayan User-Agent. Uygulama içi sınırlama sağlayıcının tüm kullanıcılar toplamını kanıtlamadığı için mevcut SDK yolunda indirme başlatılmaz; yeni indirme ve devam **BLOCKED** kalır. Devralınan etkin bir indirme listede **Vazgeç** ile kapatılabilir; bu yeni indirme veya devam başlatmaz. SDK'nın `NATIVE_COMPLETE` durumu karo kullanılabilirliği veya sağlayıcı uyumu kanıtı değildir. Rota hesabı ve arama çevrimdışı çalışmaz. Genel servisler garantisizdir.
- Arka plan takibi için yolculuğu uygulama görünürken başlatmak gerekir (navigasyondaki **Başlat / Yola devam** da başlatır). Kesin konum izni ve açık GPS gerekir; overlay izni gerekmez. Bildirimler reddedilmişse uygulamadan veya Android Etkin uygulamalar bölümünden durdurulur. Navigasyon yokken 3 dk hareketsizlikte, 3 dk GPS alınamadığında veya izin/depolama hatasında kapanır. Android zorla durdurduğunda kendiliğinden yeniden başlamaz; yarım kalan kayıt sonraki açılışta toparlanır.
- Açık yolculukta navigasyon ve TTS aynı uygulama süreci içinde ekran/Activity yeniden açılışından bağımsız sürer; ara durakta Yola devam beklenebilir. Bildirimden Bitir rehberliği ve bekleyen rotayı da iptal eder. Süreç ölümü veya zorla durdurma sonrasında geçerli yerel rota geometrisi yalnız önizleme olarak geri gelir; rota kendiliğinden devam etmez. Başlat yalnız taze/hassas GPS ilk 50 m içindeyse açılır; aksi hâlde **Rotayı güncelle** açık eylemi gerekir ve bu çevrimdışı rota hesabı değildir. Çevrimdışı harita indirmesinin gerçek boyutu, süresi ve uçak modunda çizimi ile fiziksel kilit/Doze/OEM ve Bluetooth ses doğrulaması henüz tamamlanmadı.
- Yol kesimi bazında harici canlı trafik, radar uyarısı ve iOS desteği yoktur. CarPlay veya Android Auto entegrasyonu/projeksiyonu yoktur; RideDeck uyumlu herhangi bir Android telefon, tablet veya bağımsız head unit üzerinde çalışan açık kaynak bir panodur.
- SOS/kaza algılama yardımcı bir özelliktir, güvenlik garantisi değildir; uygulama ekrandayken veya başlatılmış bir yolculuk (ön plan servisi) sürerken çalışır. Ekran kapalıyken geri sayım kilit ekranı üstünde bildirim, tam ekran bildirim ve uyandırma kilidiyle öne alınmaya çalışılır; bildirim yoksa uygulama açılmaya çalışılır (Android 10+ yalnız üstte gösterme izni varsa), FSI reddedilirse bildirim kalır ve ses/titreşim/SMS yolu sürer. Bu yollar gerçek kilitli cihazda ve OEM yazılımında doğrulanmadı.

📖 Tasarım kararları ve testler: [Teknik vaka analizi](CASE-STUDY.md) (sonunda English summary)

---

### 🔒 Gizlilik ve izinler

RideDeck hesabı veya uygulamaya ait sunucu yok; yolculuk kayıtları ve ayarlar cihazda tutulur, Android yedeklemesi kapalıdır (`dataExtractionRules` ve `allowBackup=false`). Bu, konumun cihazdan hiç çıkmadığı anlamına gelmez: çevrimiçi özellikler görünen harita bölgesini (OpenFreeMap), arama metnini (Nominatim, yalnızca Ara'ya basınca), rota uç noktalarını, hesaplanan rota çizgisini ve son konum noktalarını (Valhalla, `X-Client-Id`), yaklaşık konumu (Open-Meteo, 1 km) ve benzinlik sorgusunu (Nominatim/Overpass) gönderir; bu servisler IP adresini de görebilir. Kayıtlı iz dosyası dışa aktarılmaz. Sistem TTS motorunda ağ gerektiren bir ses seçilirse okunacak metin motor sağlayıcısında işlenebilir; kilit ekranında gizli bildirim okunmaz, özel içerik yalnız uygulama içinde gösterilir. Veri akışının tamamı: [ARCHITECTURE.md](ARCHITECTURE.md).

SOS yalnızca sen açarsan çalışır ve `SEND_SMS` izni ister. SOS kişileri sistem kişi seçicisiyle eklenir ve bu seçici `READ_CONTACTS` izni gerektirmez; uygulamanın telefon/rehber özelliği (son aramalar, rehber listesi, arayan adı) ise `READ_CONTACTS` izni ister. Varsayılan SMS SIM'i seçili olmalıdır; SMS izni, SIM veya kişi yoksa hazırlık görünümü bunu söyler. Uzun metin birden çok SMS parçasına bölünebilir ve operatörün SMS ücreti uygulanabilir. Gönderim onayı alıcıya teslim onayı değildir; belirsiz sonucu yeniden göndermek aynı mesajı çoğaltabilir. Kaza algılama, kilit ekranı ve OEM sınırları yukarıda ve [SECURITY.md](../SECURITY.md) içindedir; bu özellik bir güvenlik garantisi değildir.

### ⚠️ Güvenlik notu

> [!WARNING]
> Bu uygulama sürüş sırasında dikkat dağıtabilir. Telefonu sabitle, ayarları park halindeyken yap ve trafik kurallarına uy. Yazılım garantisiz sunulur (Apache 2.0).

### 🗺️ Kullanılan servisler ve atıflar

- Harita verisi © [OpenStreetMap](https://www.openstreetmap.org/copyright) katkıda bulunanlar (ODbL)
- Harita karoları: [OpenFreeMap](https://openfreemap.org); harita motoru: [MapLibre Native](https://maplibre.org)
- Adres arama: [Nominatim](https://nominatim.org) (genel sunucu; kullanım politikasına uygun olarak yalnızca Ara'ya basınca sorgular)
- Rota: [Valhalla](https://github.com/valhalla/valhalla) genel sunucusu (`valhalla1.openstreetmap.de`)
- Hava durumu: [Open-Meteo](https://open-meteo.com) (ücretsiz, anahtarsız; ticari olmayan kullanım)
- Benzinlikler: [Overpass API](https://overpass-api.de) genel sunucuları (aynı anda en çok iki farklı operatöre sorulur; ilk iyi yanıt kullanılır) ve Nominatim

Bunlar ücretsiz, garantisiz genel servislerdir. Yoğun veya ticari kullanım için kendi sunucunu kur. Uygulama içi hız sınırlama ve önbellek sağlayıcıların tüm kullanıcılar toplamındaki kotasını kanıtlamaz; ayrıntılı üçüncü taraf bildirimleri [NOTICE](../NOTICE) içindedir.
