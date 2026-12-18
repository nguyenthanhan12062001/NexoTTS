package com.nexo.tts.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptAndSubtitleModelsTest {

  @Test
  fun speechPauseParser_parsesVietnameseAndEnglishTags() {
    val input = "Xin chào [nghỉ 0.5s] các bạn [pause 1200ms] hôm nay [break 2s] nhé."
    val segments = SpeechPauseParser.parse(input)
    assertEquals(4, segments.size)
    assertEquals("Xin chào", segments[0].text)
    assertEquals(500, segments[0].pauseAfterMs)
    assertEquals("các bạn", segments[1].text)
    assertEquals(1200, segments[1].pauseAfterMs)
    assertEquals("hôm nay", segments[2].text)
    assertEquals(2000, segments[2].pauseAfterMs)
    assertEquals("nhé.", segments[3].text)
    assertEquals(0, segments[3].pauseAfterMs)
  }

  @Test
  fun speechPauseParser_handlesPlainTextWithoutTags() {
    val segments = SpeechPauseParser.parse("Đoạn văn không có thẻ nghỉ.")
    assertEquals(1, segments.size)
    assertEquals("Đoạn văn không có thẻ nghỉ.", segments[0].text)
    assertEquals(0, segments[0].pauseAfterMs)
  }

  @Test
  fun srtFormatter_formatsTimestampsAndIndicesCorrectly() {
    val cues = listOf(
      SubtitleCue(index = 1, startMs = 0L, endMs = 1520L, text = "Xin chào."),
      SubtitleCue(index = 2, startMs = 2000L, endMs = 65_430L, text = "Chào mừng đến NexoTTS."),
    )
    val srt = SrtFormatter.format(cues)
    assertTrue(srt.contains("1\n00:00:00,000 --> 00:00:01,520\nXin chào."))
    assertTrue(srt.contains("2\n00:00:02,000 --> 00:01:05,430\nChào mừng đến NexoTTS."))
  }

  @Test
  fun dialogueScriptParser_parsesBracketAndPlainSpeakerLines() {
    val script = """
      [MC Minh Quân]: Xin chào quý vị!
      [Khách mời]: Rất vui được tham gia.
      Tiếp nối câu trước của khách mời.
      Người dẫn: Cảm ơn bạn rất nhiều.
    """.trimIndent()
    val lines = DialogueScriptParser.parse(script)
    assertEquals(4, lines.size)
    assertEquals("MC Minh Quân", lines[0].speakerLabel)
    assertEquals("Xin chào quý vị!", lines[0].text)
    assertEquals("Khách mời", lines[1].speakerLabel)
    assertEquals("Khách mời", lines[2].speakerLabel)
    assertEquals("Tiếp nối câu trước của khách mời.", lines[2].text)
    assertEquals("Người dẫn", lines[3].speakerLabel)
    assertEquals("Cảm ơn bạn rất nhiều.", lines[3].text)
  }

  @Test
  fun pronunciationDictionaryCodec_roundTripsJsonAndParsesCsv() {
    val rules = listOf(
      PronunciationRule(id = "r1", source = "NexoTTS", replacement = "Néc xô Ti Ti Ét", matchWholeWord = true, caseSensitive = false),
      PronunciationRule(id = "r2", source = "AI", replacement = "Ây Ai", matchWholeWord = true, caseSensitive = true),
    )
    val json = PronunciationDictionaryCodec.exportJson(rules)
    val importedJson = PronunciationDictionaryCodec.importRules(json)
    assertEquals(2, importedJson.size)
    assertEquals("NexoTTS", importedJson[0].source)
    assertEquals("Ây Ai", importedJson[1].replacement)
    assertTrue(importedJson[1].caseSensitive)

    val csv = """
      source,replacement,matchWholeWord,caseSensitive
      "API","Ây Pi Ai",true,true
      "GPU","Gi Pi U",false,false
    """.trimIndent()
    val importedCsv = PronunciationDictionaryCodec.importRules(csv)
    assertEquals(2, importedCsv.size)
    assertEquals("API", importedCsv[0].source)
    assertEquals("Ây Pi Ai", importedCsv[0].replacement)
    assertTrue(importedCsv[0].matchWholeWord)
    assertTrue(importedCsv[0].caseSensitive)
    assertEquals("GPU", importedCsv[1].source)
    assertEquals(false, importedCsv[1].matchWholeWord)
  }
}
