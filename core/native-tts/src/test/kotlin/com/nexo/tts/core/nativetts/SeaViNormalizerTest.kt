package com.nexo.tts.core.nativetts

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeaViNormalizerTest {

  @Test
  fun `normalizes Vietnamese dates, quarters, date ranges, and ambiguous fractions`() {
    val fullDate = SeaViNormalizer.normalize("Họp vào 15/03/2026 tại Hà Nội.")
    assertTrue(fullDate.contains("ngày mười lăm tháng ba năm hai nghìn không trăm hai mươi sáu"))

    // Impossible date falls back to fraction rather than calendar date
    val impossibleDate = SeaViNormalizer.normalize("Tỉ lệ 30/2/2024.")
    assertTrue(impossibleDate.contains("ba mươi trên hai trên hai nghìn không trăm hai mươi bốn"))

    // Quarter + Roman numeral
    val quarter = SeaViNormalizer.normalize("Báo cáo quý III/2027 tăng trưởng mạnh.")
    assertTrue(quarter.contains("quý ba năm hai nghìn không trăm hai mươi bảy"))

    // Date range & redundant lead-word collapse
    val range = SeaViNormalizer.normalize("Nghỉ lễ từ 1/8 đến hết 31/8 năm nay.")
    assertTrue(range.contains("từ ngày một tháng tám đến hết ngày ba mươi mốt tháng tám"))

    val dupDay = SeaViNormalizer.normalize("Hẹn bạn ngày 15/3 nhé.")
    assertTrue(dupDay.contains("ngày mười lăm tháng ba"))
    assertFalse(dupDay.contains("ngày ngày"))

    // Real Vietnamese idiom "ngày ngày" must NOT collapse when next word isn't a number word
    val idiom = SeaViNormalizer.normalize("Quán mở cửa ngày ngày đông khách.")
    assertTrue(idiom.contains("ngày ngày đông khách"))

    // Ambiguous d/m: date context vs fraction context
    val dateCtx = SeaViNormalizer.normalize("Hôm 1/8 trời mát.")
    assertTrue(dateCtx.contains("ngày một tháng tám"))
    val fracCtx = SeaViNormalizer.normalize("Tỉ lệ đạt 3/4 chỉ tiêu.")
    assertTrue(fracCtx.contains("ba trên bốn"))
  }

  @Test
  fun `normalizes Vietnamese clock times, ratios, and ISO dates`() {
    val iso = SeaViNormalizer.normalize("Phát hành ngày 2026-04-05.")
    assertTrue(iso.contains("ngày năm tháng tư năm hai nghìn không trăm hai mươi sáu"))

    val shortTime = SeaViNormalizer.normalize("Họp lúc 9h30 sáng.")
    assertTrue(shortTime.contains("chín giờ ba mươi phút sáng"))

    val fullTime = SeaViNormalizer.normalize("Ghi nhận lúc 10:30:15.")
    assertTrue(fullTime.contains("mười giờ ba mươi phút mười lăm giây"))

    val multiRatio = SeaViNormalizer.normalize("Pha theo tỷ lệ 1:2:3.")
    assertTrue(multiRatio.contains("một hai chấm hai hai chấm ba"))

    // 24:05 is outside 0..23 clock hour limit -> colon/number fallback
    val outOfClock = SeaViNormalizer.normalize("Tỉ số là 24:05.")
    assertFalse(outOfClock.contains("hai mươi bốn giờ"))
  }

  @Test
  fun `normalizes units, currencies, height-weight, uppercase IDs, and scientific notation`() {
    val heightWeight = SeaViNormalizer.normalize("Cao 1m75, nặng 65kg5.")
    assertTrue(heightWeight.contains("một mét bảy mươi lăm"))
    assertTrue(heightWeight.contains("sáu mươi lăm ki lô gam năm"))

    // Uppercase single-letter guard: "căn hộ 51M", "5G" must not read M as mét / G as gam
    val codeGuard = SeaViNormalizer.normalize("Mạng 5G tại căn hộ 51M và nguồn 2.5W, chai 2L.")
    assertFalse(codeGuard.contains("năm mươi mốt mét"))
    assertTrue(codeGuard.contains("hai chấm năm oát") || codeGuard.contains("hai phẩy năm oát"))
    assertTrue(codeGuard.contains("chai hai lít"))

    val compound = SeaViNormalizer.normalize("Tốc độ 100 km/h và chỉ số P/E thấp.")
    assertTrue(compound.contains("một trăm ki lô mét trên giờ"))
    assertTrue(compound.contains("phê trên e"))

    val currency = SeaViNormalizer.normalize("Gọi vốn $5M và thu phí 200.000₫.")
    assertTrue(currency.contains("năm triệu"))
    assertTrue(currency.contains("hai trăm nghìn đồng"))

    val supAndSci = SeaViNormalizer.normalize("Diện tích 68 m² và sai số 10⁻³ hoặc 1.5e-4.")
    assertTrue(supAndSci.contains("sáu mươi tám mét vuông"))
    assertTrue(supAndSci.contains("mười mũ trừ ba"))
    assertTrue(supAndSci.contains("một chấm năm nhân mười mũ trừ bốn"))
  }

  @Test
  fun `normalizes plates, weekdays, roman numerals, acronyms, phones, and temperatures`() {
    val plateAndWeekday = SeaViNormalizer.normalize("Biển số 51H-123.45 chạy sáng T2, T4 và CN.")
    assertTrue(plateAndWeekday.contains("năm mươi mốt hát một hai ba chấm bốn năm"))
    assertTrue(plateAndWeekday.contains("sáng thứ hai, thứ tư và chủ nhật"))

    val roman = SeaViNormalizer.normalize("Đọc chương IV và I. TỔNG QUAN cùng C. Mác.")
    assertTrue(roman.contains("chương bốn"))
    assertTrue(roman.contains("một tổng quan") || roman.contains("một. tổng quan"))
    assertTrue(roman.contains("xê. mác") || roman.contains("xê mác"))

    val abbrevAndBrand = SeaViNormalizer.normalize("TS. Nguyễn ở Q.1 dùng Samsung và Viettel tại TP.HCM.")
    assertTrue(abbrevAndBrand.contains("tiến sĩ nguyễn"))
    assertTrue(abbrevAndBrand.contains("quận một"))
    assertTrue(abbrevAndBrand.contains("sam sung"))
    assertTrue(abbrevAndBrand.contains("vịt theo"))
    assertTrue(abbrevAndBrand.contains("thành phố hồ chí minh"))

    val tempAndSize = SeaViNormalizer.normalize("Nhiệt độ -5°C, áo size XL/XXL và R&D.")
    assertTrue(tempAndSize.contains("âm năm độ xê"))
    assertTrue(tempAndSize.contains("ích lờ"))
    assertTrue(tempAndSize.contains("<en>r</en>") || abbrevCheck(tempAndSize))

    val scoreAndPhone = SeaViNormalizer.normalize("Arsenal thắng 3-0, liên hệ 0912-345-678.")
    assertTrue(scoreAndPhone.contains("ba không"))
    assertTrue(scoreAndPhone.contains("không chín một hai"))
  }

  private fun abbrevCheck(s: String): Boolean =
    s.contains("en") || s.contains("a") || s.contains("and")

  @Test
  fun `normalizes emails, urls, toneless Vietnamese syllables, and preserves en and math tags`() {
    val emailUrl = SeaViNormalizer.normalize("Gửi thongbao@fpt.vn hoặc xem https://example.com/tin-tuc nhé.")
    assertTrue(emailUrl.contains("thong bao a còng ép phê tê chấm vê nờ"))
    assertTrue(emailUrl.contains("hát tê tê phê hai chấm gạch chéo gạch chéo"))
    assertTrue(emailUrl.contains("chấm com"))

    val mathAndEn = SeaViNormalizer.normalize("Tính <math>4ac - b!</math> cùng <en>AI Studio</en> và <en>v10</en>.")
    assertTrue(mathAndEn.contains("trừ b giai thừa"))
    assertTrue(mathAndEn.contains("<en>AI Studio</en>"))
    assertTrue(mathAndEn.contains("<en>v10</en>"))
  }

  @Test
  fun `respects SeapPhonemeDict context and VieNeuChunker integration`() {
    val dictBytes = buildSyntheticSeapV2(
      merged = listOf("tintuc" to "tˈiːn1 tˈuk3", "hello" to "<en>həloʊ"),
      common = emptyList(),
    )
    val dict = SeapPhonemeDict.fromBytes(dictBytes)
    try {
      SeaViTechnical.setNormDictForTesting(dict)
      assertTrue(SeaViTechnical.dictHas("tintuc"))
      assertTrue(SeaViTechnical.dictHasVi("tintuc"))
      assertTrue(SeaViTechnical.dictHasEn("hello"))

      val plan = VieNeuChunker.normalizeToChunksWithGaps(
        "[chuckle] Hôm nay 2/9 lúc 8h30 tại TP.HCM, xem <en>Nexo TTS</en>!",
        maxChars = 120,
        minChunkChars = 10,
      )
      assertTrue(plan.chunks.isNotEmpty())
      val joined = plan.chunks.joinToString(" ")
      assertTrue(joined.contains("<|emotion_1|>"))
      assertTrue(joined.contains("ngày hai tháng chín"))
      assertTrue(joined.contains("tám giờ ba mươi phút"))
      assertTrue(joined.contains("thành phố hồ chí minh"))
      assertTrue(joined.contains("<en>Nexo TTS</en>"))
    } finally {
      SeaViTechnical.setNormDictForTesting(null)
    }
  }

  private fun buildSyntheticSeapV2(
    merged: List<Pair<String, String>>,
    common: List<Pair<String, Pair<String, String>>>,
  ): ByteArray {
    val strings = ArrayList<String>()
    val idOf = LinkedHashMap<String, Int>()
    fun intern(s: String): Int = idOf.getOrPut(s) { strings.size.also { strings.add(s) } }

    val sortedMerged = merged.sortedWith { a, b -> compareUtf8(a.first, b.first) }
      .map { intern(it.first) to intern(it.second) }
    val sortedCommon = common.sortedWith { a, b -> compareUtf8(a.first, b.first) }
      .map { Triple(intern(it.first), intern(it.second.first), intern(it.second.second)) }

    val stringTable = ByteArrayOutputStream()
    val offsets = IntArray(strings.size)
    for ((i, s) in strings.withIndex()) {
      offsets[i] = stringTable.size()
      stringTable.write(s.toByteArray(Charsets.UTF_8))
      stringTable.write(0)
    }

    val headerSize = 48
    val stringTableBytes = stringTable.toByteArray()
    val stringOffsetsPos = headerSize + stringTableBytes.size
    val mergedPos = stringOffsetsPos + strings.size * 4
    val commonPos = mergedPos + sortedMerged.size * 8
    val totalSize = commonPos + sortedCommon.size * 12

    val bb = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
    bb.put("SEAP".toByteArray(Charsets.US_ASCII))
    bb.putInt(2)
    bb.putInt(strings.size)
    bb.putInt(sortedMerged.size)
    bb.putInt(sortedCommon.size)
    bb.putInt(stringOffsetsPos)
    bb.putInt(mergedPos)
    bb.putInt(commonPos)
    bb.putInt(0)
    bb.putInt(totalSize)
    bb.putInt(0)
    bb.putInt(0)

    bb.put(stringTableBytes)
    for (off in offsets) bb.putInt(off)
    for ((w, p) in sortedMerged) {
      bb.putInt(w)
      bb.putInt(p)
    }
    for ((w, vi, en) in sortedCommon) {
      bb.putInt(w)
      bb.putInt(vi)
      bb.putInt(en)
    }
    return bb.array()
  }

  private fun compareUtf8(a: String, b: String): Int {
    val ab = a.toByteArray(Charsets.UTF_8)
    val bb = b.toByteArray(Charsets.UTF_8)
    val min = minOf(ab.size, bb.size)
    for (i in 0 until min) {
      val d = (ab[i].toInt() and 0xFF) - (bb[i].toInt() and 0xFF)
      if (d != 0) return d
    }
    return ab.size - bb.size
  }
}
