[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextDeveloper

![İki kişi, taslaktan teste uzanan süreçte ahşap ve bakır bir prototipi geliştirip inceliyor.](assets/module-cover.jpg)

[Revizyona bağlı uçtan uca geliştirme](docs/END-TO-END-DELIVERY.tr.md): gerçek ürün deposu, 12 zorunlu insan onay kapısı, insan/AI kodu, test edilen sürümün depoya gönderimi ve yapılandırılmış derleme/sağlık/yayın/geri dönüş akışı eklendi. Kapsamı onaylanan görev için açıkça etkinleştirilir; canlı kurum yayını ayrı operatör işlemidir.

Eklenen [12 modüllü uzman çalışma alanı](docs/MODULE-WORKSPACES.md), rol bazlı insan/AI rapor sunumu, bağımsız insan kararı ve kalıcı aşama raporu geçmişi sağlar. [12 örnek kullanıcı ve yetki](config/module-access.example.json) dahildir. Yerel pilot; rapor onayı ürün yayın izni değildir. Ayrıntılı kılavuz İngilizcedir.

## 0.1.0-rc.1 sürüm adayı

Mevcut fabrika pilotuna kalıcı çok dosyalı proje çıktısı ve kimlik doğrulamalı ZIP indirme,
daha sıkı dosya yolu/test doğrulaması, proje yetkisine bağlı çalıştırma ve okuma erişimi,
giriş yapamayan iç çalışanlar ve geçerli revizyondaki beyan edilmiş insan/AI katkı sayıları eklendi.
Varsayılan arayüz dili İngilizcedir; Türkçe, Almanca ve Arapça (RTL) seçilebilir.
Mevcut içerik ve geliştirme geçmişi korunur. [Sürüm ve doğrulama kaydı](docs/RELEASE-0.1.0-rc.1.md) İngilizce kanonik kaynaktır.

Git tabanı sentetiktir; hedef ürün reposunun kopyası değildir. Üretilen testlerin çalıştırılması
varsayılan olarak kapalıdır; ayrı, geçici ve kimlik bilgisi içermeyen bir ortam gerektirir.
Katkı sayıları doğrulanmış yazarlık, emek yüzdesi veya insani fayda ölçümü değildir.
Otomatik kontroller ve AI notları bağımsız insan incelemesinin yerine geçmez.
Derleme: `mvn -B verify`; Python: `python3 -m unittest discover -s tests -v`.
Yerel pilot: `docker compose up -d --build`, ardından `./scripts/docker-smoke-test.sh`.
Bu özel depo için bir önizleme sürüm adayıdır; üretim kurulumu değildir.

**İnsan merkezli yazılım fabrikası — insan ve yapay zekâ iş birliği, bağımsız doğrulama, açık kaynak teslimatı.**

NextDeveloper bağımsız bir Human-Centered Computing projesidir. Yazılım teslimatını koordine eder; diğer ürünlerin kod depolarına veya çalışma zamanına sahip değildir. Her ürünün kendi deposu, sorumlusu, sürüm döngüsü ve lisansı vardır.

**Durum:** Faz A yazılım fabrikası pilotu uygulandı (`core/` harici bağımlılıksız Java 21 ND-01 alan çekirdeği + 12 kabul testi; `service/` NextID OIDC JWT destekli, isteğe bağlı NextLog aktarımlı, izole Git çalışma alanında sınırlı öz-düzeltme ve kesin-commit güvenlik taramalı otonom boru hattına sahip Spring Boot 3.4.5 + PostgreSQL 17 servisi ile deterministik mock ve yapılandırılabilir yerel/bulut yapay zekâ adaptörleri; `ui/` `/nextdeveloper/` alt yoluna hazır 4 dilli NextLife arayüzü). Canlı bulut/yerel yapay zekâ uç noktaları operatör tarafından sağlanan çalışma zamanı ortam değişkenlerini gerektirir ve yapılandırılmadığında güvenli kapanır; henüz GitHub yazma kimlik bilgisi, NextHuman Faz B servisi (`UNAVAILABLE_DEFERRED`), NextContribution blokzinciri (yalnızca yerel mock) veya üretim dağıtım yetkisi yoktur.

## Roller ve çalışma alanları

| Rol | Birincil çalışma alanı | Sorumluluk | Detaylı açıklama |
|---|---|---|---|
| Orkestratör (Orchestrator) | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) | Görev atama, koordinasyon, eskalasyon | Yetkilendirilmiş proje kapsamını okuyarak teslimat sürecinin tamamını koordine eder; görevleri uygun insan, yapay zekâ veya hibrit uzmana atar, bağımlılıkları ve devirleri takip eder, çözülmeyen konuları veya onay gereksinimlerini yetkili kişiye iletir. Kesin çıktı sürümlerine bağlantı verir; kendi yetkisini genişletemez, kendi çalışmasını onaylayamaz veya insan kararını atlayamaz. |
| Analist (Analyst) | [NextRoadmap](https://github.com/human-centered-computing/nextroadmap) | Esas proje analizi ve planlama | Uygulama öncesinde mevcut durumu, insan ihtiyaçlarını, gereksinimleri, eksikleri, alternatifleri, açık kaynak yeniden kullanım fırsatlarını, riskleri, bağımlılıkları ve kabul ölçütlerini araştırır. NextRoadmap'teki mevcut proje klasörünü günceller, incelenen uzmanlık kanıtlarını bağlar ve kapsamı belirli değişiklikleri incelemeye sunar. Analiz tek başına geliştirme yetkisi vermez. |
| İnsan Merkezli Dönüşüm Mimarı (Human-Centered Transformation Architect) | [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | İnsan ihtiyaçları, katılımcı dönüşüm, haklar ve sonuç ölçütleri | İnsanların ve toplulukların temel ihtiyaçlarını belirler; değişiklik yapmama dahil toplumsal, kurumsal, süreçsel ve teknik dönüşüm alternatiflerini değerlendirir; katılımı, hakları, kapsayıcılığı ve özerkliği gözetir. Kendi proje çalışma alanında başlangıç değerini, hedefi, fayda ve zarar göstergelerini kaydeder; incelenen bulguları NextRoadmap'e aktarır, NextResult ve NextAudit ile sonuç doğrulamasını koordine eder. Teknik mimarinin veya insan onayının yerine geçmez. |
| Teknik Mimar (Architect) | [NextArchitecture](https://github.com/human-centered-computing/nextarchitecture) | Teknik ADR, sözleşmeler ve sınırlar | İncelenmiş gereksinimleri ve insan faydası hedeflerini teknik mimariye dönüştürür: alan ve hizmet sınırları, veri sahipliği, API/olay sözleşmeleri, bağımlılık kararları, performans, dayanıklılık ve sürdürülebilir bakım. Alternatifleri ve ödünleşimleri NextArchitecture'da Mimari Karar Kayıtları (ADR) olarak belgeler; uygulama öncesinde incelemeye sunar. |
| UX/UI Tasarımcısı (UX/UI designer) | [NextDesign](https://github.com/human-centered-computing/nextdesign) | Özgün ürün deneyimi, arayüz ve erişilebilirlik | Yetkili kullanıcı ihtiyaçlarını ve görevlerini araştırır; özgün kullanıcı yolculukları, bilgi mimarisi, etkileşim modelleri, görsel kimlik ve prototipler geliştirir. NextDesign'da erişilebilirlik, kullanılabilirlik, klavye kullanımı ve yerelleştirme ölçütlerini tanımlar; yetki dahilinde kullanıcılarla alternatifleri değerlendirir ve uygulama öncesi insan konsept onayı alır. Tescilli arayüzleri kopyalamaz. |
| Yazılım Geliştirici (Developer) | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [NextCode](https://github.com/human-centered-computing/nextroadmap/tree/main/NextCode) | Teslimat koordinasyonu; kaynak kod ürün depolarında kalır | Yetkilendirilmiş gereksinimler ile incelenen teknik ve tasarım kararlarını bağımsız ürün deposunda kapsamı belirli kod, test ve dokümantasyona dönüştürür. Özgün geliştirme veya üst kaynak geçmişini koruyan uyarlama yolunu izler; değişiklikleri, kısıtları ve tekrarlanabilir doğrulamayı kaydeder, PR'ları bağımsız incelemeye sunar. Kendi değişikliklerini onaylayamaz veya otonom olarak yayınlayamaz. |
| Açık Kaynak Uzmanı (Open-source specialist) | [NextOpenSource](https://github.com/human-centered-computing/nextopensource) | Üst kaynak/Core seçimi, lisans ve uyarlama kanıtları | Özgün geliştirme önermeden önce mevcut Core ve üst kaynak alternatiflerini araştırır. NextOpenSource'da kesin kaynak sürümlerini, lisansları, bildirimleri, kökeni, bakım durumunu, bağımlılıkları, güvenlik risklerini, genişletme ve uyarlama sınırlarını ve güncelleme stratejisini kaydeder. Üst kaynak geçmişi ve atıfları korur, yerelleştirme ve özgün ürün değerini ayırır, öneriyi incelemeye sunar. |
| Test Uzmanı (Test specialist) | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Bağımsız test ve kalite kanıtları | İncelenmiş kabul ölçütlerine göre yetkilendirilmiş bağımsız işlevsel, entegrasyon, regresyon, performans ve erişilebilirlik doğrulamalarını planlar ve yürütür. Test edilen kesin çıktı sürümlerini, tekrarlanabilir yöntemleri, gerçek sonuçları, hataları, kısıtları ve yeniden test kanıtını NextSecurity'deki proje klasörüne kaydeder; çalıştırılabilir testler ürün deposunda kalır. Kabul doğrulaması geliştiriciden bağımsızdır. |
| Güvenlik Uzmanı (Security specialist) | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Tehdit modelleme, güvenlik kanıtları ve iyileştirme | Açıkça yetkilendirilmiş kapsamda tehditleri, açıkları, mahremiyet ve erişim risklerini ve yazılım tedarik zinciri sorunlarını belirler. Tehdit modellerini, izinli kontrolleri, hassas veri içermeyen bulguları, düzeltme önceliklerini ve kesin sürümde yeniden test kanıtını NextSecurity'ye kaydeder; hassas kanıt onaylı kısıtlı kanallarda kalır. Varsayılan üretim erişimi yoktur ve yayın yetkisi veremez. |
| Denetçi (Auditor) | [NextAudit](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAudit) | Bağımsız kanıt denetimi; kendi çalışmasını onaylayamaz | Onaylı gereksinimlere, insan merkezli ilkelere, kaliteye, güvenliğe, lisanslara ve yönetişim kurallarına uygunluğu kesin sürüme ait kanıtlar üzerinden bağımsız inceler. Entegrasyon tamamlandığında NextAudit'te bulguları, çıkar çatışmalarını, kısıtları ve inceleme sonucunu kaydeder; gerekirse düzeltme veya üst değerlendirme ister. İncelenen çıktıyı değiştirmez, kendi çalışmasını denetlemez veya gereken insan onayının yerine geçmez. |
| DevOps Uzmanı (DevOps) | [NextDevOps](https://github.com/human-centered-computing/nextdevops) | Derleme, sürüm hazırlığı, geri alma ve operasyonel süreklilik | Tekrarlanabilir derlemeleri, çıktı kökenini, ortam önkoşullarını, teslimat ve geri alma planlarını, izleme, yedekleme/geri yükleme ve süreklilik kanıtlarını hazırlar. NextDevOps'ta proje bazlı operasyon kayıtlarını tutar ve NextSecurity, NextAudit, NextMonitor ve NextLog ile yetkili doğrulamayı koordine eder. Üretim dağıtımı, kimlik bilgileri ve yayın ayrı insan yetkilendirmesi gerektirir. |
| İnsan Onaylayıcı (Human approver) | [NextApproval](https://github.com/human-centered-computing/nextroadmap/tree/main/NextApproval) | Yalnızca yetkili insan kararı; bağımsız inceleme gerekli | Sorumlu ve yetkili insan; kapsamı, riskleri, bağımsız kanıtları, çözülmemiş bulguları ve kesin çıktı sürümünü inceleyerek yetkilendirme, reddetme, erteleme veya düzeltme isteme kararı verir. Kararı ve gerekçesini geçerli onay sürecinde (entegrasyonu tamamlandığında NextApproval) kaydeder. Sürüm değiştiğinde yeniden inceleme gerekir; yapay zekâ bu rolün yerine geçemez. |

İnsan Onaylayıcı dışındaki uzman roller yetkilendirilmiş insan, yapay zekâ veya hibrit olarak yürütülebilir. Onaylayıcı yalnızca insandır. NextRoadmap, NextArchitecture, NextDesign, NextOpenSource, NextSecurity, NextDevOps ve [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) kök standartları ve proje bazlı klasörleri olan bağımsız özel dokümantasyon alanlarıdır; NextDeveloper kayıtları tekrarlamaz, koordinasyonu sağlar ve kesin sürümlere bağlantı verir. NextCode, NextResult, NextAudit ve NextApproval bağlantıları, entegrasyonlar gerçekleştirilene kadar planlanan modül analizlerini gösterir. İnsan Merkezli Dönüşüm Mimarı kendi çalışma alanında proje bazlı dönüşüm kayıtlarını tutar, incelenen bulguları esas NextRoadmap analizine bağlar; NextVoice, NextVote, NextProject ve bağımsız NextResult/NextAudit sonuç incelemesiyle çalışır; teknik mimar değildir. Test ve güvenlik NextSecurity'de birlikte yürütülür, ayrı NextTest kurulmaz. Çalışan entegrasyon, otonom üretim yetkisi veya doğrulanmış servis yeteneği iddia edilmez.

## Mimari

- Java/Spring Boot modüler çekirdeği (kalıcı iş akışları için Temporal bir adaydır).
- Rol tabanlı insan, yapay zekâ ve hibrit çalışma; bağımsız inceleme ve insan yayın onayı.
- Değiştirilebilir yapay zekâ sağlayıcıları; her adaptör yapılandırma ve yeteneklerini yönetir, zorunlu model yoktur.
- İki hat: özgün geliştirme ve üst kaynak geçmişini koruyan açık kaynak uyarlama.
- GitHub öncelikli proje/kod iş birliği; doğrulanmış yerel süreklilik ve ileride NextLife entegrasyonu.
- Ürüne özgü özgün UX/UI, erişilebilirlik, tekrarlanabilir testler, güvenlik ve lisans incelemesi.
- NextContribution için katkı kanıtı, NextAudit için bağımsız denetim ve entegrasyon tamamlandığında NextResult ile gerçek insan etkisinin ölçümü.

[Mimari](docs/ARCHITECTURE.md) · [Yol haritası](docs/ROADMAP.md) · [Roller](agents/README.md) · [İş akışı](workflows/README.md) · [Güvenlik](security/README.md).

Kuruluş [HCC politikalarını](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md) ve ortak yönetişim standartlarını kullanır. Depo özeldir; açık kaynak yayın incelemeye bağlıdır. Varsayılan lisans AGPL-3.0'dır; üst kaynak bileşenleri kendi geçerli lisanslarını korur. İngilizce README esas alınır; Türkçe README eşdeğer tutulur.

## API doküman portalı ve gizlilik politikası

Modül API ve rehber sürümleri `/nextdeveloper/<modül-kimliği>` altında, örneğin `/nextdeveloper/nextai` adresindedir; `/nextdeveloper/docs` kurum modüllerini listeler. NextRoadmap her modülün dokümanına bağlanır. Portal commit sürümünü, kaynak dil yedeğini, yerel indirmeyi ve yayımlanmamış API bilgisini açıkça gösterir. Örnekleri çalıştırmaz, API yetkisi vermez. NextAI kurum dışı maskelemesi zorunludur; kurum içi maskeleme yönetim ayarıdır. Durdurma, dış erişim ve sınırlar eski yardım uçlarında da uygulanır. [API kullanımı](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.tr.md).
