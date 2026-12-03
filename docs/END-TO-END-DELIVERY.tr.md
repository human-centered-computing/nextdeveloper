# Baştan sona yazılım geliştirme ve yayın

03 Aralık 2026 tarihli bu ek, önceki örnek hattın yanında gerçek ürün deposuyla çalışan bir yol
sağlar. Çalışan kurum sistemine kendiliğinden bağlanmaz veya yayın yapmaz.

## Önce ortamı hazırlayın

Operatör; ürünün gerçek Git deposunu, merkezi NextAI bağlantılarını veya insanla çalışma yolunu,
ayrı test çalıştırıcısını ve yayın ortamını hazırlar. `ND_REAL_DELIVERY_ENABLED=true` ile özellik
etkinleştirilir. Host üzerinde `NEXTDEVELOPER_RELEASE_PROFILES` korunan profil dosyasını gösterir;
örnek dosya `config/release-profiles.example.json` içindedir. Depo, ortam, yürütücü, boş yerel port
ve kalıcı durum dizini kuruma göre değiştirilir. API’ye Docker erişimi veya yayın sırları verilmez.
Harran için NextConfig dosyasına özellik anahtarı eklendi; varsayılanı kapalıdır ve servisler burada
yeniden başlatılmadı. Profil/ortam/yürütücü değişirse eski onay yeni ortama taşınamaz.

## Günlük çalışma

1. **Görev oluşturun.** Gerçek ürün deposunu, kesin kaynak commit’ini, ihtiyacı, kapsamı ve
   kabul koşullarını yazın. Örneğin “aynı saat için iki randevu açılamasın”. Kapsamı yetkili insan onaylar.
2. **Gerçek geliştirmeyi başlatın.** Görev ekranında hazırlanan yayın profili ile AI, HUMAN veya
   HYBRID kod geliştirme biçimini seçin. Sistem gerçek depo revizyonunu ve yayın profilini doğrular.
3. **Analiz ve tasarım aşamalarını tamamlayın.** Sırayla koordinasyon, analiz, insan merkezli
   dönüşüm, açık kaynak araştırması, mimari ve UX/UI raporları hazırlanır. “Sonraki aşamaya devam et”
   AI taslağı üretebilir. İnsan uzman kendi rolünde raporu doğrudan da sunabilir.
4. **Her raporu başka bir insana inceletin.** Yetkili insan onaylar veya düzeltme ister. AI onay veremez;
   kişi kendi raporunu onaylayamaz. Taslak araştırma yapıldığının kanıtı değildir; gerçek bulgular eklenmelidir.
5. **Kodu geliştirin.** AI biçiminde sistem sabitlenen gerçek depoda değişiklik üretir. HUMAN biçiminde
   geliştirici, değişen dosyaları ve çalıştırılabilir testleri klasörden seçip yükler; ileri düzey JSON girişi de kullanılabilir. HYBRID iki
   yolu da kabul eder. Belirtilmeyen dosyalar korunur; insanın gönderdiği kod onun kimliğiyle kaydedilir.
6. **Test, güvenlik ve denetimi tamamlayın.** Bütün aday kaynak, değişmeyen testler dahil, ayrı
   çalıştırıcıya gönderilir. Uzmanlar kesin aday sürüm için bağımsız kabul ve güvenlik kanıtlarını sunar.
   AI kullanmadan ilerlemek için bağımsız incelemede “İnsan uzman incelemesi” seçilebilir.
7. **Derleme ve sağlık kontrolünü geçirin.** DevOps aşamasında kurumun onayladığı yürütücü kesin
   aday sürümü derler ve sağlık kontrolü yapar. Yalnızca “test edildi” yazan rapor yeterli değildir.
8. **Son insan onayını verin.** 11 aşamanın güncel onayları ve derleme/sağlık sonucu olmadan son onay
   verilemez. Önceki rapor değişirse bağlı sonraki onaylar ve eski plana bağlı aday geçersiz olur.
9. **Test edilen sürümü depoya gönderin.** “Onaylanan sürümü depoya gönder” aynı commit’i gerçek
   ürün deposunun `nd/...` dalına gönderir. Ana dala kendiliğinden birleştirme yapılmaz. Kaynak ana dal
   ilerlediyse güncel kaynakla yeniden kapsam ve test gerekir.
10. **Yayına alın.** Yetkili insan “Onaylanan sürümü yayına al” işlemini başlatır. Doğrulanan değişmez
    imaj kullanılır; sağlık kontrolü başarısızsa önceki çalışan sürüme dönülür. Başarılı tekrar isteği ikinci
    bir yayın yapmaz. Belirsiz hata durumunda körlemesine yeniden deneme engellenir.

İnsanla tamamen çalışma da mümkündür: uzman raporlarını elle sunun, HUMAN kod biçimini ve insan
incelemesini seçin. AI servisi gerekmez; ayrı test, derleme, sağlık ve insan onayı kapıları yine zorunludur.
Önceki raporlar ve kararlar silinmez. Göreve erişim yetkisi olan kişiler bunları sonradan açabilir.

## Kesinti ve sınırlar

Sunucu kesintisinden sonra “Kesintiden sonra durumu doğrula” işlemi önceki sürecin kayıtlarını
uzlaştırır. Hâlen çalışan işlem ele geçirilemez; insan tarafından durdurulan görev kendiliğinden açılmaz.
Belirsiz bir yayında yürütücünün kesin işlem/sürüm kaydı aranır; bilinmeyen durum operatör incelemesi ister.

Hazır Docker yürütücüsü tek konteynerli, durumsuz ürünler içindir. Veritabanı geçişi, kalıcı uygulama verisi,
kurum ağı, DNS/HTTPS ve sır yönetimi gereken ürünlerde bunları kapsayan onaylı kurum yürütücüsü gerekir.
Hazır test imajı Python ve kabuk içerir; diğer diller için uygun derleyiciyi ve çevrimdışı bağımlılıkları
barındıran incelenmiş test imajı kullanılır. Mevcut ürünün dili veya mimarisi değiştirilmez.

Git paketi 8 MiB; kaynak 200 normal UTF-8 dosya, dosya başına 64 KiB, toplam 256 KiB ile sınırlıdır.
Değişiklik paketi en çok 20 dosyadır. İkili dosya, alt modül, Git LFS ve dosya silme bu sözleşmede yoktur;
sistem bunları atlayarak başarılı görünmez. Merkezi AI bağlam sınırı aşılırsa daha küçük görev/ürün,
insan raporu/kodu veya ayrıca incelenmiş bir bağlantı gerekir. Evrensel depo desteği iddiası yoktur.

[Ayrıntılı teknik kılavuz](END-TO-END-DELIVERY.md) · [Doğrulama kaydı](DELIVERY-VALIDATION.md)
