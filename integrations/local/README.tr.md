# Yerel süreklilik

> Çeviri durumu: Yapay zekâ destekli taslak; insan dil incelemesi bekliyor.

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

Yetkili altyapıda Forgejo/GitLab pilotu; Git/LFS aynala, issue/review/proje ve ekleri ayrı dışa aktar, bağımlılık ve eserleri önbellekle, GitHub olmadan yerel CI ve geri yüklemeyi test et. Yedekleri şifrele ve kısıtla; ayrışan değişiklikleri insan incelemesiyle uzlaştır. Kurtarma hedeflerini ölç, ayna almak tek başına kurtarma değildir. Yerel kurulum yok.

## Docker şablonları
[Local Git](git/README.md): iş istasyonu Forgejo/SQLite, sunucu Forgejo/PostgreSQL, bağımsız katkı akışı, güvenlik/kurtarma kabulü. Kurulum, korumalı dal ve eşitleme ayrı onaylı pilota ertelendi; canlı servis yok.