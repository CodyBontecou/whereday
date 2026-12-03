"""Sample data files under /samples/ must carry X-Robots-Tag: noindex."""
from pathlib import Path
import unittest

import check_site


class SampleHeaderTests(unittest.TestCase):
    def test_published_headers_cover_samples(self):
        text = (Path(check_site.PUBLIC) / "_headers").read_text(encoding="utf-8")
        self.assertEqual(check_site.samples_noindex_errors(text), [])

    def test_splat_rule_with_noindex_passes(self):
        text = "# comment\n/samples/*\n  X-Robots-Tag: noindex\n\n/samples/a.json\n  Content-Disposition: attachment\n"
        self.assertEqual(check_site.samples_noindex_errors(text), [])

    def test_missing_rule_fails(self):
        text = "/samples/a.json\n  Content-Disposition: attachment\n"
        self.assertEqual(len(check_site.samples_noindex_errors(text)), 1)

    def test_rule_without_noindex_fails(self):
        self.assertEqual(len(check_site.samples_noindex_errors("/samples/*\n  X-Robots-Tag: nofollow\n")), 1)

    def test_narrower_pattern_does_not_count(self):
        self.assertEqual(len(check_site.samples_noindex_errors("/samples/*.gpx\n  X-Robots-Tag: noindex\n")), 1)

    def test_detaching_the_header_for_one_sample_fails(self):
        text = "/samples/*\n  X-Robots-Tag: noindex\n\n/samples/a.kml\n  ! X-Robots-Tag\n"
        self.assertEqual(check_site.samples_noindex_errors(text), ["_headers: /samples/a.kml removes X-Robots-Tag"])


if __name__ == "__main__":
    unittest.main()
