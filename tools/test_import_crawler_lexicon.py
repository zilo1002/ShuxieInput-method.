"""tools/import_crawler_lexicon.py 的单元测试（标准库 unittest，无第三方依赖）。"""
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import import_crawler_lexicon as m  # noqa: E402


class ConvertTest(unittest.TestCase):
    def setUp(self):
        self.syllables = {"gui", "zhi", "tang", "chang", "hen", "ge", "e", "jiao", "lv", "nu"}

    def test_rime_line_parsing_and_conversion(self):
        rows = m.parse_rime_yaml(
            "# comment\n---\nname: jin_lexicon.simp\n...\n"
            "桂枝汤\tgui zhi tang\t6000\n"
            "长恨歌\tchang hen ge\t9000\n"
            "坏行没有制表符\n"
        )
        self.assertEqual(rows, [("桂枝汤", "gui zhi tang", 6000), ("长恨歌", "chang hen ge", 9000)])
        appends, updates, stats = m.convert(rows, self.syllables, {}, {})
        self.assertEqual({(p, w) for p, w, _ in appends},
                         {("guizh itang".replace(" ", ""), "桂枝汤"), ("changhenge", "长恨歌")})
        self.assertEqual(updates, [])
        self.assertEqual(stats["input"], 2)

    def test_umlaut_maps_to_v_and_mismatch_skipped(self):
        rows = [("绿化", "lü hua", 5000), ("错词", "cuo", 5000), ("阿胶", "e jiao", 6000)]
        appends, _, stats = m.convert(rows, self.syllables | {"hua", "cuo"}, {("ejiao", "阿胶"): 52}, {})
        # 绿化新词用 lv...（hua 在集合里）；错词音节数 1 != 2 跳过；阿胶词频高于已有 52 故追加 boost
        self.assertIn(("lvhua", "绿化", 5000), appends)
        self.assertIn(("ejiao", "阿胶", 6000), appends)
        self.assertEqual(stats["syllable_mismatch"], 1)

    def test_duplicate_not_better_skipped_and_boost_updated(self):
        rows = [("长恨歌", "chang hen ge", 10), ("桂枝汤", "gui zhi tang", 99999)]
        existing = {("changhenge", "长恨歌"): 29}
        boost = {("guizhitang", "桂枝汤"): 100}
        appends, updates, stats = m.convert(rows, self.syllables, existing, boost)
        self.assertEqual(appends, [])
        self.assertEqual(updates, [("guizhitang", "桂枝汤", 99999)])
        self.assertEqual(stats["duplicate_not_better"], 1)

    def test_apply_to_boost_appends_and_is_idempotent(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "boost.tsv"
            p.write_text("nihao\t你好\t1000\n", encoding="utf-8")
            m.apply_to_boost(p, [("guizhitang", "桂枝汤", 6000)], [], dry_run=False)
            m.apply_to_boost(p, [("guizhitang", "桂枝汤", 6000)], [], dry_run=False)
            text = p.read_text(encoding="utf-8")
            self.assertEqual(text.count("桂枝汤"), 1)
            self.assertTrue(text.endswith("\n"))


if __name__ == "__main__":
    unittest.main()
