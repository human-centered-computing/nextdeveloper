"""Cross-language resource completeness and Arabic layout contract."""
import json
import re
import unittest
from pathlib import Path
from html.parser import HTMLParser

ROOT = Path(__file__).resolve().parents[1]

class ElementInventory(HTMLParser):
    def __init__(self):
        super().__init__()
        self.elements = []

    def handle_starttag(self, tag, attributes):
        self.elements.append((tag, dict(attributes)))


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


    def test_acceptance_guidance_is_described_localized_and_not_a_new_form_value(self):
        page = ElementInventory()
        page.feed((ROOT / "ui/public/index.html").read_text())
        criteria = [attrs for tag, attrs in page.elements
                    if tag == "textarea" and attrs.get("name") == "acceptanceCriteria"]
        self.assertEqual(len(criteria), 1)
        self.assertIn("required", criteria[0])
        self.assertEqual(criteria[0].get("aria-describedby"), "acceptance-outcome-hint")
        hints = [attrs for tag, attrs in page.elements if attrs.get("id") == "acceptance-outcome-hint"]
        self.assertEqual(len(hints), 1)
        self.assertEqual(hints[0].get("data-i18n"), "acceptanceOutcomeHint")
        guide_keys = {"acceptanceOutcomeHint", "acceptanceOutcomeSummary",
                      "acceptanceOutcomeExample", "acceptanceOutcomeBoundary"}
        guide = [(tag, attrs) for tag, attrs in page.elements if attrs.get("data-i18n") in guide_keys]
        self.assertEqual({attrs["data-i18n"] for _, attrs in guide}, guide_keys)
        self.assertIn(("summary", {"data-i18n": "acceptanceOutcomeSummary"}), guide)
        self.assertTrue(all(tag in {"summary", "p"} and "name" not in attrs
                            and "href" not in attrs for tag, attrs in guide))
        for lang in ("en", "tr", "de", "ar"):
            data = json.loads((ROOT / f"ui/public/assets/i18n/{lang}.json").read_text())
            self.assertTrue(all(data.get(key, "").strip() for key in guide_keys), lang)
