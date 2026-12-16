# NextDeveloper · Gerekçe, plan ve gözlem

![Sentetik Chrome önizlemesi: gerekçe var, kanıt eksik, geliştirme incelemesi kapalı](preview.jpg)

A: Yazılımsız yolun yetersiz olduğu öne sürüldü, dayanak yok. B: Basılı liste farklı başvuru türlerinde yanlış sonuç verdi; başvuru türlerine göre eksik belge sayımı bir ölçüm planı, henüz araç etkisi kanıtı değil. İki yöntem aynı sentetik girdilerle açık biçimde tartışıldı. Bu bir kör deney veya insan araştırması değildir.

| Kaynak | Rol ve model | Görüşten tasarıma |
|---|---|---|
| R3-MURAT | Murat Delen, insan yönlendirmesi | Her dalda iki yöntemin sonucu da gösterilir; ayrı ekran, kanıt ve sabit sürüm birlikte tutulur. |
| R3-GEMINI | Gemini Web, Chrome, görünen etiket Hidrojen; tasarımcı | Üç merkezlide insan etkisi ve eksik dayanak görünür; merkezsizde süreç/araç ayrımı ve kanıt yolu açık kalır. Üç perspektifi tıklamayı zorunlu kılma önerisi uygulanmadı; tıklama kanıt değildir. |
| R3-CODEX | Codex CLI 0.172.0 / gpt-6.3-astra; geliştirici | Dayanak yoksa geliştirme ertelenir. Başvuru türü bazında eksik belge oranı ve sayısı, zaman ve emekten ayrı ele alınır. Bu sürüm ölçüm toplamaz. |
| R3-CLAUDE | Claude Sonnet 5.5 (Medium), Antigravity; geliştirici | Dayanaksız gerekçe ve yazılımsız denemeye ilişkin gözlem ayrılır. Veri yazma veya gerçek onay yok; revizyona bağlı gerçek yetki sonraki ürün testidir. |
| R3-CHATGPT | ChatGPT / HumanAI, kesin model kimliği gösterilmedi; tasarım sentezi | “Kanıt eksik”, “Ölçüm planlandı” ve “Sonuç gözlendi (beyan)” ayrıldı. Sonuncusunun metni de eksikse geliştirme önizlemesi açılmaz. Metin otomatik puanlanmaz veya doğrulanmaz. |

## İki yaklaşımın sonucu

- **Üç merkezli:** Karanlık, Aydınlık ve İnsan perspektifleriyle risk, fırsat ve insan etkisi ayrı görülebilir; ortak gerekçe bu farkları saklamaz. Her vakada üç alanı doldurma zorunluluğu getirilmedi.
- **Merkezsiz:** Yazılımsız yolu önce sınamak ve kanıtı tamamlamak açık seçenekler. Süreç iyileşmesi ile aracın etkisi aynı sonuç değildir. Ölçümle gösterilmemiş araç etkisi, “ölçülmedi” kalır.
- **Birleşik tasarım:** Aynı kanıt durumu kontrolünü görünür perspektif notuyla sunar; üçüncü bir tartışma yöntemi değildir.

## Yerel kabul

Masaüstü Chrome’da üç sürümde: genel iddia tek başına önizlemeyi açmadı; ölçüm planı yeterli sayılmadı; “sonuç gözlendi” seçilip gözlem boş bırakıldığında kapalı kaldı; gözlem yazılınca sentetik inceleme açıldı; boşlukla temizlenince tekrar kapandı. Bu ekran gözlemin doğruluğunu ölçmez ve gerçek kayıt, onay, API çağrısı veya dağıtım yapmaz.

**Sonraki tartışma sorusu:** İki yöntemde aynı kanıtı aramak kaç adım alıyor, hangi yanlış kararlara yol açıyor? Mobil ve klavyede aynı işlem ayrı denenmeli. Hız, doğruluk ve insan yükü ayrı kaydedilmeli.

[Önceki sürümün ekranı ve iki tartışma sonucu](https://github.com/human-centered-computing/nextdeveloper/tree/cdd0aec9ad2413b45a4035a8fb0d16098f4fb704/prototypes/human-transformation-workspace)
