# NextDeveloper — Yerel Git altyapısı

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

**Durum:** Docker tabanlı kurulum şablonları; henüz kurulum yapılmadı, çalıştırılmadı veya güvenlik doğrulaması tamamlanmadı.

## İki çalışma modeli

- **Geliştirici bilgisayarı:** [Forgejo + SQLite](workstation/compose.yaml). Tek makinede Docker, kalıcı veri alanı, yalnızca yerel erişim. Basit katkılar için normal Git de yeterlidir.
- **Sunucu:** [Forgejo + PostgreSQL](server/compose.yaml). Ayrı veritabanı ağı ve kalıcı depolama, kısıtlı erişim. Uzaktan erişim için daha sonra güvenli VPN/TLS geçidi tasarlanır. Hiçbir gerçek şifre veya sunucu adresi şablonlarda bulunmaz.

Her geliştirici kendi çalışma ortamını yönetir. Human-Centered Computing organizasyonu ortak açık kaynak katkı ve yayın noktasıdır. Örneğin NextCode geliştiricisi kendi bilgisayarında veya sunucusunda ilgili projeyi klonlar, ayrı dalda geliştirir, Docker ortamında test eder ve katkı kaydını hazırlar. Denetimden sonra yalnızca paylaşılmasına izin verilen değişiklikleri NextCode'un kendi GitHub deposuna pull request olarak gönderir. İnsan onayı ve bağımsız denetim olmadan ana dala doğrudan göndermez. NextDeveloper başka projelerin kaynak kodlarını kendi deposuna toplamaz.

GitHub kesilirse yerelde devam edilir. bağlantı geri geldiğinde her iki taraftaki değişiklikler karşılaştırılır; geçmiş ezilmez, çakışmalar yeni inceleme ile çözülür. Yedekler kod dışında görevleri, değerlendirmeleri, ekleri, Git LFS nesnelerini, paketleri ve Docker imajlarını da kapsar; şifreli ve yetki kontrollü saklanır. Geri yükleme ve çevrimdışı derleme/test gerçek pilotta doğrulanacaktır.

Kurulum aşamasında ayrı bir test deposunda ana dal koruması, bağımsız kullanıcı kimlikleri, başarısız testte birleştirme engeli ve güncelleme sonrası geçersizleşen onaylar sınanacaktır. Güvenlik denetimleri kanıtlanmadan üretim ortamına geçilmeyecektir. Ayrıntılar: [Installation and contribution guide](README.md) · [Acceptance and recovery plan](ACCEPTANCE.md).
