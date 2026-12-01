"""Cross-language resource completeness and Arabic layout contract."""
import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

class LocalizationTests(unittest.TestCase):
    def test_all_four_languages_cover_canonical_keys_and_ui_references(self):
        resources = {lang: json.loads((ROOT / f"ui/public/assets/i18n/{lang}.json").read_text())
                     for lang in ("en", "tr", "de", "ar")}
        keys = set(resources["en"])
        script = (ROOT / "ui/public/app.js").read_text()
        referenced = set(re.findall(r"\bt\('([^']+)'\)", script))
        for lang, data in resources.items():
            self.assertEqual(keys, set(data), lang)
            self.assertTrue(referenced <= set(data), (lang, referenced - set(data)))
            self.assertTrue(all(isinstance(value, str) and value.strip() for value in data.values()), lang)

    def test_english_default_and_arabic_rtl_are_retained(self):
        script = (ROOT / "ui/public/app.js").read_text()
        self.assertIn("localStorage.getItem('nd_lang') || 'en'", script)
        self.assertIn("safeLang === 'ar' ? 'rtl' : 'ltr'", script)
