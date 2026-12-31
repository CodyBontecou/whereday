import unittest
from generate_localized_resources import load_pack, generate, signature, validate, merge_defaults, split_generated, selected_entries


class LocalizedResourcesTest(unittest.TestCase):
    def test_reordered_numbered_arguments_preserve_identity(self):
        validate("%1$d points on %2$s", "%2$s: %1$d puntos")

    def test_wrong_type_missing_argument_and_swift_formats_fail(self):
        for target in ["%1$s puntos", "%1$d puntos", "%@ puntos"]:
            with self.assertRaises(ValueError):
                validate("%1$d points on %2$s", target)
        with self.assertRaises(ValueError):
            signature("%lld points")

    def test_plural_categories_are_explicit_and_each_format_is_checked(self):
        source = {"one": "%d point", "other": "%d points"}
        validate(source, {"one": "%d punto", "other": "%d puntos"})
        for target in [{"other": "%d puntos"}, {"one": "%d punto", "other": "%s puntos"}]:
            with self.assertRaises(ValueError):
                validate(source, target)

    def test_missing_keys_and_unreviewed_catalog_entries_fail(self):
        pack = {"locale": "es", "catalog": {"map": "Map"}, "translations": {}}
        catalog = {"strings": {"Map": {"localizations": {"es": {"stringUnit": {"state": "needs_review", "value": "Mapa"}}}}}}
        with self.assertRaises(ValueError):
            generate({"map": "Map"}, pack, catalog)
        with self.assertRaises(ValueError):
            generate({"map": "Map", "new": "New"}, pack, catalog)

    def test_other_languages_in_the_catalog_do_not_make_a_pack_stale(self):
        pack = {"locale": "pt-rBR", "catalogLocale": "pt-BR", "catalog": {"map": "Map"}, "translations": {}}
        unit = lambda value: {"stringUnit": {"state": "translated", "value": value}}
        entry = lambda **more: {"strings": {"Map": {"localizations": {"pt-BR": unit("Mapa"), **more}}}}
        before = selected_entries(pack, entry())
        self.assertEqual(before, selected_entries(pack, entry(da=unit("Kort"))))
        self.assertNotEqual(before, selected_entries(pack, entry(en=unit("Chart"))))
        self.assertNotEqual(before, selected_entries(pack, {"strings": {"Map": {"localizations": {"pt-BR": unit("Plano")}}}}))

    def test_duplicate_pack_keys_fail(self):
        self.assertEqual(load_pack('{"locale": "es", "translations": {"a": "A"}}')["locale"], "es")
        for text in ['{"locale": "es", "catalogLocale": "es", "catalogLocale": "es"}', '{"translations": {"a": "A", "a": "B"}}']:
            with self.assertRaises(ValueError):
                load_pack(text)

    def test_xml_and_android_quotes_are_escaped(self):
        text = generate({"label": "Label"}, {"locale": "es", "catalog": {}, "translations": {"label": 'A & B "quote" it\'s'}}, {})
        self.assertIn("A &amp; B", text)
        self.assertIn('\\"quote\\"', text)
        self.assertIn("it\\'s", text)

    def test_module_outputs_preserve_ownership_and_plural_formats(self):
        modules = {"app": {"screen": "Screen"}, "platform": {"count": {"one": "%s point", "other": "%s points"}}}
        source = merge_defaults(modules)
        text = generate(source, {"locale": "es", "catalog": {}, "translations": {"screen": "Pantalla", "count": {"one": "%s punto", "other": "%s puntos"}}}, {})
        outputs = split_generated(text, modules)
        self.assertIn('name="screen"', outputs["app"])
        self.assertNotIn('name="count"', outputs["app"])
        self.assertIn('name="count"', outputs["platform"])
        self.assertNotIn('name="screen"', outputs["platform"])
        self.assertIn('%s puntos', outputs["platform"])

    def test_locale_plural_categories_are_exact_and_carry_the_count(self):
        source = {"one": "%d day", "other": "%d days"}
        validate(source, {"one": "%d день", "few": "%d дня", "many": "%d дней", "other": "%d дня"}, "ru")
        validate(source, {"other": "%d日"}, "ja")
        for locale, target in [
            ("ru", {"one": "%d день", "other": "%d дня"}),
            ("ja", {"one": "%d日", "other": "%d日"}),
            ("ru", {"one": "день", "few": "%d дня", "many": "%d дней", "other": "%d дня"}),
            ("ar", {"one": "%d يوم", "other": "%d يوم"}),
        ]:
            with self.assertRaises(ValueError):
                validate(source, target, locale)

    def test_catalog_locale_maps_android_qualifier_to_catalog_language(self):
        pack = {"locale": "pt-rBR", "catalogLocale": "pt-BR", "catalog": {"map": "Map"}, "translations": {}}
        catalog = {"strings": {"Map": {"localizations": {"pt-BR": {"stringUnit": {"state": "translated", "value": "Mapa"}}}}}}
        self.assertIn(">Mapa<", generate({"map": "Map"}, pack, catalog))

    def test_duplicate_and_unowned_resources_fail(self):
        with self.assertRaises(ValueError):
            merge_defaults({"app": {"duplicate": "A"}, "platform": {"duplicate": "B"}})
        with self.assertRaises(ValueError):
            split_generated('<resources><string name="missing">Text</string></resources>', {"app": {"known": "Known"}})


if __name__ == "__main__":
    unittest.main()
