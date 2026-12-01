# Core

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

**Durum:** ND-01 harici bağımlılıksız Java 21 alan çekirdeği (`org.hcc.nextdeveloper.core`) ve 12 sentetik kabul testi (`Nd01AcceptanceTests`, ND-01-T01..ND-01-T12) uygulandı. Çalışma zamanında sıfır harici bağımlılık içerir.

Görev, rol, ayrık insan/yapay zekâ/hibrit aktör, kapsamlı ve süreli yetki, değişmez çıktı revizyonu, bağımsız kontrol, eski revizyon geçersizleştirme, idempotent tekrar koruması, sentetik katkı kanıtı ve yalnızca insan onay/simüle teslimat sözleşmelerini; ayrıca sürümlü Faz A sağlayıcı ve entegrasyon portlarını (`AiProviderAdapter`, `NextContributionPort`, `NextHumanOversightPort`, `NextRoadmapPort`) uygular.

Alan düzeyindeki kontroller çalışma zamanı kimlik doğrulamasının, zorunlu GitHub dal korumasının veya üretim yetkilendirmesinin yerine geçmez. Ürünler çalışma zamanında bu çekirdekten bağımsızdır.

Bkz. [insan-AI görev ve yetki sözleşmesi](TASK-ROLE-CONTRACT.md) ve [Faz A kalıcı servis](../service/README.tr.md).