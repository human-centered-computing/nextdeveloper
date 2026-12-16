# NextDeveloper · İkinci tasarım sürümü

![Chrome: geliştirme gerekçesi boş ve inceleme önizlemesi kapalı](preview.jpg)

## Uygulanan karar
Yazılımsız çözümün neden yetmediği belirtilmeden geliştirme yolunda insan incelemesi önizlemesi açılmaz. Yazılımsız çözüm ve kanıt toplama yolları değişmez. Metin girmek gerçek onay veya gerekçenin yeterli olduğuna dair bir karar değildir.

| Görüş kimliği | Katılımcı ve model | Tasarım etkisi |
|---|---|---|
| R2-MURAT | Murat Delen, insan yönlendirmesi | Yazılım yalnızca bir seçenek. Her yaklaşımın kodu, görseli ve gerekçesi ayrı dalda tutulur. |
| R2-CODEX | Codex CLI 0.172.0, gpt-6.3-astra; geliştirici | Önceki üç sürüm boş gerekçeyle önizlemeye izin veriyordu. Boş ve yalnız boşluk içeren gerekçe engellenir. |
| R2-GEMINI | Google Gemini Web / Chrome, görünen model etiketi Hidrojen; tasarımcı | Görünür ve klavyeyle odaklanan gerekçe. Üç merkezlide ortak gerekçe, merkezsizde süreç/araç ayrımı, birleşikte perspektif bağlamı. |
| R2-CLAUDE | Claude Sonnet 5.5 Medium / Antigravity; geliştirici | Kanıt boşluğu ve riskler görünür olsun. Birleşik sürümde bu koşullar açıklanır; dinamik risk sınıflandırması yapılmaz. |
| R2-CHATGPT | ChatGPT / HumanAI, oturumda kesin model kimliği gösterilmedi; tasarım sentezi | Yalnız geliştirme yoluna zorunlu gerekçe, diğer yollar açık; metin girişi ile insanın kararını ayır. |

Bu görüşler tasarım kaynağıdır; akademik atıf, saha verisi veya etki kanıtı değildir. Üç Codex incelemesi aynı ortak kodu denetledi. Özel ham oturumlar yayımlanmadı.

## Yerel kabul
Masaüstü Chrome'da Enter ile geliştirme seçilince alan odaklandı. Boş gerekçe ve yalnız boşluk engellendi. Metin girince önizleme açıldı, silince kapandı. Yazılımsız çözüm ve kanıt toplama yolları açık kaldı. Bu sentetik prototip API çağrısı, gerçek kayıt, yetkilendirme, onay veya dağıtım yapmaz. Mobil kullanım, gerekçe kalitesi ve insan faydası ölçülmedi.

## Sonraki soru
Aynı vakalarda gerçek kanıta dayanan ve yüzeysel gerekçeyi ayırmaya hangi görünüm yardım ediyor? Örnekleri eşleştir; hata ve yükü ayrı ölç.

**Bu dalın odağı:** Birleşik: eksik kanıt ve perspektif incelemesi.

[Önceki sürüm](https://github.com/human-centered-computing/nextdeveloper/tree/a21afc382d983e5e2ff5b6f0f74f80f7f99d6617/prototypes/human-transformation-workspace)
