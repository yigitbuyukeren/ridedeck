# RideDeck Türkçe navigasyon kayıt listesi · v2

**Kayıt için yalnız [Üretim listesi](#üretim-listesi) bölümündeki 172 satırı kullanın.** Her kimlik tek bir ses dosyasıdır. Örnek cümleler aynı kayıtların birleşimidir. Bekleyen metinler ve eski kimlikler toplu üretime girmez.

| Paket | Kayıt | Kapsam |
|---|---:|---|
| rota | 131 | 32 mesafe, 39 devam cümlesi ve 60 manevra, varış, bağlantı veya durum kaydı |
| serit | 17 | Tek şeridin konumu ve birlikte kullanılabilen şerit grupları |
| uyari | 24 | Viraj, hız, tünel, ücretli yol, hava ve cihaz uyarıları |

Bu belge Türkçe ve metrik bir ses paketi tanımlar. Çalma kuralları gelecekteki entegrasyon içindir. Uygulamada hâlen sistem TTS'i kullanılıyor. Şerit, tünel, ücretli kesim ve yaklaşan hız sınırı düşüşü gibi bazı veriler bugün görsel olarak kullanılıyor. Bu dosya onları seslendirmeyi etkinleştirmez.

## Ses üretimi

Yalnız **Metin** sütununu okutun. Dosya adı kimlik ve uzantıdan oluşur, örneğin `d_300.wav`. Her kayıtta aynı konuşmacı, hız ve ses ayarlarını kullanın. Önerilen ana dosya biçimi tek kanallı PCM WAV, 24 kHz, 16 bit. Okuma talimatını seslendirmeyin.

> Türkiye Türkçesiyle, sakin ve anlaşılır bir navigasyon sesiyle oku. Sağ ve sol sözcüklerini belirgin söyle. Sayıları doğal bir ritimle oku. Noktasız biten metinlerde bir sonraki kelimeyi bekler gibi tonunu açık bırak. Noktalı cümleleri doğal biçimde bitir. U dönüşündeki harfi Türkçe “u” diye oku. Yalnız verilen metni oku. Müzik, efekt veya ek sözcük kullanma.

Önce `d_300`, `right`, `then`, `left`, `d_400`, `circle_2`, `lane_second_right`, `arrived` ile birleşimleri sınayın. İlk ve son heceyi kesmeyin. “Sonra” ve “ardından” tek başına çalınmaz. Üretimden sonra dosya sürelerini ölçün. Birleşik cümle manevraya yetişmiyorsa ikincil bilgiyi çıkarın. Geçmiş manevrayı tekrar okumayın.

## Kayıt seçimi

- **Adlar.** [Rota modelindeki](../app/src/main/java/com/ridedeck/app/data/RouteRepository.kt) yapılandırılmış alanları kullanın. Ses girdisine cadde, sokak, yer, işletme, hedef veya kişi adı eklemeyin. `alert`, `verbal`, `postVerbal`, `instruction`, `streetNames` ve tabela metni bu paket için yedek ses kaynağı değildir. Ekrandaki adlar korunur.
- **Başlangıç.** [Valhalla CreateStartManeuver](https://github.com/valhalla/valhalla/blob/master/src/odin/maneuversbuilder.cc) tip 2 ve 3'ü başlangıç noktasının yol tarafına göre seçer. 1, 2 ve 3 için yalnız ilk başlatmada `start` kullanın. Sağa veya sola dönüş çıkarımı yapmayın. Yeniden hesaplamada başlangıcı tekrarlamayın.
- **Kapsam.** 0, 7 (yalnız ad değişimi), 30–36, 39–45 ve bilinmeyen kodlarda manevra sesi yoktur. Boş manevra için mesafe veya bağlaç da çalmayın. Dinamik mesajlar, SOS, İngilizce ve mil/fit okumaları ayrı akışlardır.
- **Uzaktan.** [Zamanlama ve yuvarlama](../app/src/main/java/com/ridedeck/app/data/GuidanceMath.kt) ile `d_<metre>` + tek manevra seçin. İlk eşik hız × 45 saniye, 400–2.000 m ile sınırlı. Kalan mesafe yakın eşiği 50 metreden fazla aşmalı. Bu yüzden ilk olası yuvarlanmış değer 150 m. 200 m altı 10 m, 200–999 m arası 50 m, daha yukarısı 100 m adımlı. Mesafe yoksa sayı uydurmayın.
- **Yakında.** Hız × 11 saniye, 100–450 m ile sınırlı. İlk komutun ardından ikinci manevraya 250 metreden az yol varsa `then` + ikinci komut kullanılabilir. İkinci komut başlangıç, varış, ara durak, aynı döner kavşağın çıkışı veya sessiz bir kod olamaz. En fazla iki eylem söyleyin. Aynı komutu hem tam cümle hem parça olarak tekrarlamayın.
- **Son komut.** Hız × 3 saniye, 20–60 m ile sınırlı. Yakın komuttan en az 5 saniye geçmiş olmalı. Tip 20 ve 21 için kısa `now_exit_*` kullanın. Diğerlerinde yalnız zaman varsa ana manevrayı söyleyin. Varış, ara durak ve uzun kavşak talimatını tekrar etmeyin. [Telefon görüşmesi ve tekrar kuralları](../app/src/main/java/com/ridedeck/app/data/NavigationController.kt) korunur.
- **Dönüş sonrası.** En az 400 m uzunlukta ve sıradaki manevraya yeterli mesafe varken yuvarlanmış mesafeyi tam karşılayan `post_*` kaydını seçin. Yoksa `continue_route` yeterlidir. Daha kısa bölümde susun. “Sonra” bir eyleme kalan mesafe, “boyunca” aynı yolda kat edilecek mesafedir.
- **Döner kavşak.** Tip 26 ve `roundaboutExit` 1–12 ise `circle_<sıra>`, aksi halde `circle_in`. Tip 27 için yalnız çıkış anında `circle_out`. Giriş ve çıkışı zincirlemeyin. Tabela numarası kavşak sırası yerine geçmez.
- **Ara durak ve varış.** `isStop` ya da ara hedefte biten etap önceliklidir. Aşağıdaki uzak kayıtları yalnız mesafeyle söyleyin. Yakın ve varış kayıtları tek başına çalınır. “Ulaştınız” yalnız doğrulanmış varışta kullanılır.
- **Sapma.** Aynı olayda bir kez `reroute`. Hizmet kesintisinde `unavailable`, düzelince `updated`. Ters yön algısı tek başına U dönüşü izni vermez. Yönlü U dönüşü yalnız rota manevrası 12 veya 13 ise söylenir.

| Hedef | Uzak | Yakın | Varış |
|---|---|---|---|
| Ara durak | stop_far | stop_ahead | stop_arrived |
| 4 veya taraf bilinmiyor | dest_far | ahead | arrived |
| 5 sağ | dest_far_right | ahead_right | arrived_right |
| 6 sol | dest_far_left | ahead_left | arrived_left |

### Şerit seçimi

[Şeritler](../app/src/main/java/com/ridedeck/app/data/JunctionInfo.kt) soldan sağa sıralıdır. 2–10 şerit için önce `active`, hiç yoksa `valid` işaretli şeritleri alın. Eksik veya tutarsız veride, tüm şeritler uygunsa, seçenekler ayrık ise veya grup tam ifade edilemiyorsa şerit sesini atlayın. Manevra geçerliyse yön komutunu koruyun.

- Tek uygun şeritte en yakın kenardan sayın. Tam ortadaysa `lane_middle`. Örneğin soldan sağa dört şeridin üçüncüsü `lane_second_right`.
- Bitişik iki veya üç şerit solda, sağda ya da tam ortadaysa ilgili `lanes_*` kaydını seçin. Dört şeridin son ikisi `lanes_right_2`. Bu kayıt `lane_second_right` ile değiştirilemez.
- Şerit konumunu hazırlıkta söyleyin. Örneğin `lane_second_right + then + left`. Aynı anonsa ikinci bir dönüş eklemeyin. Sağ dönüşten şerit seçimi, uygun şeritten aracın o şeritte olduğu sonucu çıkarılmaz.

### Sürüş uyarıları

[Yol olayları](../app/src/main/java/com/ridedeck/app/data/RoadAhead.kt) yalnız güncel rota eşleşmesinde kullanılır. Bir kesim için bir kez uyarın. Tüneli geçiş emrine, ücretli kesimi gişeye çevirmeyin. Yaklaşan hız düşüşünde `limit_drop`, doğrulanmış aşımda tam km/sa eşleşmesiyle `limit_<sınır>` kullanın. Kayıtsız sınırı başka sayıya yuvarlamayın. Aşım doğrulanmışsa `overspeed`, sınır bilinmiyorsa sessizlik uygundur. [Yağış verisi](../app/src/main/java/com/ridedeck/app/data/Weather.kt) tahmindir. Hava ve cihaz uyarıları dönüşü bölmemeli.

## Üretim listesi

| Paket | Kimlik | Grup | Seçim | Metin |
|---|---|---|---|---|
| rota | start | Manevra | type 1, 2, 3 / ilk başlangıç | Navigasyon başladı. |
| rota | straight | Manevra | type 8 | Düz devam edin. |
| rota | slight_right | Manevra | type 9 | Hafif sağa dönün. |
| rota | right | Manevra | type 10 | Sağa dönün. |
| rota | sharp_right | Manevra | type 11 | Sağa keskin dönüş yapın. |
| rota | uturn_right | Manevra | type 12 | Sağdan U dönüşü yapın. |
| rota | uturn_left | Manevra | type 13 | Soldan U dönüşü yapın. |
| rota | sharp_left | Manevra | type 14 | Sola keskin dönüş yapın. |
| rota | left | Manevra | type 15 | Sola dönün. |
| rota | slight_left | Manevra | type 16 | Hafif sola dönün. |
| rota | ramp | Manevra | type 17 | Bağlantı yoluna girin. |
| rota | ramp_right | Manevra | type 18 | Sağdaki bağlantı yoluna girin. |
| rota | ramp_left | Manevra | type 19 | Soldaki bağlantı yoluna girin. |
| rota | exit_right | Manevra | type 20 | Sağdaki çıkışı kullanın. |
| rota | exit_left | Manevra | type 21 | Soldaki çıkışı kullanın. |
| rota | keep_straight | Manevra | type 22 | Yol ayrımında düz devam edin. |
| rota | keep_right | Manevra | type 23 | Sağda kalın. |
| rota | keep_left | Manevra | type 24 | Solda kalın. |
| rota | merge | Manevra | type 25 | Trafiğe katılın. |
| rota | merge_right | Manevra | type 37 | Sağdaki trafiğe katılın. |
| rota | merge_left | Manevra | type 38 | Soldaki trafiğe katılın. |
| rota | ferry_in | Manevra | type 28 | Feribota binin. |
| rota | ferry_out | Manevra | type 29 | Feribottan inin. |
| rota | circle_1 | Kavşak | type 26 / 1 | Döner kavşaktan birinci çıkışı kullanın. |
| rota | circle_2 | Kavşak | type 26 / 2 | Döner kavşaktan ikinci çıkışı kullanın. |
| rota | circle_3 | Kavşak | type 26 / 3 | Döner kavşaktan üçüncü çıkışı kullanın. |
| rota | circle_4 | Kavşak | type 26 / 4 | Döner kavşaktan dördüncü çıkışı kullanın. |
| rota | circle_5 | Kavşak | type 26 / 5 | Döner kavşaktan beşinci çıkışı kullanın. |
| rota | circle_6 | Kavşak | type 26 / 6 | Döner kavşaktan altıncı çıkışı kullanın. |
| rota | circle_7 | Kavşak | type 26 / 7 | Döner kavşaktan yedinci çıkışı kullanın. |
| rota | circle_8 | Kavşak | type 26 / 8 | Döner kavşaktan sekizinci çıkışı kullanın. |
| rota | circle_9 | Kavşak | type 26 / 9 | Döner kavşaktan dokuzuncu çıkışı kullanın. |
| rota | circle_10 | Kavşak | type 26 / 10 | Döner kavşaktan onuncu çıkışı kullanın. |
| rota | circle_11 | Kavşak | type 26 / 11 | Döner kavşaktan on birinci çıkışı kullanın. |
| rota | circle_12 | Kavşak | type 26 / 12 | Döner kavşaktan on ikinci çıkışı kullanın. |
| rota | circle_in | Kavşak | type 26 / sıra yok veya 1–12 dışında | Döner kavşağa girin. |
| rota | circle_out | Kavşak | type 27 / çıkış anı | Döner kavşaktan çıkın. |
| rota | then | Bağlaç | ardışık iki komut arası | Ardından |
| rota | now_exit_right | Son uyarı | type 20 / son uyarı | Sağdan çıkın. |
| rota | now_exit_left | Son uyarı | type 21 / son uyarı | Soldan çıkın. |
| rota | d_150 | Mesafe | 150 m | Yüz elli metre sonra |
| rota | d_160 | Mesafe | 160 m | Yüz altmış metre sonra |
| rota | d_170 | Mesafe | 170 m | Yüz yetmiş metre sonra |
| rota | d_180 | Mesafe | 180 m | Yüz seksen metre sonra |
| rota | d_190 | Mesafe | 190 m | Yüz doksan metre sonra |
| rota | d_200 | Mesafe | 200 m | İki yüz metre sonra |
| rota | d_250 | Mesafe | 250 m | İki yüz elli metre sonra |
| rota | d_300 | Mesafe | 300 m | Üç yüz metre sonra |
| rota | d_350 | Mesafe | 350 m | Üç yüz elli metre sonra |
| rota | d_400 | Mesafe | 400 m | Dört yüz metre sonra |
| rota | d_450 | Mesafe | 450 m | Dört yüz elli metre sonra |
| rota | d_500 | Mesafe | 500 m | Beş yüz metre sonra |
| rota | d_550 | Mesafe | 550 m | Beş yüz elli metre sonra |
| rota | d_600 | Mesafe | 600 m | Altı yüz metre sonra |
| rota | d_650 | Mesafe | 650 m | Altı yüz elli metre sonra |
| rota | d_700 | Mesafe | 700 m | Yedi yüz metre sonra |
| rota | d_750 | Mesafe | 750 m | Yedi yüz elli metre sonra |
| rota | d_800 | Mesafe | 800 m | Sekiz yüz metre sonra |
| rota | d_850 | Mesafe | 850 m | Sekiz yüz elli metre sonra |
| rota | d_900 | Mesafe | 900 m | Dokuz yüz metre sonra |
| rota | d_950 | Mesafe | 950 m | Dokuz yüz elli metre sonra |
| rota | d_1000 | Mesafe | 1000 m | Bir kilometre sonra |
| rota | d_1100 | Mesafe | 1100 m | Bin yüz metre sonra |
| rota | d_1200 | Mesafe | 1200 m | Bin iki yüz metre sonra |
| rota | d_1300 | Mesafe | 1300 m | Bin üç yüz metre sonra |
| rota | d_1400 | Mesafe | 1400 m | Bin dört yüz metre sonra |
| rota | d_1500 | Mesafe | 1500 m | Bir buçuk kilometre sonra |
| rota | d_1600 | Mesafe | 1600 m | Bin altı yüz metre sonra |
| rota | d_1700 | Mesafe | 1700 m | Bin yedi yüz metre sonra |
| rota | d_1800 | Mesafe | 1800 m | Bin sekiz yüz metre sonra |
| rota | d_1900 | Mesafe | 1900 m | Bin dokuz yüz metre sonra |
| rota | d_2000 | Mesafe | 2000 m | İki kilometre sonra |
| rota | post_400 | Devam | 400 m | Dört yüz metre boyunca devam edin. |
| rota | post_450 | Devam | 450 m | Dört yüz elli metre boyunca devam edin. |
| rota | post_500 | Devam | 500 m | Beş yüz metre boyunca devam edin. |
| rota | post_550 | Devam | 550 m | Beş yüz elli metre boyunca devam edin. |
| rota | post_600 | Devam | 600 m | Altı yüz metre boyunca devam edin. |
| rota | post_650 | Devam | 650 m | Altı yüz elli metre boyunca devam edin. |
| rota | post_700 | Devam | 700 m | Yedi yüz metre boyunca devam edin. |
| rota | post_750 | Devam | 750 m | Yedi yüz elli metre boyunca devam edin. |
| rota | post_800 | Devam | 800 m | Sekiz yüz metre boyunca devam edin. |
| rota | post_850 | Devam | 850 m | Sekiz yüz elli metre boyunca devam edin. |
| rota | post_900 | Devam | 900 m | Dokuz yüz metre boyunca devam edin. |
| rota | post_950 | Devam | 950 m | Dokuz yüz elli metre boyunca devam edin. |
| rota | post_1000 | Devam | 1000 m | Bir kilometre boyunca devam edin. |
| rota | post_1100 | Devam | 1100 m | Bin yüz metre boyunca devam edin. |
| rota | post_1200 | Devam | 1200 m | Bin iki yüz metre boyunca devam edin. |
| rota | post_1300 | Devam | 1300 m | Bin üç yüz metre boyunca devam edin. |
| rota | post_1400 | Devam | 1400 m | Bin dört yüz metre boyunca devam edin. |
| rota | post_1500 | Devam | 1500 m | Bir buçuk kilometre boyunca devam edin. |
| rota | post_1600 | Devam | 1600 m | Bin altı yüz metre boyunca devam edin. |
| rota | post_1700 | Devam | 1700 m | Bin yedi yüz metre boyunca devam edin. |
| rota | post_1800 | Devam | 1800 m | Bin sekiz yüz metre boyunca devam edin. |
| rota | post_1900 | Devam | 1900 m | Bin dokuz yüz metre boyunca devam edin. |
| rota | post_2000 | Devam | 2000 m | İki kilometre boyunca devam edin. |
| rota | post_3000 | Devam | 3000 m | Üç kilometre boyunca devam edin. |
| rota | post_4000 | Devam | 4000 m | Dört kilometre boyunca devam edin. |
| rota | post_5000 | Devam | 5000 m | Beş kilometre boyunca devam edin. |
| rota | post_6000 | Devam | 6000 m | Altı kilometre boyunca devam edin. |
| rota | post_7000 | Devam | 7000 m | Yedi kilometre boyunca devam edin. |
| rota | post_8000 | Devam | 8000 m | Sekiz kilometre boyunca devam edin. |
| rota | post_9000 | Devam | 9000 m | Dokuz kilometre boyunca devam edin. |
| rota | post_10000 | Devam | 10000 m | On kilometre boyunca devam edin. |
| rota | post_15000 | Devam | 15000 m | On beş kilometre boyunca devam edin. |
| rota | post_20000 | Devam | 20000 m | Yirmi kilometre boyunca devam edin. |
| rota | post_25000 | Devam | 25000 m | Yirmi beş kilometre boyunca devam edin. |
| rota | post_30000 | Devam | 30000 m | Otuz kilometre boyunca devam edin. |
| rota | post_40000 | Devam | 40000 m | Kırk kilometre boyunca devam edin. |
| rota | post_50000 | Devam | 50000 m | Elli kilometre boyunca devam edin. |
| rota | post_75000 | Devam | 75000 m | Yetmiş beş kilometre boyunca devam edin. |
| rota | post_100000 | Devam | 100000 m | Yüz kilometre boyunca devam edin. |
| rota | ahead | Varış | yakın / type 4 | Hedefinize yaklaşıyorsunuz. |
| rota | ahead_right | Varış | yakın / type 5 | Hedefiniz yolun sağında. |
| rota | ahead_left | Varış | yakın / type 6 | Hedefiniz yolun solunda. |
| rota | arrived | Varış | varış | Hedefinize ulaştınız. |
| rota | stop_ahead | Varış | ara durak yakın | Ara durağa yaklaşıyorsunuz. |
| rota | stop_arrived | Varış | ara durak varış | Ara durağa ulaştınız. |
| rota | dest_far | Varış | uzak / type 4 | Hedefinize ulaşacaksınız. |
| rota | dest_far_right | Varış | uzak / type 5 | Hedefiniz sağda kalacak. |
| rota | dest_far_left | Varış | uzak / type 6 | Hedefiniz solda kalacak. |
| rota | stop_far | Varış | uzak / ara durak | Ara durağa ulaşacaksınız. |
| rota | arrived_right | Varış | varış / type 5 | Hedefinize ulaştınız. Hedefiniz sağda. |
| rota | arrived_left | Varış | varış / type 6 | Hedefinize ulaştınız. Hedefiniz solda. |
| rota | reroute | Durum | yeniden hesaplama | Rota yeniden hesaplanıyor. |
| rota | updated | Durum | kesintiden sonra ilk başarı | Rota güncellendi. |
| rota | unavailable | Durum | güncelleme kesildi | Rota güncellenemiyor. Eski rota gösteriliyor. |
| rota | wrong_way | Durum | doğrulanmış ters yön | Rotanın ters yönünde ilerliyorsunuz. |
| rota | continue_route | Durum | manevra sonrası | Bu yolda devam edin. |
| rota | track_error | Konum | TRACKING_ERROR | Konum takibi durdu. |
| rota | location_off | Konum | LOCATION_DISABLED | Konum hizmeti kapatıldı. Navigasyon durdu. |
| rota | permission_lost | Konum | LOCATION_PERMISSION_REVOKED | Konum izni kaldırıldı. Navigasyon durdu. |
| serit | lane_right | Şerit | sağ tek | Sağ şeridi kullanın. |
| serit | lane_second_right | Şerit | sağdan 2. | Sağdan ikinci şeridi kullanın. |
| serit | lane_second_left | Şerit | soldan 2. | Soldan ikinci şeridi kullanın. |
| serit | lane_third_right | Şerit | sağdan 3. | Sağdan üçüncü şeridi kullanın. |
| serit | lane_third_left | Şerit | soldan 3. | Soldan üçüncü şeridi kullanın. |
| serit | lane_left | Şerit | sol tek | Sol şeridi kullanın. |
| serit | lane_middle | Şerit | orta tek | Orta şeridi kullanın. |
| serit | lanes_right_2 | Şerit | sağ iki | Sağdaki iki şeritten birini kullanın. |
| serit | lanes_left_2 | Şerit | sol iki | Soldaki iki şeritten birini kullanın. |
| serit | lanes_middle_2 | Şerit | orta iki | Ortadaki iki şeritten birini kullanın. |
| serit | lanes_right_3 | Şerit | sağ üç | Sağdaki üç şeritten birini kullanın. |
| serit | lanes_left_3 | Şerit | sol üç | Soldaki üç şeritten birini kullanın. |
| serit | lanes_middle_3 | Şerit | orta üç | Ortadaki üç şeritten birini kullanın. |
| serit | lane_fourth_left | Şerit | soldan 4. | Soldan dördüncü şeridi kullanın. |
| serit | lane_fourth_right | Şerit | sağdan 4. | Sağdan dördüncü şeridi kullanın. |
| serit | lane_fifth_left | Şerit | soldan 5. | Soldan beşinci şeridi kullanın. |
| serit | lane_fifth_right | Şerit | sağdan 5. | Sağdan beşinci şeridi kullanın. |
| uyari | toll_ahead | Yol | TOLL | İleride ücretli yol var. |
| uyari | tunnel_ahead | Yol | TUNNEL | İleride tünel var. |
| uyari | limit_drop | Yol | LIMIT / daha düşük sınır | İleride hız sınırı düşüyor. |
| uyari | curve | Sürüş | keskin viraj | İleride keskin viraj var. Yavaşlayın. |
| uyari | overspeed | Sürüş | limit aşımı | Hız sınırını aştınız. Yavaşlayın. |
| uyari | rain | Sürüş | yağış / içinde bulunulan zaman aralığı | Yağış ihtimali var. Dikkatli olun. |
| uyari | rain_soon | Sürüş | yağış / 1–60 dakika | Önümüzdeki bir saat içinde yağış bekleniyor. |
| uyari | ice | Sürüş | buzlanma riski | Yolda buzlanma olabilir. Dikkatli olun. |
| uyari | thermal | Sürüş | ısınma | Telefon çok ısındı. |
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

## Dinleme örnekleri

Her satır ayrı bir senaryodur. Artı işareti kayıtların sırasını gösterir. Sessizlik bir ses dosyası değildir.

| Durum | Sıra | Beklenen |
|---|---|---|
| Başlangıç tarafı sağ • type 2 | start | Navigasyon başladı. |
| Başlangıç tarafı sol • type 3 | start | Navigasyon başladı. |
| Uzak dönüş | d_300 + right | Üç yüz metre sonra sağa dönün. |
| Yakın dönüş | right | Sağa dönün. |
| İki dönüş • ara 80 m | right + then + left | Sağa dönün. Ardından sola dönün. |
| İki dönüş • ara 250 m | right | Sağa dönün. |
| Tek uygun şerit • dört şeridin sağdan ikincisi | lane_second_right + then + left | Sağdan ikinci şeridi kullanın. Ardından sola dönün. |
| İki uygun şerit • dört şeridin sağdaki ikisi | lanes_right_2 | Sağdaki iki şeritten birini kullanın. |
| Yol ayrımı | d_500 + keep_left | Beş yüz metre sonra solda kalın. |
| Bağlantı yolu | d_800 + ramp_right | Sekiz yüz metre sonra sağdaki bağlantı yoluna girin. |
| Çıkışa hazırlık | d_1500 + exit_left | Bir buçuk kilometre sonra soldaki çıkışı kullanın. |
| Çıkış anı | now_exit_left | Soldan çıkın. |
| Birleşme | merge_right | Sağdaki trafiğe katılın. |
| Döner kavşak • giriş | d_400 + circle_2 | Dört yüz metre sonra döner kavşaktan ikinci çıkışı kullanın. |
| Döner kavşak • sıra bilinmiyor | circle_in | Döner kavşağa girin. |
| Döner kavşak • sıra 13 | circle_in | Döner kavşağa girin. |
| Döner kavşak • çıkış | circle_out | Döner kavşaktan çıkın. |
| Manevra sonrası • 550 m | post_550 | Beş yüz elli metre boyunca devam edin. |
| Manevra sonrası • 5 km | post_5000 | Beş kilometre boyunca devam edin. |
| Manevra sonrası • eşleşmeyen mesafe | continue_route | Bu yolda devam edin. |
| Ara durak • uzakta | d_200 + stop_far | İki yüz metre sonra ara durağa ulaşacaksınız. |
| Ara durak • yakında | stop_ahead | Ara durağa yaklaşıyorsunuz. |
| Ara durak • durakta | stop_arrived | Ara durağa ulaştınız. |
| Hedef sağda • uzakta | d_250 + dest_far_right | İki yüz elli metre sonra hedefiniz sağda kalacak. |
| Hedef sağda • yakında | ahead_right | Hedefiniz yolun sağında. |
| Hedef sağda • varış | arrived_right | Hedefinize ulaştınız. Hedefiniz sağda. |
| Varış • taraf belirsiz | arrived | Hedefinize ulaştınız. |
| Rota dışı | reroute | Rota yeniden hesaplanıyor. |
| Güncelleme kesildi | unavailable | Rota güncellenemiyor. Eski rota gösteriliyor. |
| Güncelleme düzeldi | updated | Rota güncellendi. |
| Ters yön • yeni rota bekleniyor | wrong_way | Rotanın ters yönünde ilerliyorsunuz. |
| U dönüşü • yönlü rota manevrası | d_450 + uturn_left | Dört yüz elli metre sonra soldan U dönüşü yapın. |
| Feribot | d_2000 + ferry_in | İki kilometre sonra feribota binin. |
| Konum izni kaldırıldı | permission_lost | Konum izni kaldırıldı. Navigasyon durdu. |
| Hız sınırı düşecek | limit_drop | İleride hız sınırı düşüyor. |
| Aşım • sınır 82 km/sa | limit_82 | Hız sınırı saatte seksen iki kilometre. Yavaşlayın. |
| Aşım • sınır 65 km/sa | overspeed | Hız sınırını aştınız. Yavaşlayın. |
| Tünel yaklaşıyor | tunnel_ahead | İleride tünel var. |
| Ücretli kesim yaklaşıyor | toll_ahead | İleride ücretli yol var. |
| Yalnız ad değişikliği • type 7 | — | Sessiz |
| Desteklenmeyen kod • type 99 | — | Sessiz |
| Tüm şeritler uygun • şerit anonsu | — | Sessiz |
| Uygun şeritler ayrık • şerit anonsu | — | Sessiz |
| Sinyal verisi yok • ışık anonsu | — | Sessiz |
| Son komut • önceki komuttan 4 sn sonra | — | Sessiz |
| Çağrı sırasında navigasyon sesi | — | Sessiz |

## Bekleyen metinler

Bu 33 öneri için tetikleyici, veri veya ürün kararı eksik. Üretim listesinin dışındadır. Noktasız ipuçları ancak sonraki yön güvenilir olduğunda tamamlanabilir.

| Aday | Metin | Eksik koşul |
|---|---|---|
| route_resume | Navigasyon devam ediyor. | Devam olayı tekilleştirilmeli. |
| back_route | Yeniden rotadasınız. | Eski rotaya dönüş ile yeni rota ayrılmalı. |
| no_route | Uygun bir rota bulunamadı. | Hizmet hatası ile yol bulunamaması ayrılmalı. |
| signal_lost | Konum sinyali kayboldu. | Geçici kayıp eşiği seçilmedi. |
| signal_back | Konum sinyali yeniden alındı. | Önce kayıp olayı doğrulanmalı. |
| offline | İnternet bağlantısı kesildi. | Rota hatası bağlantı kesintisini kanıtlamaz. |
| stop_resume | Bir sonraki durağa doğru ilerleyin. | Sıradaki ara durak doğrulanmalı. |
| final_resume | Hedefinize doğru ilerleyin. | Son etap başlangıcı doğrulanmalı. |
| lane_stay | Şeridinizde kalın. | Aracın bulunduğu şerit bilinmiyor. |
| motorway_in | Otoyola girin. | Yol sınıfı gerekli. |
| motorway_out | Otoyoldan çıkın. | Yol sınıfı gerekli. |
| service_road | Yan yola girin. | Yan yol bilgisi gerekli. |
| main_road | Ana yola katılın. | Ana yol ayrımı gerekli. |
| underpass | Alt geçidi kullanın. | Alt geçit bilgisi gerekli. |
| overpass | Üst geçidi kullanın. | Üst geçit bilgisi gerekli. |
| toll_gate | Gişelere yaklaşıyorsunuz. | Ücretli kesim gişe konumu vermez. |
| skip_exit_right | Bu çıkışı geçin. Bir sonraki sağ çıkışı kullanın. | Geçilecek çıkış, hedef çıkış ve taraf doğrulanmalı. |
| skip_exit_left | Bu çıkışı geçin. Bir sonraki sol çıkışı kullanın. | Geçilecek çıkış, hedef çıkış ve taraf doğrulanmalı. |
| at_lights | Trafik ışıklarında | Manevra tam sinyalize kavşakta olmalı. |
| after_lights | Trafik ışıklarını geçtikten sonra | Aradaki tek ışık ve ilk uygun dönüş bilinmeli. |
| before_bridge | Köprüden önce | Köprü konumu ve dönüş sırası gerekli. |
| after_bridge | Köprüyü geçtikten sonra | Köprünün bitişi ve ilk uygun dönüş bilinmeli. |
| before_tunnel | Tünelden önce | Tünel girişine göre dönüş sırası doğrulanmalı. |
| after_tunnel | Tünelden çıktıktan sonra | Tünel çıkışından sonraki ilk uygun dönüş doğrulanmalı. |
| after_fuel | Benzinliği geçtikten sonra | Yoldan görünen tek istasyon ve dönüş sırası gerekli. |
| faster_route | Daha hızlı bir rota bulundu. | Aynı hedef için güncel süreler karşılaştırılmalı. |
| traffic_ahead | İleride trafik yoğun. | Güncel ve rota üzerindeki trafik verisi gerekli. |
| roadwork | İleride yol çalışması var. | Tarihli yol olayı doğrulanmalı. |
| closure | İleride yol kapalı. | Güncel yol kapanışı ve yön doğrulanmalı. |
| railway | İleride hemzemin geçit var. | Demiryolu ile aynı seviyede kesişim doğrulanmalı. |
| speed_bump | İleride hız kesici var. | Konum ve seyir yönü doğrulanmalı. |
| school | İleride okul bölgesi var. | Okul bölgesi sınırı doğrulanmalı. |
| park | Uygun bir yere park edin. | type 45 çok modlu rotada kullanılabilir. Mevcut kapsam yalnız otomobil. |

## V1 geçişi

İlk taslaktaki 211 kimliğin 151'i korundu, 16'sı bekliyor, 44'ü aşağıdaki gibi elendi. Kalan kimliklerin bir bölümünde okuma değişti. Üretimde daima v2 metnini alın. Yeni 21 kayıt ve bekleyen 17 yeni öneri var.

| Eski kimlik | Karar |
|---|---|
| start_right | Başlangıç tarafı yön değildir. start kullan. |
| start_left | Başlangıç tarafı yön değildir. start kullan. |
| then_straight | then + straight ile kur. |
| then_slight_right | then + slight_right ile kur. |
| then_right | then + right ile kur. |
| then_sharp_right | then + sharp_right ile kur. |
| then_sharp_left | then + sharp_left ile kur. |
| then_left | then + left ile kur. |
| then_slight_left | then + slight_left ile kur. |
| then_ramp_right | then + ramp_right ile kur. |
| then_ramp_left | then + ramp_left ile kur. |
| then_exit_right | then + exit_right ile kur. |
| then_exit_left | then + exit_left ile kur. |
| then_keep_right | then + keep_right ile kur. |
| then_keep_left | then + keep_left ile kur. |
| route_start | start ile aynı olay. |
| route_end | İptalde sus, varışta arrived kullan. |
| off_route | Aynı sapmada reroute yeterli. |
| waiting | İlk konum beklerken sessiz kal. |
| d_20 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_30 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_40 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_50 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_60 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_70 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_80 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_90 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_100 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_110 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_120 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_130 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| d_140 | Uzak uyarı aralığı dışında. Yakında yalnız manevra. |
| now_right | Kısa tek komut kullan. right |
| now_uturn_right | Kısa tek komut kullan. uturn_right |
| now_uturn_left | Kısa tek komut kullan. uturn_left |
| now_left | Kısa tek komut kullan. left |
| now_ramp_right | Kısa tek komut kullan. ramp_right |
| now_ramp_left | Kısa tek komut kullan. ramp_left |
| now_keep_right | Kısa tek komut kullan. keep_right |
| now_keep_left | Kısa tek komut kullan. keep_left |
| now_circle_out | Kısa tek komut kullan. circle_out |
| stay_road | continue_route yeterli. |
| uturn | Yönü belirsiz U dönüşü verme. |
| tunnel_in | Tünel bir yön emri değildir. tunnel_ahead kullan. |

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

## Kaynaklar

Manevralar [Valhalla Directions](https://github.com/valhalla/valhalla/blob/master/proto/descriptors/directions.proto) kodlarıyla eşleştirildi. [Google Routes Maneuver](https://developers.google.com/maps/documentation/routes/reference/rest/v2/TopLevel/computeRoutes#Maneuver) sınıfları kapsam kontrolünde kullanıldı. Türkçe metinler RideDeck için hazırlandı.
