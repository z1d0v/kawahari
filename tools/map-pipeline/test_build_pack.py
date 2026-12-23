import unittest
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_pack


class BuildPackSearchExtractionTest(unittest.TestCase):
    def test_extracts_fuel_way_with_address_and_preserves_prefix(self):
        rec = build_pack.extract_place_record(
            build_pack.WAY_ID_OFFSET + 42,
            {
                "amenity": "fuel",
                "brand": "Shell",
                "addr:street": "Bahnhofstrasse",
                "addr:housenumber": "10",
                "addr:city": "Zurich",
            },
            47.37,
            8.54,
        )
        self.assertIsNotNone(rec)
        row_id, name, subtitle, lat, lon, imp = rec
        self.assertEqual(row_id, build_pack.WAY_ID_OFFSET + 42)
        self.assertEqual(name, "Shell Fuel")
        self.assertTrue(subtitle.startswith("fuel"))
        self.assertIn("Bahnhofstrasse 10", subtitle)
        self.assertEqual(imp, 45)

    def test_extracts_charging_station_craft_and_office(self):
        ev = build_pack.extract_place_record(
            1,
            {"amenity": "charging_station", "operator": "Ionity", "addr:street": "Route Alpine"},
            46.5,
            7.5,
        )
        self.assertEqual(ev[1], "Ionity Charging")
        self.assertTrue(ev[2].startswith("charging_station"))
        self.assertIn("Route Alpine", ev[2])

        craft = build_pack.extract_place_record(
            2,
            {"craft": "motorcycle_repair", "name": "Apex Moto", "addr:street": "Industriestrasse", "addr:housenumber": "4"},
            46.5,
            7.5,
        )
        self.assertEqual(craft[1], "Apex Moto")
        self.assertEqual(craft[2], "craft · motorcycle_repair · Industriestrasse 4")

        office = build_pack.extract_place_record(
            3,
            {"office": "architect", "name": "Studio Nord", "addr:street": "Seestrasse", "addr:housenumber": "88"},
            46.5,
            7.5,
        )
        self.assertEqual(office[1], "Studio Nord")
        self.assertEqual(office[2], "office · architect · Seestrasse 88")

    def test_extracts_pure_street_address_on_building_way(self):
        addr = build_pack.extract_place_record(
            build_pack.WAY_ID_OFFSET + 99,
            {"building": "yes", "addr:street": "Hauptstrasse", "addr:housenumber": "27B", "addr:city": "Bern"},
            46.94,
            7.44,
        )
        self.assertIsNotNone(addr)
        self.assertEqual(addr[1], "Hauptstrasse 27B")
        self.assertEqual(addr[2], "address · Bern")

    def test_way_centroid_ignores_duplicate_closing_vertex(self):
        square = [(0.0, 0.0), (0.0, 2.0), (2.0, 2.0), (2.0, 0.0), (0.0, 0.0)]
        c = build_pack.compute_way_centroid(square)
        self.assertAlmostEqual(c[0], 1.0)
        self.assertAlmostEqual(c[1], 1.0)

    def test_enforcement_bearing_resolves_from_way_or_node(self):
        # Approach from South -> device North -> bearing ~0 deg
        brg_from_only = build_pack.resolve_enforcement_bearing((47.000, 8.000), (47.001, 8.000), None)
        self.assertIsNotNone(brg_from_only)
        self.assertTrue(brg_from_only < 1.0 or brg_from_only > 359.0)

        # Device -> to East -> bearing ~90 deg
        brg_to_only = build_pack.resolve_enforcement_bearing(None, (47.000, 8.000), (47.000, 8.002))
        self.assertIsNotNone(brg_to_only)
        self.assertAlmostEqual(brg_to_only, 90.0, delta=1.0)


if __name__ == "__main__":
    unittest.main()
