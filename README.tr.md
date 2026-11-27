# NextDeveloper

[English](README.md) · [Türkçe](README.tr.md)

**İnsan merkezli yazılım fabrikası — insan ve yapay zekâ iş birliği, bağımsız doğrulama, açık kaynak teslimatı.**

NextDeveloper bağımsız bir Human-Centered Computing projesidir. Yazılım teslimatını koordine eder; diğer ürünlerin kod depolarına veya çalışma zamanına sahip değildir. Her ürünün kendi deposu, sorumlusu, sürüm döngüsü ve lisansı vardır.

**Durum:** Dokümantasyon ve mimari temeller. Henüz çalışan fabrika, konuşlandırılmış ajan, uygulanan CI geçitleri veya doğrulanmış çevrimdışı kurtarma yeteneği yoktur.

## Roller ve çalışma alanları

| Rol | Birincil çalışma alanı | Sorumluluk |
|---|---|---|
| Orkestratör (Orchestrator) | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) | Görev atama, koordinasyon, eskalasyon |
| Analist (Analyst) | [NextRoadmap](https://github.com/human-centered-computing/nextroadmap) | Esas proje analizi ve planlama |
| İnsan Merkezli Dönüşüm Mimarı (Human-Centered Transformation Architect) | [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | İnsan ihtiyaçları, katılımcı dönüşüm, haklar ve sonuç ölçütleri |
| Teknik Mimar (Architect) | [NextArchitecture](https://github.com/human-centered-computing/nextarchitecture) | Teknik ADR, sözleşmeler ve sınırlar |
| UX/UI Tasarımcısı (UX/UI designer) | [NextDesign](https://github.com/human-centered-computing/nextdesign) | Özgün ürün deneyimi, arayüz ve erişilebilirlik |
| Yazılım Geliştirici (Developer) | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [NextCode](https://github.com/human-centered-computing/nextroadmap/tree/main/NextCode) | Teslimat koordinasyonu; kaynak kod ürün depolarında kalır |
| Açık Kaynak Uzmanı (Open-source specialist) | [NextOpenSource](https://github.com/human-centered-computing/nextopensource) | Üst kaynak/Core seçimi, lisans ve uyarlama kanıtları |
| Test Uzmanı (Test specialist) | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Bağımsız test ve kalite kanıtları |
| Güvenlik Uzmanı (Security specialist) | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Tehdit modelleme, güvenlik kanıtları ve iyileştirme |
| Denetçi (Auditor) | [NextAudit](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAudit) | Bağımsız kanıt denetimi; kendi çalışmasını onaylayamaz |
| DevOps Uzmanı (DevOps) | [NextDevOps](https://github.com/human-centered-computing/nextdevops) | Derleme, sürüm hazırlığı, geri alma ve operasyonel süreklilik |
| İnsan Onaylayıcı (Human approver) | [NextApproval](https://github.com/human-centered-computing/nextroadmap/tree/main/NextApproval) | Yalnızca yetkili insan kararı; bağımsız inceleme gerekli |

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
