import unittest

from cost import Day, estimate, options


class PricingTest(unittest.TestCase):
    def test_components(self):
        d = Day(retry=0, usd_pln=1, fixed_pln=0)
        a = estimate(d)
        self.assertEqual(a["mic_min"], 300)
        self.assertEqual(a["reply_min"], 500)
        self.assertEqual(a["reads"], 60)
        v = a["variants"]
        self.assertAlmostEqual(v["B"]["api_pln"],(2260*2+244*10)*3000/1e6)
        self.assertAlmostEqual(v["P"]["voice_pln"], .22*5+.04*450)
        self.assertAlmostEqual(v["M"]["voice_pln"],.05*900)
        self.assertAlmostEqual(v["RT"]["voice_pln"],.0192*300+.0768*500)
        self.assertAlmostEqual(v["RT-mini"]["voice_pln"],.006*300+.024*500)

    def test_fixed_cost_tax_and_additional_charges(self):
        d = Day(usd_pln=1, standby_min=30, extra_live_min=20, vat=23, tool_usd=.01)
        v = estimate(d)["variants"]["M"]
        self.assertAlmostEqual(v["total_pln"],(20+v["api_pln"])*1.23)
        self.assertAlmostEqual(v["tools_pln"],12.6)
        self.assertAlmostEqual(v["voice_pln"],.05*(945+600)+.02*900)

    def test_negative_invalid(self):
        with self.assertRaises(ValueError):
            estimate(Day(retry=-.2))
        with self.assertRaises(ValueError):
            estimate(Day(context=300000))

    def test_fractional_options_webrtc_and_billing_bucket(self):
        opts = options("--tool-usd 0.01 --fixed-pln 24.75 --mic-sec 0.5 --vat 7.5".split())
        self.assertEqual(opts,Day(tool_usd=.01,fixed_pln=24.75,mic_sec=.5,vat=7.5))
        d = Day(context=700,output=100,tools=.1,mic_sec=3,reply_sec=5,wait_sec=1,separate_webrtc=1)
        self.assertEqual(276.74, round(estimate(d)["variants"]["M"]["total_pln"],2))
        self.assertGreater(estimate(Day(replay_audio_in=500))["variants"]["RT"]["voice_pln"],
                           estimate(Day())["variants"]["RT"]["voice_pln"])
