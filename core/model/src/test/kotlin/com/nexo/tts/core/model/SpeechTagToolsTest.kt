package com.nexo.tts.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTagToolsTest {

  @Test
  fun insertTag_atCursor_addsSmartSpacesWithoutDuplicates() {
    val pauseTag = QuickTagSpec(id = "p1", insertToken = "[nghỉ 500ms]")
    val res = SpeechTagEditor.insertTag(
      text = "Xin chào bạn",
      selectionStart = 8,
      selectionEnd = 8,
      tag = pauseTag,
    )
    assertEquals("Xin chào [nghỉ 500ms] bạn", res.text)
    assertEquals(res.selectionStart, res.selectionEnd)
  }

  @Test
  fun insertTag_withSelection_singleTagInsertsAfterSelection() {
    val pauseTag = QuickTagSpec(id = "p1", insertToken = "[nghỉ 1s]")
    val text = "Chào buổi sáng bạn."
    val start = text.indexOf("sáng")
    val end = start + "sáng".length
    val res = SpeechTagEditor.insertTag(text, start, end, pauseTag)
    assertEquals("Chào buổi sáng [nghỉ 1s] bạn.", res.text)
  }

  @Test
  fun insertTag_wrappingEnTag_wrapsSelectedWord() {
    val enTag = QuickTagSpec(id = "en", insertToken = "<en>", closingToken = "</en>", isWrapping = true)
    val text = "Tôi dùng NexoTTS mỗi ngày."
    val start = text.indexOf("NexoTTS")
    val end = start + "NexoTTS".length
    val res = SpeechTagEditor.insertTag(text, start, end, enTag)
    assertEquals("Tôi dùng <en>NexoTTS</en> mỗi ngày.", res.text)
  }

  @Test
  fun insertTag_wrappingEmptySelection_placesCursorInsidePair() {
    val enTag = QuickTagSpec(id = "en", insertToken = "<en>", closingToken = "</en>", isWrapping = true)
    val res = SpeechTagEditor.insertTag("Hello ", 6, 6, enTag)
    assertEquals("Hello <en></en>", res.text)
    assertEquals("Hello <en>".length, res.selectionStart)
  }

  @Test
  fun insertTag_respectsMaxLength() {
    val pauseTag = QuickTagSpec(id = "p1", insertToken = "[nghỉ 500ms]")
    val res = SpeechTagEditor.insertTag("12345", 5, 5, pauseTag, maxLength = 10)
    assertEquals("12345", res.text)
  }

  @Test
  fun preprocessAppTags_expandsBothVietnameseAndEnglishDigitsAndSpell() {
    val viOut = SpeechTagProcessor.preprocessAppTags(
      "Số [đọc từng số]0912[/đọc từng số] và mã [đánh vần]AB[/đánh vần]",
      languageCode = "vi",
    )
    assertTrue(viOut.contains("không chín một hai"))
    assertTrue(viOut.contains("a, bê"))

    val enOut = SpeechTagProcessor.preprocessAppTags(
      "Code [digits]404[/digits] spell [spell]OK[/spell]",
      languageCode = "en",
    )
    assertTrue(enOut.contains("four, zero, four"))
    assertTrue(enOut.contains("O, K"))
  }

  @Test
  fun parseSpeechSegments_combinesPausesAndBilingualSpeedTags() {
    val segments = SpeechTagProcessor.parseSpeechSegments(
      "Đầu câu [chậm]đọc chậm rãi[/chậm] [nghỉ 0.5s] [fast]quick note[/fast]",
    )
    assertEquals(3, segments.size)
    assertEquals(1.0f, segments[0].speedMultiplier, 0.001f)
    assertEquals(SpeechTagProcessor.SLOW_SPEED_FACTOR, segments[1].speedMultiplier, 0.001f)
    assertEquals(500, segments[1].pauseAfterMs)
    assertEquals(SpeechTagProcessor.FAST_SPEED_FACTOR, segments[2].speedMultiplier, 0.001f)
  }

  @Test
  fun stripUnsupportedTagsForEngine_removesVieNeuTagsForPiper() {
    val input = "Xin chào [cười] <en>world</en> [nghỉ 500ms]"
    val piperOut = SpeechTagProcessor.stripUnsupportedTagsForEngine(input, EngineType.PIPER)
    assertFalse(piperOut.contains("[cười]"))
    assertFalse(piperOut.contains("<en>"))
    assertTrue(piperOut.contains("world"))
    assertTrue(piperOut.contains("[nghỉ 500ms]"))

    val vieneuOut = SpeechTagProcessor.stripUnsupportedTagsForEngine(input, EngineType.VIENEU_TURBO_ONNX)
    assertTrue(vieneuOut.contains("[cười]"))
    assertTrue(vieneuOut.contains("<en>world</en>"))
  }

  @Test
  fun findTagSpans_flagsUnsupportedTagsAndSkipsSpeakerPrefix() {
    val script = "[MC Quân]: Chào [cười] [nghỉ 1s] [pause abc]"
    val piperSpans = SpeechTagProcessor.findTagSpans(script, EngineType.PIPER)
    // `[MC Quân]:` must NOT be flagged
    assertFalse(piperSpans.any { script.substring(it.start, it.endExclusive) == "[MC Quân]" })
    val emotionSpan = piperSpans.first { it.kind == TagKind.EMOTION }
    assertFalse(emotionSpan.isValid) // Piper does not support emotion tags
    val pauseSpan = piperSpans.first { it.kind == TagKind.PAUSE }
    assertTrue(pauseSpan.isValid)
    val invalidSpan = piperSpans.first { it.kind == TagKind.INVALID }
    assertFalse(invalidSpan.isValid)
  }

  @Test
  fun previewSelector_prefersActiveSelectionElseFirstSentencesWithinLimit() {
    val text = "Câu thứ nhất rất ngắn. Câu thứ hai cũng ngắn. Câu thứ ba tiếp tục. Câu thứ tư rất dài để vượt giới hạn."
    val selected = StudioPreviewSelector.selectPreviewText(text, selectionStart = 0, selectionEnd = 22)
    assertEquals("Câu thứ nhất rất ngắn.", selected)

    val auto = StudioPreviewSelector.selectPreviewText(text, maxChars = 60, maxSentences = 2)
    assertTrue(auto.length <= 60)
    assertTrue(auto.startsWith("Câu thứ nhất"))
  }
}
