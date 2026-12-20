"""Every built page must declare one absolute https canonical pointing at itself."""
from pathlib import Path
import unittest
from unittest.mock import patch

import check_site


class CanonicalTests(unittest.TestCase):
    def setUp(self):
        self.public = Path("/site")
        override = patch.object(check_site, "PUBLIC", self.public)
        override.start()
        self.addCleanup(override.stop)

    def errors(self, relative, head):
        path = self.public / relative
        page = check_site.Page(path)
        page.feed(f"<html><head>{head}</head><body></body></html>")
        return check_site.canonical_errors(path, page)

    def test_self_referencing_canonicals_pass_for_each_url_form(self):
        self.assertEqual(self.errors("index.html", '<link rel="canonical" href="https://whereday.com/">'), [])
        self.assertEqual(self.errors("blog/x/index.html", '<link rel="canonical" href="https://whereday.com/blog/x/">'), [])
        self.assertEqual(self.errors("about.html", '<link rel="canonical" href="https://whereday.com/about">'), [])

    def test_missing_canonical_fails(self):
        self.assertEqual(self.errors("about.html", '<link rel="alternate" href="/about">'), ["missing canonical link"])

    def test_second_canonical_fails_even_when_spelled_differently(self):
        errors = self.errors("about.html", '<link rel="canonical" href="https://whereday.com/about">'
                             '<link rel="Canonical" href="https://whereday.com/about">')
        self.assertRegex(errors[0], "expected one canonical link, found 2")

    def test_alternate_url_forms_fail(self):
        for href in ("http://whereday.com/about", "https://www.whereday.com/about", "/about",
                     "https://whereday.com/about.html", "https://whereday.com/about/",
                     "https://whereday.com/about?ref=x", "https://whereday.com/"):
            with self.subTest(href=href):
                self.assertRegex(self.errors("about.html", f'<link rel="canonical" href="{href}">')[0],
                                 "canonical mismatch")

    def test_directory_page_requires_trailing_slash(self):
        self.assertRegex(self.errors("blog/x/index.html", '<link rel="canonical" href="https://whereday.com/blog/x">')[0],
                         "canonical mismatch")


if __name__ == "__main__":
    unittest.main()
