package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.LexEntry
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 爬虫词库种子条目（rime/jin_lexicon.simp.dict.yaml → tools/import_crawler_lexicon.py
 * 转入 assets/boost.tsv 的三条）：桂枝汤是新增词，长恨歌/阿胶是正确读音加权。
 * 这里用内存词库只验引擎侧可达性；assets 里三行由候选审计门禁与导入脚本测试覆盖。
 */
class CrawlerLexiconTest {

    private val lexicon = Lexicon.of(
        listOf(
            LexEntry("guizhitang", "桂枝汤", 6000),
            LexEntry("changhenge", "长恨歌", 9000),
            LexEntry("ejiao", "阿胶", 6000)
        ),
        setOf("gui", "zhi", "tang", "chang", "hen", "ge", "e", "jiao")
    )
    private val engine = PinyinEngine(lexicon)

    @Test
    fun guiZhiTangReachable() {
        assertEquals("桂枝汤", engine.candidates("guizhitang")[0].word)
    }

    @Test
    fun changHenGeReachable() {
        assertEquals("长恨歌", engine.candidates("changhenge")[0].word)
    }

    @Test
    fun eJiaoReachable() {
        assertEquals("阿胶", engine.candidates("ejiao")[0].word)
    }

    @Test
    fun guiZhiTangOnT9() {
        // guizhitang = 484 944 8264
        assertTrue(engine.t9Candidates("4849448264").any { it.word == "桂枝汤" })
    }
}
