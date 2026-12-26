# Müzik Eşitle

Telefonundaki müzikleri, hotspot üzerinden aracındaki Android multimedyaya kopyalar. Yalnızca araçta olmayan şarkıları gönderir.

**[Son sürümü indir](https://github.com/bllcskn/muzik-esitle/releases/latest)** · [Değişiklik günlüğü](CHANGELOG.md)

<p>
  <img src="docs/arac.png" alt="Araç ekranı: büyük EŞİTLE düğmesi, klasör ve Wi-Fi kartları" height="330">
  <img src="docs/onizleme.png" alt="Araç ekranı: kopyalanacak şarkıların işaretlenebilir listesi" height="330">
  <img src="docs/telefon.png" alt="Telefon ekranı: EŞİTLE düğmesi, klasör ve hotspot kartları" height="330">
</p>

## Neden var?

Araç multimedyasındaki müzik arşivini güncel tutmak zahmetli: USB belleği söküp bilgisayara götürmek, hangi şarkının eksik olduğunu bulmak ve kopyalayıp geri takmak gerekiyor. Bluetooth ise dosyayı araca taşımaz, sesi de sıkıştırarak iletir.

Müzik Eşitle'de telefondaki arşiv esas alınır. Araçta uygulamayı açar, telefonda bir düğmeye dokunursun. Eksik şarkılar kablosuz ve kalite kaybı olmadan araca geçer, internet yokken bile araçta kalır.

## Ne yapar?

- **Yalnızca eksikleri kopyalar.** Şarkıları dosya adı, künye (sanatçı ve parça) ve süreyle karşılaştırır.
- **Önce sorar.** Kopyalanacak şarkıları listeler, istemediğinin işaretini kaldırırsın.
- **Araçtaki müziği korur.** Telefondan sildiğin şarkı araçta kalır. Bir şarkı yalnızca öncelik ayarını sen değiştirdiysen, yerine aynı şarkının diğer hali konduktan sonra silinir.
- **Kaliteyi sen seçersin.** Aynı şarkının FLAC ve MP3 hali varsa yüksek kalite ya da düşük boyut öncelikli olabilir.
- **Listeleri, sözleri ve kapakları da taşır.** M3U listelerindeki yolları araçtaki yerlere göre düzeltir, LRC dosyasını şarkının yanına koyar.
- **Kaldığı yerden devam eder.** Bağlantı koparsa yarım kalan şarkı baştan başlamaz.
- **Bulut kullanmaz.** Dosyalar iki cihaz arasında doğrudan gider, şarkılar mobil verinden yemez.
- **Araca uygundur.** Yatay ekran, büyük simgeler ve büyük düğmeler.
- **Kendini günceller.** Yeni sürümü haber verir, onayınla indirip kurar.

## Kurulum

1. [Son sürümdeki](https://github.com/bllcskn/muzik-esitle/releases/latest) APK'yı hem telefona hem multimedyaya kur. İkisi de aynı dosyadır.
2. İlk açılışta cihazın telefon mu araç mı olduğunu seç, depolama iznini ver.
3. Telefonda eşitlenecek, araçta şarkıların kaydedileceği klasörü seç.

Android 8.0 veya üstü gerekir. Uygulama Google Play'de olmadığı için kurulumda "bilinmeyen kaynak" izni istenir. Play Protect, uygulamanın eski bir Android sürümünü hedeflediği uyarısını verebilir. Bu bilinçli bir tercihtir: Müzik klasörüne, bazı multimedyalarda bulunmayan özel bir ayar ekranı olmadan erişmeyi sağlar.

## Kullanım

1. Telefonda hotspot'u aç, multimedyayı ona bağla.
2. Araçta Müzik Eşitle'yi aç. Telefonu kendisi beklemeye başlar.
3. Telefonda **EŞİTLE**'ye dokun.
4. Araç ekranındaki listeyi onayla. Bu adımı Ayarlar'dan kapatabilirsin.

## Ayarlar

Sağ üstteki çarktan açılır. Hangi cihazda değiştirirsen değiştir, bağlanınca ikisine de geçer.

| Şarkı iki tarafta da varsa | Ne olur? |
| --- | --- |
| Araçtakini koru (varsayılan) | Hiçbir şey değişmez |
| Yüksek kalite | Telefonda FLAC, WAV gibi kayıpsız hali varsa araca gelir, araçtaki düşük kaliteli dosya silinir. Aynı biçimde belirgin şekilde yüksek kaliteli olan da öne geçer |
| Düşük boyut | Telefondaki sıkıştırılmış hali araca gelir, araçtaki büyük dosya silinir. Kayıpsız bir dosya silinecekse liste kapalı olsa da onay istenir |

Eski dosya, yenisi eksiksiz inip yerine konmadan silinmez. Öncelik yalnızca seçtiğin klasördeki dosyalara uygulanır.

Multimedyan destekliyorsa hotspot bandını 5 GHz yapmak aktarımı hızlandırır. İlk eşitlemeyi park halindeyken yap.

## Bilinen sınırlar

- Eşitleme tek yönlüdür: telefondan araca.
- Çalma listesi, söz ve kapaklar yalnızca seçtiğin klasörün içindeyse kopyalanır. Kapak dosyasının adı cover, folder, front, album veya kapak olmalıdır.
- Aynı adlı çalma listesi araçta da varsa telefondaki geçerli olur.
- Süresi okunamayan dosyalarda künyeye güvenilmez; ad ve boyut birebir aynı değilse şarkı yeniden kopyalanabilir.
- Aktarım şifrelenmez. Eşitleme açıkken aynı ağdaki cihazlar seçili klasördeki şarkılara erişebilir, bu yüzden hotspot'un şifreli olsun.

## İzinler

| İzin | Neden |
| --- | --- |
| Depolama | Telefonda şarkıları okumak, araçta kaydetmek |
| Ağ ve Wi-Fi | İki cihazı birbirine bağlamak, güncellemeye bakmak |
| Uygulama yükleme | Yalnızca onayladığın güncellemeyi kurmak |

Uygulama hesap istemez, reklam göstermez, kullanım verisi toplamaz.

## Geliştirme

Harici kütüphane ve Gradle kullanmayan, düz Java ile yazılmış bir uygulamadır.

```bash
ANDROID_HOME=/yol/sdk ./build.sh
```

`main` dalına gelen her yeni sürüm numarası GitHub Actions ile derlenip yayımlanır. `deneme` dalı, uygulamayı sanal bir telefonda ve araç ekranında baştan sona dener.
