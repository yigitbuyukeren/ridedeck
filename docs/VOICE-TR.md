# RideDeck Türkçe navigasyon kayıt listesi

Bu liste kayıt öncesi bir taslaktır. Uygulamadaki ses motorunu değiştirmez. Cadde ve sokak adları okunmaz. Bu taslakta yer, işletme, kişi, hedef adı ve serbest tabela metni de kullanılmıyor. Dil Türkçe, mesafeler metriktir.

## Hangi durumda konuşmalı?

| Durum | Yayımlanmış davranış | RideDeck'teki fark ve öneri |
|---|---|---|
| İki yakın çıkış | [Google Haritalar](https://blog.google/products-and-platforms/products/maps/ask-maps-immersive-navigation/) ABD'de tanıttığı sürümde önceki çıkışı geçip sonrakini almayı tarif ediyor. | Rotadaki sonraki iki manevra, geçilecek iki çıkış anlamına gelmez. Aradaki çıkış ayrıca doğrulanmadıkça “bu çıkışı geçin” demeyin. |
| Doğru şeride geçiş | [Google](https://support.google.com/maps/answer/3273406?hl=en&co=GENIE.Platform%3DAndroid) sesli şerit yönlendirmesini listeliyor. [Yandex Navi](https://yandex.com.tr/support/navigator/tr/route-movement) karmaşık kavşakta şerit sırasını ve sonraki dönüşü birlikte söyleyebiliyor. | [Şeritler](../app/src/main/java/com/ridedeck/app/data/JunctionInfo.kt) soldan sağa sıralı. Gösterimden ayrı olarak, yalnız tek bir şerit açıkça öne çıkıyorsa “sağdan ikinci” gibi konum kullanın. “Sağdaki iki şeritten biri” farklı bir seçimdir. |
| Dönüşü ayırt etme | [Yandex](https://yandex.com.tr/support/navigator/tr/route-hints) çıkış numarası, yön, belirgin yer ve en son yol adını önceliklendiriyor. [Google](https://blog.google/products-and-platforms/products/maps/gemini-navigation-features-landmark-lens/) ABD'de yoldan görülebilen yerleri kullanıyor. | Tabela numarası ile kavşaktaki çıkış sırasını ayırın. Tabela numarası ve yol kodu aynı listede saklanıyor. İncelenen modelde bağımsız doğrulama yok. Yol adı olmadan güvenilir mesafe ve yön yeterlidir. |
| Gereksiz tekrar | [Yandex](https://yandex.com.tr/support/navigator/tr/settings-app) beş kullanımdan sonra bilinen rotada bazı ek uyarıları varsayılan olarak azaltıyor. [Waze](https://blog.google/waze/waze-updates-gemini-motorcycle-mode/) kısa anons modunda kritik uyarıları koruyor. | RideDeck beş saniyeden yakın son tekrarı eliyor. Basit dönüşte aynı komutu tekrarlamak yerine karmaşık ayrımlara öncelik verilebilir. |
| Komut süresi | [Yandex MapKit](https://yandex.com/maps-api/docs/mapkit/com/yandex/mapkit/annotations/Speaker.html) anons süresini saniye olarak alabiliyor. [OsmAnd](https://osmand.net/docs/technical/algorithms/voice-prompt-triggering/) ses gecikmesini zamanlamada hesaba katıyor. | Her kaydın süresini üretimden sonra ölçün. Uzun şerit ve kavşak cümlesini hazırlıkta, kısa komutu dönüşte kullanın. |

Google ve Yandex'in tüm dönüşler için geçerli sabit mesafe eşikleri bu kaynaklarda yer almıyor. Yandex'teki 700, 500 ve 60 metre örnek cümlelerdir. SDK özellikleri her ülkede aynı anonsun çalındığını göstermez.

**45 km/sa sabit hız örneği.** RideDeck'te ilk eşik 562,5 m, yakın eşik 137,5 m, son eşik 37,5 m. OsmAnd'ın varsayılan araç profilinde karşılıkları yaklaşık 1.438 m, 275 m ve 83 m. Bunlar tetikleme eşikleridir. RideDeck ilk mesafeyi yuvarlar ve konum örneğinin gelişine göre seslendirir. Üç aşamanın tamamı her dönüşte çalmaz.

**İlk deneme** için `d_300`, `right`, `then_left`, `d_400`, `circle_2` ve `arrived` kayıtlarını üretin. İlk iki parçayı art arda dinleyin. “Üç yüz metre sonra” ifadesi cümle bitmiş gibi duyulmamalı. “Sağa dönün” tek başına da doğal olmalı.

## Kayıt yönergesi

> Türkiye Türkçesiyle, sakin ve anlaşılır bir navigasyon sesiyle oku. Aynı konuşmacıyı, tonu, mikrofon mesafesini ve orta tempoyu koru. Yönleri ve sayıları belirgin söyle. Sonunda nokta olmayan metinlerde cümle devam edecekmiş gibi oku. Noktalı cümleyi doğal biçimde bitir. Yalnız verilen metni oku. Sözcük ekleme. Müzik, efekt ve arka plan sesi kullanma.

Her satır ayrı bir kayıt. Yalnız **Metin** sütununu okutun. Dosya adını **Kimlik** sütunundan alın, örneğin `d_300.wav`. Tüm kayıtlarda aynı ses ayarlarını kullanın. Önerilen teslim biçimi tek kanallı PCM WAV, 24 kHz, 16 bit. İlk ve son heceleri kırpmayın. Parça birleşiminde fazladan sessizlik bırakmayın. “U” harfi Türkçedeki “u” sesiyle okunur.

- **ana** · 86 kayıt. Manevralar, 150 m–2 km ön uyarıları, 1–8. çıkışlar, varış, ara durak, rota ve konum durumları.
- **ek** · 104 kayıt. Kısa mesafeler, ilave kavşaklar, tek parça “şimdi” ve “ardından” komutları, şeritler, yol türleri, devam mesafeleri ve durum seçenekleri. Bu seçeneklerin bazıları yeni tetikleme mantığı gerektirir.
- **uyari** · 21 kayıt. Navigasyondan bağımsız sürüş uyarıları. Sayısal hız yalnız doğru birim ve birebir limit eşleşmesinde okunur. Aksi hâlde doğrulanmış aşım için `overspeed` yeterlidir.

## Birleştirme kuralları

1. Veriyi [rota modelinden](../app/src/main/java/com/ridedeck/app/data/RouteRepository.kt) alın. `type` Valhalla manevra kodudur. Serbest metin alanlarını (`verbal`, `alert`, `postVerbal`, `instruction`, `streetNames`, `sign`) bu pakete eklemeyin. Yalnız ad değişiyorsa (7), kod yoksa (0) veya desteklenmiyorsa susun. Yön tahmin etmeyin.
2. [Mesafe ve zamanlama](../app/src/main/java/com/ridedeck/app/data/GuidanceMath.kt) için uzak uyarıda yuvarlanmış metreyle `d_<metre>` seçin. Ardına manevrayı ekleyin. Yakın uyarıda manevra tek başına yeterlidir. Son uyarıda varsa `now_*` kullanın. Tekrar engeli, çağrı önceliği ve hız eşiklerini [mevcut denetleyici](../app/src/main/java/com/ridedeck/app/data/NavigationController.kt) belirler. 20–140 m ek kayıtları mevcut uzak uyarı için gerekmez. Mil ve fit değerlerini metre gibi okumayın.
3. Sonraki manevra 250 metreden yakınsa ve varış değilse `then_*` veya `then` + manevra seçin. İkisini birlikte kullanmayın. Dönüş sonrası `post_*` yalnız uyumlu mesafede çalınır. Eşleşme yoksa `continue_route` kullanın. “Sonra” ile biten parçaları “boyunca” yerine kullanmayın.
4. Döner kavşağa girişte (26) `roundaboutExit` değerini kullanın. Numaralı kayıt yoksa `circle_in` seçin. Çıkışta (27) `circle_out` yalnız çıkış anında çalınır. 26 ve onu izleyen 27’yi tek anonsa zincirlemeyin. Çıkış numarası uydurmayın.
5. `isStop` önceliklidir. Uzakta `d_*` + `stop_far`, yakında `stop_ahead`, durakta `stop_arrived` kullanın. Son hedef için sırasıyla `dest_far*`, `ahead*`, `arrived*` seçin. Sağ ve sol bilgisi yoksa yönsüz kaydı kullanın. Varış gerçekleşmeden “ulaştınız” çalmayın.
6. Şerit, yol türü, ters yön ve sürüş uyarılarını yalnız ilgili veri doğrulandığında kullanın. Bir sağ dönüş, sağ şeridi kullanma talimatı vermek için yeterli değildir. Dinamik mesajlar, acil durum geri sayımı ve İngilizce sesler kapsam dışıdır.

## Örnek dinleme sırası

Her satır bağımsız bir örnektir. Artı işareti klipleri sırayla çalmayı gösterir.

| Durum | Kimlikler | Duyulacak anons |
|---|---|---|
| Uzak dönüş | d_300 + right | Üç yüz metre sonra sağa dönün. |
| Yakın dönüş | right | Sağa dönün. |
| Son uyarı | now_right | Şimdi sağa dönün. |
| Peş peşe dönüş | right + then_left | Sağa dönün. Ardından sola dönün. |
| Tek uygun şerit | lane_second_right + then_left | Sağdan ikinci şeridi kullanın. Ardından sola dönün. |
| İki uygun şerit | lanes_right_2 | Sağdaki iki şeritten birini kullanın. |
| Bağlaçla | left + then + circle_3 | Sola dönün. Ardından döner kavşaktan üçüncü çıkışı kullanın. |
| Yol ayrımı | d_500 + keep_left | Beş yüz metre sonra solda kalın. |
| Bağlantı yolu | d_800 + ramp_right | Sekiz yüz metre sonra sağdaki bağlantı yoluna girin. |
| Çıkış | d_1500 + exit_left | Bir buçuk kilometre sonra soldaki çıkışı kullanın. |
| Kavşak | d_400 + circle_2 | Dört yüz metre sonra döner kavşaktan ikinci çıkışı kullanın. |
| Kavşaktan çıkış | circle_out | Döner kavşaktan çıkın. |
| Dönüş sonrası | post_5000 | Beş kilometre boyunca bu yolda devam edin. |
| Ara durak | d_200 + stop_far | İki yüz metre sonra ara durağa ulaşacaksınız. |
| Hedef sağda | d_250 + dest_far_right | İki yüz elli metre sonra hedefiniz sağda kalacak. |
| Varış | arrived_right | Hedefinize ulaştınız. Hedefiniz sağda. |
| Yeniden hesaplama | reroute | Rota yeniden hesaplanıyor. |
| Ad değişikliği | — | Sessiz |
| Kavşak numarası yok | circle_in | Döner kavşağa girin. |
| Uzak hedef | d_1000 + dest_far | Bir kilometre sonra hedefinize ulaşacaksınız. |
| U dönüşü | d_450 + uturn_left | Dört yüz elli metre sonra soldan U dönüşü yapın. |
| Feribot | d_2000 + ferry_in | İki kilometre sonra feribota binin. |

## Kayıt verisi

| Paket | Kimlik | Grup | Seçim | Metin |
|---|---|---|---|---|
| ana | then | Bağlaç | diğer ikinci manevralar | Ardından |
| ana | ahead | Durum | type 4 | Hedefinize yaklaşıyorsunuz. |
| ana | ahead_right | Durum | type 5 | Hedefiniz sağda. |
| ana | ahead_left | Durum | type 6 | Hedefiniz solda. |
| ana | arrived | Durum | varış | Hedefinize ulaştınız. |
| ana | stop_ahead | Durum | ara durak yakın | Ara durağa yaklaşıyorsunuz. |
| ana | stop_arrived | Durum | ara durak varış | Ara durağa ulaştınız. |
| ana | reroute | Durum | yeniden hesaplama | Rota yeniden hesaplanıyor. |
| ana | updated | Durum | güncelleme | Rota güncellendi. |
| ana | unavailable | Durum | güncelleme hatası | Rota güncellenemiyor. |
| ana | wrong_way | Durum | ters yön | Ters yöndesiniz. Güvenli ve izin verilen bir yerde U dönüşü yapın. |
| ana | continue_route | Durum | manevra sonrası | Bu yolda devam edin. |
| ana | circle_1 | Kavşak | type 26 / 1 | Döner kavşaktan birinci çıkışı kullanın. |
| ana | circle_2 | Kavşak | type 26 / 2 | Döner kavşaktan ikinci çıkışı kullanın. |
| ana | circle_3 | Kavşak | type 26 / 3 | Döner kavşaktan üçüncü çıkışı kullanın. |
| ana | circle_4 | Kavşak | type 26 / 4 | Döner kavşaktan dördüncü çıkışı kullanın. |
| ana | circle_5 | Kavşak | type 26 / 5 | Döner kavşaktan beşinci çıkışı kullanın. |
| ana | circle_6 | Kavşak | type 26 / 6 | Döner kavşaktan altıncı çıkışı kullanın. |
| ana | circle_7 | Kavşak | type 26 / 7 | Döner kavşaktan yedinci çıkışı kullanın. |
| ana | circle_8 | Kavşak | type 26 / 8 | Döner kavşaktan sekizinci çıkışı kullanın. |
| ana | circle_in | Kavşak | type 26 / diğer | Döner kavşağa girin. |
| ana | circle_out | Kavşak | type 27 | Döner kavşaktan çıkın. |
| ana | track_error | Konum | takip hatası | Konum alınamadığı için navigasyon durdu. |
| ana | location_off | Konum | konum kapalı | Konum hizmeti kapatıldığı için navigasyon durdu. |
| ana | permission_lost | Konum | izin kaldırıldı | Konum izni kaldırıldığı için navigasyon durdu. |
| ana | start | Manevra | type 1 | Rotayı takip edin. |
| ana | start_right | Manevra | type 2 | Sağa doğru ilerleyin. |
| ana | start_left | Manevra | type 3 | Sola doğru ilerleyin. |
| ana | straight | Manevra | type 8 | Düz devam edin. |
| ana | slight_right | Manevra | type 9 | Hafif sağa dönün. |
| ana | right | Manevra | type 10 | Sağa dönün. |
| ana | sharp_right | Manevra | type 11 | Sağa keskin dönüş yapın. |
| ana | uturn_right | Manevra | type 12 | Sağdan U dönüşü yapın. |
| ana | uturn_left | Manevra | type 13 | Soldan U dönüşü yapın. |
| ana | sharp_left | Manevra | type 14 | Sola keskin dönüş yapın. |
| ana | left | Manevra | type 15 | Sola dönün. |
| ana | slight_left | Manevra | type 16 | Hafif sola dönün. |
| ana | ramp | Manevra | type 17 | Bağlantı yoluna girin. |
| ana | ramp_right | Manevra | type 18 | Sağdaki bağlantı yoluna girin. |
| ana | ramp_left | Manevra | type 19 | Soldaki bağlantı yoluna girin. |
| ana | exit_right | Manevra | type 20 | Sağdaki çıkışı kullanın. |
| ana | exit_left | Manevra | type 21 | Soldaki çıkışı kullanın. |
| ana | keep_straight | Manevra | type 22 | Yol ayrımında düz devam edin. |
| ana | keep_right | Manevra | type 23 | Sağda kalın. |
| ana | keep_left | Manevra | type 24 | Solda kalın. |
| ana | merge | Manevra | type 25 | Trafiğe katılın. |
| ana | merge_right | Manevra | type 37 | Sağdaki trafiğe katılın. |
| ana | merge_left | Manevra | type 38 | Soldaki trafiğe katılın. |
| ana | ferry_in | Manevra | type 28 | Feribota binin. |
| ana | ferry_out | Manevra | type 29 | Feribottan inin. |
| ana | d_150 | Mesafe | 150 m | Yüz elli metre sonra |
| ana | d_160 | Mesafe | 160 m | Yüz altmış metre sonra |
| ana | d_170 | Mesafe | 170 m | Yüz yetmiş metre sonra |
| ana | d_180 | Mesafe | 180 m | Yüz seksen metre sonra |
| ana | d_190 | Mesafe | 190 m | Yüz doksan metre sonra |
| ana | d_200 | Mesafe | 200 m | İki yüz metre sonra |
| ana | d_250 | Mesafe | 250 m | İki yüz elli metre sonra |
| ana | d_300 | Mesafe | 300 m | Üç yüz metre sonra |
| ana | d_350 | Mesafe | 350 m | Üç yüz elli metre sonra |
| ana | d_400 | Mesafe | 400 m | Dört yüz metre sonra |
| ana | d_450 | Mesafe | 450 m | Dört yüz elli metre sonra |
| ana | d_500 | Mesafe | 500 m | Beş yüz metre sonra |
| ana | d_550 | Mesafe | 550 m | Beş yüz elli metre sonra |
| ana | d_600 | Mesafe | 600 m | Altı yüz metre sonra |
| ana | d_650 | Mesafe | 650 m | Altı yüz elli metre sonra |
| ana | d_700 | Mesafe | 700 m | Yedi yüz metre sonra |
| ana | d_750 | Mesafe | 750 m | Yedi yüz elli metre sonra |
| ana | d_800 | Mesafe | 800 m | Sekiz yüz metre sonra |
| ana | d_850 | Mesafe | 850 m | Sekiz yüz elli metre sonra |
| ana | d_900 | Mesafe | 900 m | Dokuz yüz metre sonra |
| ana | d_950 | Mesafe | 950 m | Dokuz yüz elli metre sonra |
| ana | d_1000 | Mesafe | 1000 m | Bir kilometre sonra |
| ana | d_1100 | Mesafe | 1100 m | Bin yüz metre sonra |
| ana | d_1200 | Mesafe | 1200 m | Bin iki yüz metre sonra |
| ana | d_1300 | Mesafe | 1300 m | Bin üç yüz metre sonra |
| ana | d_1400 | Mesafe | 1400 m | Bin dört yüz metre sonra |
| ana | d_1500 | Mesafe | 1500 m | Bir buçuk kilometre sonra |
| ana | d_1600 | Mesafe | 1600 m | Bin altı yüz metre sonra |
| ana | d_1700 | Mesafe | 1700 m | Bin yedi yüz metre sonra |
| ana | d_1800 | Mesafe | 1800 m | Bin sekiz yüz metre sonra |
| ana | d_1900 | Mesafe | 1900 m | Bin dokuz yüz metre sonra |
| ana | d_2000 | Mesafe | 2000 m | İki kilometre sonra |
| ana | dest_far | Varış | uzak / type 4 | Hedefinize ulaşacaksınız. |
| ana | dest_far_right | Varış | uzak / type 5 | Hedefiniz sağda kalacak. |
| ana | dest_far_left | Varış | uzak / type 6 | Hedefiniz solda kalacak. |
| ana | stop_far | Varış | uzak / ara durak | Ara durağa ulaşacaksınız. |
| ek | then_straight | Ardışık | type 8 | Ardından düz devam edin. |
| ek | then_slight_right | Ardışık | type 9 | Ardından hafif sağa dönün. |
| ek | then_right | Ardışık | type 10 | Ardından sağa dönün. |
| ek | then_sharp_right | Ardışık | type 11 | Ardından sağa keskin dönüş yapın. |
| ek | then_sharp_left | Ardışık | type 14 | Ardından sola keskin dönüş yapın. |
| ek | then_left | Ardışık | type 15 | Ardından sola dönün. |
| ek | then_slight_left | Ardışık | type 16 | Ardından hafif sola dönün. |
| ek | then_ramp_right | Ardışık | type 18 | Ardından sağdaki bağlantı yoluna girin. |
| ek | then_ramp_left | Ardışık | type 19 | Ardından soldaki bağlantı yoluna girin. |
| ek | then_exit_right | Ardışık | type 20 | Ardından sağdaki çıkışı kullanın. |
| ek | then_exit_left | Ardışık | type 21 | Ardından soldaki çıkışı kullanın. |
| ek | then_keep_right | Ardışık | type 23 | Ardından sağda kalın. |
| ek | then_keep_left | Ardışık | type 24 | Ardından solda kalın. |
| ek | post_400 | Devam | 400 m | Dört yüz metre boyunca bu yolda devam edin. |
| ek | post_500 | Devam | 500 m | Beş yüz metre boyunca bu yolda devam edin. |
| ek | post_600 | Devam | 600 m | Altı yüz metre boyunca bu yolda devam edin. |
| ek | post_700 | Devam | 700 m | Yedi yüz metre boyunca bu yolda devam edin. |
| ek | post_800 | Devam | 800 m | Sekiz yüz metre boyunca bu yolda devam edin. |
| ek | post_900 | Devam | 900 m | Dokuz yüz metre boyunca bu yolda devam edin. |
| ek | post_1000 | Devam | 1000 m | Bir kilometre boyunca bu yolda devam edin. |
| ek | post_1500 | Devam | 1500 m | Bir buçuk kilometre boyunca bu yolda devam edin. |
| ek | post_2000 | Devam | 2000 m | İki kilometre boyunca bu yolda devam edin. |
| ek | post_3000 | Devam | 3000 m | Üç kilometre boyunca bu yolda devam edin. |
| ek | post_4000 | Devam | 4000 m | Dört kilometre boyunca bu yolda devam edin. |
| ek | post_5000 | Devam | 5000 m | Beş kilometre boyunca bu yolda devam edin. |
| ek | post_6000 | Devam | 6000 m | Altı kilometre boyunca bu yolda devam edin. |
| ek | post_7000 | Devam | 7000 m | Yedi kilometre boyunca bu yolda devam edin. |
| ek | post_8000 | Devam | 8000 m | Sekiz kilometre boyunca bu yolda devam edin. |
| ek | post_9000 | Devam | 9000 m | Dokuz kilometre boyunca bu yolda devam edin. |
| ek | post_10000 | Devam | 10000 m | On kilometre boyunca bu yolda devam edin. |
| ek | post_15000 | Devam | 15000 m | On beş kilometre boyunca bu yolda devam edin. |
| ek | post_20000 | Devam | 20000 m | Yirmi kilometre boyunca bu yolda devam edin. |
| ek | post_25000 | Devam | 25000 m | Yirmi beş kilometre boyunca bu yolda devam edin. |
| ek | post_30000 | Devam | 30000 m | Otuz kilometre boyunca bu yolda devam edin. |
| ek | post_40000 | Devam | 40000 m | Kırk kilometre boyunca bu yolda devam edin. |
| ek | post_50000 | Devam | 50000 m | Elli kilometre boyunca bu yolda devam edin. |
| ek | post_75000 | Devam | 75000 m | Yetmiş beş kilometre boyunca bu yolda devam edin. |
| ek | post_100000 | Devam | 100000 m | Yüz kilometre boyunca bu yolda devam edin. |
| ek | route_start | Durum | başlat | Navigasyon başladı. |
| ek | route_resume | Durum | sürdür | Navigasyon devam ediyor. |
| ek | route_end | Durum | bitir | Navigasyon sona erdi. |
| ek | off_route | Durum | sapma | Rotadan çıktınız. |
| ek | back_route | Durum | geri dönüş | Yeniden rotadasınız. |
| ek | no_route | Durum | rota yok | Uygun bir rota bulunamadı. |
| ek | signal_lost | Durum | sinyal yok | Konum sinyali kayboldu. |
| ek | signal_back | Durum | sinyal var | Konum sinyali yeniden alındı. |
| ek | waiting | Durum | ilk konum | Konumunuz belirleniyor. |
| ek | offline | Durum | bağlantı kesildi | İnternet bağlantısı kesildi. |
| ek | stop_resume | Durum | ara durak sonrası | Bir sonraki durağa doğru ilerleyin. |
| ek | final_resume | Durum | son etap | Hedefinize doğru ilerleyin. |
| ek | arrived_right | Durum | varış sağ | Hedefinize ulaştınız. Hedefiniz sağda. |
| ek | arrived_left | Durum | varış sol | Hedefinize ulaştınız. Hedefiniz solda. |
| ek | circle_9 | Kavşak | type 26 / 9 | Döner kavşaktan dokuzuncu çıkışı kullanın. |
| ek | circle_10 | Kavşak | type 26 / 10 | Döner kavşaktan onuncu çıkışı kullanın. |
| ek | circle_11 | Kavşak | type 26 / 11 | Döner kavşaktan on birinci çıkışı kullanın. |
| ek | circle_12 | Kavşak | type 26 / 12 | Döner kavşaktan on ikinci çıkışı kullanın. |
| ek | d_20 | Mesafe | 20 m | Yirmi metre sonra |
| ek | d_30 | Mesafe | 30 m | Otuz metre sonra |
| ek | d_40 | Mesafe | 40 m | Kırk metre sonra |
| ek | d_50 | Mesafe | 50 m | Elli metre sonra |
| ek | d_60 | Mesafe | 60 m | Altmış metre sonra |
| ek | d_70 | Mesafe | 70 m | Yetmiş metre sonra |
| ek | d_80 | Mesafe | 80 m | Seksen metre sonra |
| ek | d_90 | Mesafe | 90 m | Doksan metre sonra |
| ek | d_100 | Mesafe | 100 m | Yüz metre sonra |
| ek | d_110 | Mesafe | 110 m | Yüz on metre sonra |
| ek | d_120 | Mesafe | 120 m | Yüz yirmi metre sonra |
| ek | d_130 | Mesafe | 130 m | Yüz otuz metre sonra |
| ek | d_140 | Mesafe | 140 m | Yüz kırk metre sonra |
| ek | now_right | Son uyarı | type 10 | Şimdi sağa dönün. |
| ek | now_uturn_right | Son uyarı | type 12 | Şimdi sağdan U dönüşü yapın. |
| ek | now_uturn_left | Son uyarı | type 13 | Şimdi soldan U dönüşü yapın. |
| ek | now_left | Son uyarı | type 15 | Şimdi sola dönün. |
| ek | now_ramp_right | Son uyarı | type 18 | Şimdi sağdaki bağlantı yoluna girin. |
| ek | now_ramp_left | Son uyarı | type 19 | Şimdi soldaki bağlantı yoluna girin. |
| ek | now_exit_right | Son uyarı | type 20 | Şimdi sağdaki çıkışı kullanın. |
| ek | now_exit_left | Son uyarı | type 21 | Şimdi soldaki çıkışı kullanın. |
| ek | now_keep_right | Son uyarı | type 23 | Şimdi sağda kalın. |
| ek | now_keep_left | Son uyarı | type 24 | Şimdi solda kalın. |
| ek | now_circle_out | Son uyarı | type 27 | Şimdi döner kavşaktan çıkın. |
| ek | lane_right | Şerit | sağ tek | Sağ şeridi kullanın. |
| ek | lane_second_right | Şerit | sağdan 2. | Sağdan ikinci şeridi kullanın. |
| ek | lane_second_left | Şerit | soldan 2. | Soldan ikinci şeridi kullanın. |
| ek | lane_third_right | Şerit | sağdan 3. | Sağdan üçüncü şeridi kullanın. |
| ek | lane_third_left | Şerit | soldan 3. | Soldan üçüncü şeridi kullanın. |
| ek | lane_left | Şerit | sol tek | Sol şeridi kullanın. |
| ek | lane_middle | Şerit | orta tek | Orta şeridi kullanın. |
| ek | lanes_right_2 | Şerit | sağ iki | Sağdaki iki şeritten birini kullanın. |
| ek | lanes_left_2 | Şerit | sol iki | Soldaki iki şeritten birini kullanın. |
| ek | lanes_middle_2 | Şerit | orta iki | Ortadaki iki şeritten birini kullanın. |
| ek | lanes_right_3 | Şerit | sağ üç | Sağdaki üç şeritten birini kullanın. |
| ek | lanes_left_3 | Şerit | sol üç | Soldaki üç şeritten birini kullanın. |
| ek | lane_stay | Şerit | şerit koru | Şeridinizde kalın. |
| ek | motorway_in | Yol | otoyol girişi | Otoyola girin. |
| ek | motorway_out | Yol | otoyol çıkışı | Otoyoldan çıkın. |
| ek | service_road | Yol | yan yol | Yan yola girin. |
| ek | main_road | Yol | ana yol | Ana yola katılın. |
| ek | stay_road | Yol | mevcut yol | Bulunduğunuz yolda kalın. |
| ek | underpass | Yol | alt geçit | Alt geçidi kullanın. |
| ek | overpass | Yol | üst geçit | Üst geçidi kullanın. |
| ek | uturn | Yol | yönsüz dönüş | U dönüşü yapın. |
| ek | tunnel_in | Yol | tünel | Tünele girin. |
| ek | toll_ahead | Yol | ücretli kesim | İleride ücretli yol var. |
| ek | toll_gate | Yol | gişe | Gişelere yaklaşıyorsunuz. |
| uyari | limit_10 | Hız | 10 km/sa | Hız sınırı saatte on kilometre. Yavaşlayın. |
| uyari | limit_20 | Hız | 20 km/sa | Hız sınırı saatte yirmi kilometre. Yavaşlayın. |
| uyari | limit_30 | Hız | 30 km/sa | Hız sınırı saatte otuz kilometre. Yavaşlayın. |
| uyari | limit_40 | Hız | 40 km/sa | Hız sınırı saatte kırk kilometre. Yavaşlayın. |
| uyari | limit_50 | Hız | 50 km/sa | Hız sınırı saatte elli kilometre. Yavaşlayın. |
| uyari | limit_60 | Hız | 60 km/sa | Hız sınırı saatte altmış kilometre. Yavaşlayın. |
| uyari | limit_70 | Hız | 70 km/sa | Hız sınırı saatte yetmiş kilometre. Yavaşlayın. |
| uyari | limit_80 | Hız | 80 km/sa | Hız sınırı saatte seksen kilometre. Yavaşlayın. |
| uyari | limit_82 | Hız | 82 km/sa | Hız sınırı saatte seksen iki kilometre. Yavaşlayın. |
| uyari | limit_90 | Hız | 90 km/sa | Hız sınırı saatte doksan kilometre. Yavaşlayın. |
| uyari | limit_100 | Hız | 100 km/sa | Hız sınırı saatte yüz kilometre. Yavaşlayın. |
| uyari | limit_110 | Hız | 110 km/sa | Hız sınırı saatte yüz on kilometre. Yavaşlayın. |
| uyari | limit_120 | Hız | 120 km/sa | Hız sınırı saatte yüz yirmi kilometre. Yavaşlayın. |
| uyari | limit_130 | Hız | 130 km/sa | Hız sınırı saatte yüz otuz kilometre. Yavaşlayın. |
| uyari | limit_140 | Hız | 140 km/sa | Hız sınırı saatte yüz kırk kilometre. Yavaşlayın. |
| uyari | curve | Sürüş | keskin viraj | İleride keskin viraj var. Yavaşlayın. |
| uyari | overspeed | Sürüş | limit aşımı | Hız sınırını aştınız. Yavaşlayın. |
| uyari | rain | Sürüş | yağış başladı | Yağmur başlıyor. Dikkatli olun. |
| uyari | rain_soon | Sürüş | yaklaşan yağış | Birazdan yağmur bekleniyor. |
| uyari | ice | Sürüş | buzlanma riski | Yolda buzlanma olabilir. Dikkatli olun. |
| uyari | thermal | Sürüş | ısınma | Telefon çok ısındı. |

## Kaynaklar

Manevralar [Valhalla Directions](https://github.com/valhalla/valhalla/blob/master/proto/descriptors/directions.proto) kodlarıyla eşleştirildi. [Google Routes Maneuver](https://developers.google.com/maps/documentation/routes/reference/rest/v2/TopLevel/computeRoutes#Maneuver) sınıfları kapsam kontrolünde kullanıldı. Türkçe metinler RideDeck için hazırlandı.
