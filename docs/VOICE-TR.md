# RideDeck Türkçe navigasyon sesleri · v3

**Üretim için tek liste aşağıdaki 79 kayıttır.** 32 mesafe, 22 manevra, 14 döner kavşak, 1 bağlaç, 6 varış ve 4 durum kaydı. V1 ve v2 üretim listeleri ile 33 bekleyen öneri bu sürümde kullanılmaz.

Türkçe navigasyon bu kayıtları uygulama paketinden çalar. Yeni servis, hesap veya ek harita sorgusu gerekmez. Rota hesabı yine çevrimiçi çalışır. İngilizce yönlendirme ve bağımsız uyarılar sistem TTS'ini kullanır.

## Uygulama

- [KoreGuidance](../app/src/main/java/com/ridedeck/app/data/KoreGuidance.kt) manevra kodundan ve rota durumundan kayıtları seçer. Kullanıcının konuşma hızı ayarı yavaşsa birleşik komuta ve son tekrara ayrılan süre uzar.
- [KoreClips](../app/src/main/java/com/ridedeck/app/data/KoreClips.kt) kayıtları tek tamponda birleştirir. Mesafeden sonra 5 ms, “ardından”dan önce 258 ms boşluk vardır. Her [kayıt](../app/src/main/assets/kore-tr) başlıksız, tek kanallı, 24 kHz, işaretli 16 bit küçük sonlu PCM'dir. Kayıt değiştiğinde dizindeki bayt sayısını ve CRC32 değerini yenileyin. Eksik veya bozuk parça tüm anonsu iptal eder.
- [KorePlayer](../app/src/main/java/com/ridedeck/app/data/KorePlayer.kt) sesi arka planda hazırlar. Android AudioTrack, sistem sesleriyle aynı öncelik ve ses odağı kurallarını izler. SOS, görüşme, dil değişimi ve rota iptali eski anonsun yeniden başlamasına izin vermez.

## Okuma

Her satırın yalnız **Metin** sütununu okutun. Kimlik dosya adıdır, örneğin `right.wav`. Önerilen biçim tek kanallı PCM WAV, 24 kHz, 16 bit. Aynı ses ve hızı koruyun.

> Sakin ve net bir Türkiye Türkçesiyle oku. Yönleri belirgin söyle. “U dönüşü” ifadesindeki U harfini Türkçe “u” diye oku. “Sonra” ve “ardından” sözcüklerinde cümle devam edecekmiş gibi tonu açık bırak. Tam cümleyi doğal biçimde bitir. Yalnız verilen metni oku. Efekt ve müzik kullanma.

## Üretim listesi

| Kimlik | Grup | Seçim | Metin |
|---|---|---|---|
| straight | Manevra | type 8 | Düz devam edin. |
| slight_right | Manevra | type 9 | Hafif sağa dönün. |
| right | Manevra | type 10 | Sağa dönün. |
| sharp_right | Manevra | type 11 | Sağa keskin dönüş yapın. |
| uturn_right | Manevra | type 12 | Sağdan U dönüşü yapın. |
| uturn_left | Manevra | type 13 | Soldan U dönüşü yapın. |
| sharp_left | Manevra | type 14 | Sola keskin dönüş yapın. |
| left | Manevra | type 15 | Sola dönün. |
| slight_left | Manevra | type 16 | Hafif sola dönün. |
| ramp | Manevra | type 17 | Bağlantı yoluna girin. |
| ramp_right | Manevra | type 18 | Sağdaki bağlantı yoluna girin. |
| ramp_left | Manevra | type 19 | Soldaki bağlantı yoluna girin. |
| exit_right | Manevra | type 20 | Sağdaki çıkışı kullanın. |
| exit_left | Manevra | type 21 | Soldaki çıkışı kullanın. |
| keep_straight | Manevra | type 22 | Yol ayrımında düz devam edin. |
| keep_right | Manevra | type 23 | Sağda kalın. |
| keep_left | Manevra | type 24 | Solda kalın. |
| merge | Manevra | type 25 | Trafiğe katılın. |
| merge_right | Manevra | type 37 | Sağdaki trafiğe katılın. |
| merge_left | Manevra | type 38 | Soldaki trafiğe katılın. |
| ferry_in | Manevra | type 28 | Feribota binin. |
| ferry_out | Manevra | type 29 | Feribottan inin. |
| circle_1 | Kavşak | type 26 / 1 | Döner kavşaktan ilk çıkışı kullanın. |
| circle_2 | Kavşak | type 26 / 2 | Döner kavşaktan ikinci çıkışı kullanın. |
| circle_3 | Kavşak | type 26 / 3 | Döner kavşaktan üçüncü çıkışı kullanın. |
| circle_4 | Kavşak | type 26 / 4 | Döner kavşaktan dördüncü çıkışı kullanın. |
| circle_5 | Kavşak | type 26 / 5 | Döner kavşaktan beşinci çıkışı kullanın. |
| circle_6 | Kavşak | type 26 / 6 | Döner kavşaktan altıncı çıkışı kullanın. |
| circle_7 | Kavşak | type 26 / 7 | Döner kavşaktan yedinci çıkışı kullanın. |
| circle_8 | Kavşak | type 26 / 8 | Döner kavşaktan sekizinci çıkışı kullanın. |
| circle_9 | Kavşak | type 26 / 9 | Döner kavşaktan dokuzuncu çıkışı kullanın. |
| circle_10 | Kavşak | type 26 / 10 | Döner kavşaktan onuncu çıkışı kullanın. |
| circle_11 | Kavşak | type 26 / 11 | Döner kavşaktan on birinci çıkışı kullanın. |
| circle_12 | Kavşak | type 26 / 12 | Döner kavşaktan on ikinci çıkışı kullanın. |
| circle_in | Kavşak | type 26 / geçerli sıra yok | Döner kavşağa girin. |
| circle_out | Kavşak | type 27 / çıkış anı | Döner kavşaktan çıkın. |
| then | Bağlaç | iki yakın manevra arası | Ardından |
| d_150 | Mesafe | 150 m | Yüz elli metre sonra |
| d_160 | Mesafe | 160 m | Yüz altmış metre sonra |
| d_170 | Mesafe | 170 m | Yüz yetmiş metre sonra |
| d_180 | Mesafe | 180 m | Yüz seksen metre sonra |
| d_190 | Mesafe | 190 m | Yüz doksan metre sonra |
| d_200 | Mesafe | 200 m | İki yüz metre sonra |
| d_250 | Mesafe | 250 m | İki yüz elli metre sonra |
| d_300 | Mesafe | 300 m | Üç yüz metre sonra |
| d_350 | Mesafe | 350 m | Üç yüz elli metre sonra |
| d_400 | Mesafe | 400 m | Dört yüz metre sonra |
| d_450 | Mesafe | 450 m | Dört yüz elli metre sonra |
| d_500 | Mesafe | 500 m | Beş yüz metre sonra |
| d_550 | Mesafe | 550 m | Beş yüz elli metre sonra |
| d_600 | Mesafe | 600 m | Altı yüz metre sonra |
| d_650 | Mesafe | 650 m | Altı yüz elli metre sonra |
| d_700 | Mesafe | 700 m | Yedi yüz metre sonra |
| d_750 | Mesafe | 750 m | Yedi yüz elli metre sonra |
| d_800 | Mesafe | 800 m | Sekiz yüz metre sonra |
| d_850 | Mesafe | 850 m | Sekiz yüz elli metre sonra |
| d_900 | Mesafe | 900 m | Dokuz yüz metre sonra |
| d_950 | Mesafe | 950 m | Dokuz yüz elli metre sonra |
| d_1000 | Mesafe | 1000 m | Bir kilometre sonra |
| d_1100 | Mesafe | 1100 m | Bin yüz metre sonra |
| d_1200 | Mesafe | 1200 m | Bin iki yüz metre sonra |
| d_1300 | Mesafe | 1300 m | Bin üç yüz metre sonra |
| d_1400 | Mesafe | 1400 m | Bin dört yüz metre sonra |
| d_1500 | Mesafe | 1500 m | Bir buçuk kilometre sonra |
| d_1600 | Mesafe | 1600 m | Bin altı yüz metre sonra |
| d_1700 | Mesafe | 1700 m | Bin yedi yüz metre sonra |
| d_1800 | Mesafe | 1800 m | Bin sekiz yüz metre sonra |
| d_1900 | Mesafe | 1900 m | Bin dokuz yüz metre sonra |
| d_2000 | Mesafe | 2000 m | İki kilometre sonra |
| ahead | Varış | yakın / type 4 | Hedefinize yaklaşıyorsunuz. |
| ahead_right | Varış | yakın / type 5 | Hedefiniz yolun sağında. |
| ahead_left | Varış | yakın / type 6 | Hedefiniz yolun solunda. |
| arrived | Varış | varış | Hedefinize ulaştınız. |
| stop_ahead | Varış | ara durak yakın | Ara durağa yaklaşıyorsunuz. |
| stop_arrived | Varış | ara durak varış | Ara durağa ulaştınız. |
| reroute | Durum | yeniden hesaplama | Rota yeniden hesaplanıyor. |
| updated | Durum | kesintiden sonra ilk başarı | Rota güncellendi. |
| unavailable | Durum | güncelleme kesildi | Rota güncellenemiyor. |
| nav_stopped | Durum | konum, izin veya takip hatasıyla sonlanma | Navigasyon durdu. |

## Seçim koşulları

1. **Önce doğrula.** Ses için yalnız mevcut [rota](../app/src/main/java/com/ridedeck/app/data/RouteRepository.kt), geçerli konum ve doğrulanmış olayları kullan. Rota değişirse eski klipleri iptal et. Konum eski, eşleşme güvensiz veya yönlendirme askıdaysa manevra çalma. Telefon görüşmesi, sessiz mod ve güvenlik önceliklerini koru. Durum mesajları kendi doğrulanmış olayına bağlıdır.
2. **Eksik veride tahmin etme.** Eksik, çelişkili veya desteklenmeyen bir manevrayı atla. Serbest rota metni, cadde, sokak, tabela, işletme, şerit, ışık, trafik ve yol niteliği ses girdisi olamaz. Yalnız ad değişiminde (7) ve başlangıçta (1–3) sus. [Valhalla başlangıç tarafı](https://github.com/valhalla/valhalla/blob/master/src/odin/maneuversbuilder.cc) bir dönüş emri değildir. Görsel adlar ve bağımsız güvenlik uyarıları bu listenin dışındadır.
3. **Hazırlık.** [Mevcut uzak uyarı](../app/src/main/java/com/ridedeck/app/data/GuidanceMath.kt) uygunsa geçerli metrik mesafeyi `SpokenDistance.roundMetres` ile yuvarla. Sonuç tablodaki değerle birebir eşleşirse `d_*` + manevra çal. Uzak uyarıya uygun mesafeler 150 m ile 2 km arasındaki 32 yuvarlanmış değeri kapsar. Mesafe, birim veya eylem eksikse hazırlığı atla. Yanlış bir mesafeye yuvarlama veya “sonra”yı tek başına çalma.
4. **Yakında.** Manevrayı tek başına söyle. İki geçerli manevranın arası 0 metreden fazla ve 250 metreden azsa ve okumaya zaman varsa ilk komuta `then` ve ikinci komutu ekle. İkinci eylem belirsizse yalnız ilkini söyle. Ara durak, varış, kavşaktan çıkış veya sessiz kodu bağlama. Bağlacı tek başına çalma. Son uyarıda [mevcut tekrar engelini](../app/src/main/java/com/ridedeck/app/data/NavigationController.kt) koru. Beş saniye dolmadan tekrarlama. Kayıt süresi kalan zamanı aşıyorsa son tekrarı atla. Dönüş sonrasında gereksiz devam anonsu ekleme.
5. **Kavşak.** Tip 26 doğrulanırsa yalnız güvenilir tam sayı `roundabout_exit_count` 1–12 aralığındayken numaralı kaydı kullan. Eksik, bozuk veya kapsam dışı sırada yalnız doğrulanmış giriş için `circle_in` kullan. Tabela numarasından sıra türetme. Tip 27 için yalnız doğru çıkış anında `circle_out` çal. 26 ve 27'yi zincirleme.
6. **Varış.** `isStop` veya geçici hedefte biten etap önceliklidir. Yakında `stop_ahead`, doğrulanmış ara varışta `stop_arrived`. Son hedefte yakın uyarı 4 için `ahead`, 5 için `ahead_right`, 6 için `ahead_left`. Varış doğrulanınca bir kez `arrived`. Hedefin geçici mi son mu olduğu belirsizse varış ilan etme. Varış kayıtlarına mesafe ekleme.
7. **Durum.** Yeniden hesaplama başlarken `reroute`, güncelleme kesintisine girildiğinde `unavailable`, yalnız bu kesintiden sonraki ilk başarıda `updated`. Her geçişte bir kez. `nav_stopped` yalnız takibin konum, izin veya takip hatası nedeniyle kesin olarak durduğu anda geçerlidir. Geçici sinyal kaybında, kullanıcı iptalinde ve normal varışta çalma.

## Kontrol örnekleri

| Bilgi | Beklenen sıra |
|---|---|
| 300 m sonra sağa dönüş | d_300 + right |
| Önce sağ, 80 m sonra sol | right + then + left |
| Önce sağ, ikinci dönüş belirsiz | right |
| 400 m sonra döner kavşakta ikinci çıkış | d_400 + circle_2 |
| Yakında döner kavşak, çıkış sırası yok | circle_in |
| 500 m mesafe var, yön bilinmiyor | Sessiz |
| Sağdaki hedef aynı zamanda ara durak | stop_ahead |
| Yalnız cadde adı değişiyor | Sessiz |
| Kavşakta çıkış anı doğrulanmadı | Sessiz |

**Dinleme kontrolü.** Kayıt değiştiğinde ilk iki örnekte “sonra” ve “ardından” birleşimlerini, hece kesilmesini ve ses düzeyini kontrol edin. `KoreClipsTest` listedeki her dosyayı ve iki birleşimin örnek düzeyindeki sırasını, `KorePlaybackTest` Android'de ses tamponunun sonuna kadar çalındığını sınar.
