"""Built pages must not expose addresses that Cloudflare rewrites into /cdn-cgi/l/email-protection."""
import unittest

from check_site import email_protection_errors


class EmailProtectionTests(unittest.TestCase):
    def test_wrapped_mailto_passes(self):
        html = '<p>Email <!--email_off--><a href="mailto:a@example.com">a@example.com</a><!--/email_off-->.</p>'
        self.assertEqual(email_protection_errors(html), [])

    def test_json_ld_address_passes(self):
        html = '<script type="application/ld+json">{"email": "a@example.com"}</script>'
        self.assertEqual(email_protection_errors(html), [])

    def test_cloudflare_rewritten_link_fails(self):
        html = '<a href="/cdn-cgi/l/email-protection#87e4"><span class="__cf_email__">[email protected]</span></a>'
        self.assertIn("contains a Cloudflare cdn-cgi/l/email-protection link", email_protection_errors(html))

    def test_unwrapped_mailto_fails(self):
        self.assertRegex(email_protection_errors('<a href="mailto:a@example.com">Support</a>')[0],
                         "outside <!--email_off-->")

    def test_unwrapped_plain_address_fails(self):
        self.assertRegex(email_protection_errors('<p>Write to a@example.com</p>')[0], "outside <!--email_off-->")


if __name__ == "__main__":
    unittest.main()
