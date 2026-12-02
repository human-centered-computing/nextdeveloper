# خدمة NextDeveloper (تجربة المرحلة A — ND-02 / ND-03 / ND-04 محاكاة)

> حالة الترجمة: مسودة بمساعدة الذكاء الاصطناعي، بانتظار مراجعة لغوية بشرية.

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

**الحالة:** خدمة تجريبية محلية للمرحلة A (بيانات اصطناعية ومحولات ذكاء اصطناعي وهمية؛ لا توجد مفاتيح حقيقية أو تفويض نشر إنتاجي).

## ما تم تنفيذه في هذه الوحدة
- **سير عمل دائم ND-02:** خدمة Spring Boot 3.4 / Java 21 مدعومة بـ PostgreSQL 17 وترحيلات Flyway (`V1__initial_schema.sql`)، مع استعادة الحالة بعد إعادة تشغيل الحاوية وإلغاء تكرار الأحداث (`processed_events`) وصندوق صادر معاملاتي (`outbox_events`).
- **الصلاحيات وتكامل NextID OIDC (ND-03):** تدعم التحقق من رموز NextID OIDC JWT (`NEXTDEVELOPER_OIDC_ENABLED=true` داخل NextLife) والمصادقة المحلية بالترويسات في الوضع المستقل، مع منح محدودة بالمشروع والمدة وفصل المؤلف والمراجع والموافق البشري، وتوجيه تدقيق اختياري إلى NextLog (`NEXTLOG_AUDIT_URL`).
- **عقد ذكاء اصطناعي محايد للمزود ND-04 (محاكاة فقط):** `AiProviderRouter` مع محولين وهميين مختلفين (`mock-codex` و`mock-gemini`) يفرضان مطابقة القدرات وسياسة تصنيف البيانات وحدود الميزانية وإعادة المحاولة المحدودة دون أي اتصالات خارجية.
- **حدود عقود المرحلة A وواجهة الويب متعددة اللغات (`ui/`):** محولات صريحة لـ `NextContribution` (`LOCAL_MOCK_NOT_BLOCKCHAIN`) و`NextHuman` (`UNAVAILABLE_DEFERRED`) و`NextRoadmap`، بالإضافة إلى واجهة ويب بـ 4 لغات (مع دعم RTL للعربية) تعمل تحت `/` و`/nextdeveloper/` مع تسجيل دخول NextID PKCE وقائمة وحدات NextLife (`/api/modules`).

## التشغيل والاختبار المحلي عبر Docker
```bash
cp .env.example .env   # لا تضف .env إلى Git أبداً
docker compose up -d --build
./scripts/docker-smoke-test.sh
docker compose down -v
```

## القيود المعروفة
- تستخدم المصادقة رموز تجربة محلية بدلاً من NextID/OIDC/mTLS؛ محولات الذكاء الاصطناعي وهمية؛ حالة `DELIVERED` محاكاة فقط دون كتابة في مستودعات المنتجات؛ رقابة `NextHuman` للمرحلة B مؤجلة صراحة (`UNAVAILABLE_DEFERRED`).
