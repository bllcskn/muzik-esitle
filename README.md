# Müzik Eşitle

[English](README.en.md)

Telefonunuzdaki müzikleri, kişisel ortak erişim noktası (hotspot) üzerinden aracınızdaki Android multimedyaya aktarır. Yalnızca araçta bulunmayan şarkılar gönderilir.

**[Son sürüm](https://github.com/bllcskn/muzik-esitle/releases/latest)** · [Değişiklik günlüğü](CHANGELOG.md)

<p>
  <img src="docs/arac.png" alt="Araç ekranı: büyük EŞİTLE düğmesi, hedef klasör ve Wi-Fi durumu" height="330">
  <img src="docs/telefon.png" alt="Telefon ekranı: EŞİTLE düğmesi, kaynak klasör ve hotspot durumu" height="330">
</p>

## Neden var?

Araç multimedyasındaki müzik arşivini güncel tutmak zahmetlidir: USB belleği söküp bilgisayara götürmek, hangi şarkının eksik olduğunu bulmak, kopyalayıp geri takmak gerekir. Bluetooth ise dosyayı araca taşımaz, sesi de sıkıştırarak iletir.

Müzik Eşitle'de telefondaki arşiv esas alınır. Araçta uygulama açılır, telefonda tek düğmeyle eşitleme başlar. Eksik şarkılar kablosuz ve kalite kaybı olmadan araca geçer, internet yokken bile araçta kalır.

## Özellikler

- **Yalnızca eksikler aktarılır.** Şarkılar dosya adı, künye (sanatçı ve parça) ve süreyle karşılaştırılır.
- **Önce onayınıza sunulur.** Aktarılacak şarkılar araç ekranında listelenir, istenmeyenlerin işareti kaldırılabilir.
- **Araçtaki müzik korunur.** Telefondan silinen şarkı araçta kalır. Bir şarkı yalnızca öncelik ayarı değiştirildiyse ve yerine aynı şarkının diğer hali konduktan sonra silinir.
- **Kalite tercihi sizdedir.** Aynı şarkının FLAC ve MP3 hali varsa yüksek kalite ya da düşük boyut öncelikli olabilir.
- **Listeler, sözler ve kapaklar da aktarılır.** M3U listelerindeki yollar araçtaki yerlere göre düzeltilir.
- **Kaldığı yerden devam eder.** Bağlantı koparsa yarım kalan şarkı baştan başlamaz.
- **Bulut kullanılmaz.** Dosyalar iki cihaz arasında doğrudan gider, şarkılar mobil veri harcamaz.
- **Araç ekranına uygundur.** Yatay düzen, büyük simgeler ve büyük düğmeler.
- **Türkçe ve İngilizce.** Sistem diliyle açılır, Ayarlar'dan değiştirilebilir.
- **Uygulama içinden güncellenir.** Yeni sürüm bildirilir, onayınızla indirilip kurulur.

## Kurulum

1. [Son sürümdeki](https://github.com/bllcskn/muzik-esitle/releases/latest) APK hem telefona hem multimedyaya kurulur. İkisi de aynı dosyadır.
2. İlk açılışta cihazın telefon mu araç mı olduğu seçilir ve gerekli izinler verilir.
3. Telefonda kaynak klasör, araçta hedef klasör seçilir.

Android 8.0 veya üstü gerekir. Uygulama Google Play'de olmadığı için kurulumda "bilinmeyen kaynak" izni istenir. Play Protect, uygulamanın eski bir Android sürümünü hedeflediği uyarısını verebilir. Bu bilinçli bir tercihtir: Müzik klasörüne, bazı multimedyalarda bulunmayan özel bir ayar ekranı olmadan erişmeyi sağlar.

## Kullanım

1. Telefonun ayarlarından kişisel ortak erişim noktası açılır, multimedya bu ağa bağlanır.
2. Araçta Müzik Eşitle açılır ve telefonu beklemeye başlar.
3. Telefonda **EŞİTLE** düğmesine dokunulur.
4. Araç ekranındaki liste onaylanır. Bu adım telefondaki Ayarlar'dan kapatılabilir.

Ana ekrandaki daireler durumu gösterir: yeşil hazır, kırmızı eksik, gri okunamıyor.

Multimedya destekliyorsa erişim noktası bandının 5 GHz olması aktarımı hızlandırır. İlk eşitlemenin park halindeyken yapılması önerilir.

## Ayarlar

Sağ üstteki çarktan açılır. Eşitleme tercihleri telefonda seçilir ve bağlantı kurulduğunda araca da geçer. Araçta yalnızca dil, hedef klasör ve güncelleme bulunur.

| Şarkı iki tarafta da varsa | Sonuç |
| --- | --- |
| Araçtaki korunsun (varsayılan) | Hiçbir şey değişmez |
| Yüksek kalite | Telefondaki FLAC, WAV gibi kayıpsız dosya aktarılır, araçtaki düşük kaliteli dosya silinir. Aynı biçimde belirgin şekilde yüksek kaliteli olan da öne geçer |
| Düşük boyut | Telefondaki sıkıştırılmış dosya aktarılır, araçtaki büyük dosya silinir. Kayıpsız bir dosya silinecekse liste kapalı olsa da onay istenir |

Eski dosya, yenisi eksiksiz inip yerine konmadan silinmez. Öncelik yalnızca seçilen klasördeki dosyalara uygulanır.

## Bilinen sınırlar

- Eşitleme tek yönlüdür: telefondan araca.
- Android, erişim noktasının durumunu uygulamalara resmî bir yolla bildirmez. Bazı telefonlarda durum okunamayabilir; eşitleme bundan etkilenmez.
- Çalma listesi, söz ve kapaklar yalnızca seçilen klasörün içindeyse aktarılır. Kapak dosyasının adı cover, folder, front, album veya kapak olmalıdır.
- Aynı adlı çalma listesi araçta da varsa telefondaki geçerli olur.
- Süresi okunamayan dosyalarda künyeye güvenilmez; ad ve boyut birebir aynı değilse şarkı yeniden aktarılabilir.
- Aktarım şifrelenmez. Eşitleme açıkken aynı ağdaki cihazlar seçili klasördeki şarkılara erişebilir, bu nedenle erişim noktasının şifreli olması önerilir.

## İzinler

| İzin | Neden |
| --- | --- |
| Depolama | Telefonda şarkıları okumak, araçta kaydetmek |
| Bildirim (isteğe bağlı) | Eşitlemenin ilerlemesini göstermek |
| Ağ ve Wi-Fi | İki cihazı birbirine bağlamak, güncellemeyi denetlemek |
| Uygulama yükleme | Yalnızca onaylanan güncellemeyi kurmak |

Uygulama hesap istemez, reklam göstermez, kullanım verisi toplamaz.

## Geliştirme

Harici kütüphane ve Gradle kullanmayan, düz Java ile yazılmış bir uygulamadır.

```bash
ANDROID_HOME=/yol/sdk ./build.sh
```

`main` dalına gelen her yeni sürüm numarası GitHub Actions ile derlenip yayımlanır. `deneme` dalı, uygulamayı sanal bir telefonda ve araç ekranında baştan sona dener.
