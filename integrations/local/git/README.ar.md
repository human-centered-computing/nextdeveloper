# NextDeveloper Local Git

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

> هذه خلاصة مترجمة قيد المراجعة وليست ترجمة كاملة. يرجع إلى [المصدر الإنجليزي](README.md) للتفاصيل ومعايير القبول.

قوالب Docker مقترحة لا خدمة مثبتة أو معتمدة. محطة Forgejo/SQLite loopback وخادم Forgejo/PostgreSQL 17 بشبكة معزولة. التثبيت اختياري. تحقق من المنشأ والدعم والإصدار والبصمة؛ .env محلي والأسرار خارج Git وpull_policy: never. مستخدم قاعدة منفصل بأقل صلاحية ولا كشف 5432 أو الإعداد؛ TLS/VPN والوكيل بعد المراجعة. هويات بشر ووكلاء منفصلة وحماية main وفحص runner. PR للمنتج بمراجعة مستقلة وموافقة بشرية؛ عند الانقطاع عمل محلي أو انتظار وتسوية مضبوطة. نسخ Git/LFS والبيانات والقطع واختبار دون اتصال واستعادة. لا تفويض تثبيت.

## روابط المصدر

- [Workstation](workstation/compose.yaml)
- [Server](server/compose.yaml)
- [Forgejo releases](https://forgejo.org/releases/)
- [Docker installation documentation](https://forgejo.org/docs/v15.0/admin/installation/docker/)
- [official image](https://hub.docker.com/_/postgres)
- [branch protection](https://forgejo.org/docs/latest/user/repository/protection/)
- [repository permissions](https://forgejo.org/docs/v17.0/user/collaboration/repo-permissions/)
- [Human-Centered Computing](https://github.com/human-centered-computing)
- [security, recovery and sync plan](ACCEPTANCE.md)