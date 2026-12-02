# NextDeveloper Servisi (Faz A Pilotu — ND-02 / ND-03 / ND-04 Mock)

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

**Durum:** Yerel Faz A pilot servisi (sentetik veriler, mock yapay zekâ sağlayıcıları; canlı dış kimlik bilgisi veya üretim dağıtım yetkisi yoktur).

## Bu modülde uygulananlar
- **ND-02 kalıcı iş akışı:** Flyway şema geçişleri (`V1__initial_schema.sql`), konteyner yeniden başlatmaları sonrası tam durum geri yükleme, idempotent olay tekilleştirme (`processed_events`) ve işlemsel outbox (`outbox_events`) içeren PostgreSQL 17 destekli Spring Boot 3.4 / Java 21 servisi.
- **ND-03 yetkilendirme ve NextID OIDC entegrasyonu:** NextLife içinde NextID OIDC JWT doğrulamasını (`NEXTDEVELOPER_OIDC_ENABLED=true`) ve bağımsız yerel pilot modunda başlık kimlik doğrulamasını (`X-ND-Actor-Id` + `X-ND-Actor-Token`), kapsamlı/süreli/iptal edilebilir proje yetkilerini, yazar–bağımsız inceleyici–insan onaylayıcı ayrımını, yapay zekâ onay/teslimatının koşulsuz reddini ve isteğe bağlı NextLog denetim iletimini (`NEXTLOG_AUDIT_URL`) destekler.
- **ND-04 sağlayıcıdan bağımsız yapay zekâ sınırı (yalnızca mock):** Yetenek eşleştirme, veri sınıflandırma politikası, bütçe sınırı ve sınırlı yeniden denemeyi uygulayan `AiProviderRouter` ile iki ayrı sentetik mock adaptör (`mock-codex`, `mock-gemini`). Dış API çağrısı veya canlı gizli anahtar yoktur.
- **ND-P01 Faz A sözleşme sınırları ve çok dilli arayüz (`ui/`):** `NextContribution` (`LOCAL_MOCK_NOT_BLOCKCHAIN`), `NextHuman` (`UNAVAILABLE_DEFERRED`, sahte olumlu değerlendirme üretmez) ve `NextRoadmap` adaptörleri ile `/` ve `/nextdeveloper/` altında çalışan 4 dilli (TR/EN/DE/AR + RTL), NextID PKCE (S256) ve NextLife modül menüsü (`/api/modules`) uyumlu web arayüzü.

## Yerel Docker çalıştırma ve doğrulama
```bash
cp .env.example .env   # .env dosyasını Git'e eklemeyin; yerel yer tutucuları düzenleyebilirsiniz
docker compose up -d --build
./scripts/docker-smoke-test.sh
docker compose down -v
```

## Bilinen kısıtlar
- Kimlik doğrulama, NextID/OIDC/mTLS yerine yerel sentetik pilot belirteçleri kullanır.
- Yapay zekâ adaptörleri deterministik mock'lardır; canlı ticari veya yerel LLM çağrılmaz.
- `DELIVERED` yalnızca simüle edilmiş iş akışı durumudur; ürün deposuna yazma veya üretim dağıtımı yapılmaz.
- `NextHuman` Faz B gözetimi ertelenmiştir (`UNAVAILABLE_DEFERRED`); bağımsız insan incelemesi ve deterministik kontroller zorunludur.
