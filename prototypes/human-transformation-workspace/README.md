# NextDeveloper Human Workspace Preview

[Türkçe özet](#türkçe)

A standalone design prototype for a human-centered institutional transformation workspace. Start from a synthetic project and its need, then compare three paths: a non-software solution, gathering missing evidence, or a justified software change. Open the evidence, rationale and authority panel to inspect how a decision would be reviewed.

**This is not the NextLife application.** It contains only synthetic content, does not call APIs, and does not persist or grant real approvals. The example review can be explored without running a deployment. The separate work was synthesized from a design discussion, not validated field results.

From this directory with Python 3 installed:

```sh
python3 -m http.server 8795 --bind 127.0.0.1
```

Open `http://localhost:8795/` on the same computer. Stop the server with Ctrl+C. The preview is self-contained in `index.html`; if port 8795 is occupied, use a different local port. No packages should be installed for the preview.

- [System design and ethics](https://github.com/human-centered-computing/nextroadmap/blob/main/NextDeveloper/NEXTLIFE-SYSTEM-DESIGN.tr.md)
- [Research and validation protocol](https://github.com/human-centered-computing/nextroadmap/blob/2225807ad074b8dd02ade1627acaab80d5345920/NextDeveloper/RESEARCH-AND-VALIDATION.tr.md)

## Türkçe

İlk tıklanabilir tasarım: Örnek bir kurum ihtiyacından “yazılımsız çöz”, “kanıtı tamamla” veya “geliştir” yollarına geçin. Sağ panelde kanıt, gerekçe ve yetki durumunu inceleyin. Gösterilen insan incelemesi gerçek bir onay değildir. Önizleme, çalışan NextDeveloper ve NextLife kurulumunu değiştirmez.

İncelenen örnek sürüme dönmek için GitHub'daki sabit commit bağlantısını kullanın. Ana dal ilerlese de o commit depoda kaldıkça ondan yeni dal oluşturabilirsiniz.

## Birleşik tasarım: karar ve kanıt

![Yerelde çalışan birleşik ekranın sentetik veriyle alınmış görüntüsü](preview.jpg)

- **Üç merkezli çizgiden:** Yetki, gerekçe ve tam sürüm bilgisi sağ panelde; inceleme gerçek bir onaya dönüşmüyor.
- **Merkezsiz çizgiden:** Yazılımsız çözüm, kanıtı tamamlama ve geliştirme eşit görünür; kod varsayılan değil.
- **Birleşik tasarım kararı:** Kurum ihtiyacı ana ekranda, denetim bilgisi yanında; tartışma aynı kullanıcının gerçek iş sonucuna ilişkin kanıt sağlamıyor.
- **Doğrulama:** Yerel ekran açıldı, yazılımsız yol seçildi ve gerçek onay/dağıtım yapmayan inceleme gösterildi. Mobil CSS bir tasarım hedefidir; gerçek mobil kurum akışı doğrulanmadı.

Bu dal bir deney tasarımı ve görsel referanstır, çalışır ürün veya yayına alınmış modül değildir. Ana dala alınmaz.

## İkinci tasarım sürümü

[Görüşler, model referansları ve test sonuçları](ROUND-02.tr.md)

[Üç merkezli ve merkezsiz tartışmanın yan yana sonuçları](SONUCLAR.tr.md)

[Üçüncü tasarım sürümü: iki sonuç, görüşler ve yerel kabul](ROUND-03.tr.md)

[Dördüncü tasarım sürümü: erişilebilirlik, iki sonuç ve yerel kabul](ROUND-04.tr.md)

[Altıncı tur: doğal dil, yazılımsız yol ve entegrasyon sınırı](ROUND-06.tr.md)
