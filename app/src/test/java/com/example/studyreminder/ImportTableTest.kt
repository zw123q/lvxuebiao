package com.example.studyreminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ImportTableTest {

    @Test fun csvReaderSupportsQuotesCommasNewlinesAndBom() {
        val text = "\uFEFF星期,任务\r\n周一,\"英语, 单词\"\r\n周二,\"他说\"\"好\"\"\"\r\n周三,\"第一行\n第二行\""
        val rows = CsvReader.parse(text)
        assertEquals(4, rows.size)
        assertEquals(listOf("星期", "任务"), rows[0])
        assertEquals("英语, 单词", rows[1][1])
        assertEquals("他说\"好\"", rows[2][1])
        assertEquals("第一行\n第二行", rows[3][1])
        assertEquals(2, rows[0].size)
    }

    @Test fun startEndColumnsBecomeTheSameParsedPlan() {
        val rows = listOf(
            listOf("星期", "开始时间", "结束时间", "任务", "完成标准"),
            listOf("周一至周六", "08:00", "08:40", "英语单词", "背 50 个"),
            listOf("每天", "22:30", "", "睡觉提醒", "")
        )
        val converted = TablePlanConverter.convert(rows, "我的计划.csv")
        assertNull(converted.error)
        assertEquals("我的计划", converted.planTitle)
        val plan = PlanTextParser.parse(converted.text)
        assertEquals(2, plan.tasks.size)
        val english = plan.tasks.first { it.title == "英语单词" }
        assertEquals(DefaultSchedule.WEEKDAYS, english.repeatDays)
        assertEquals(480, english.startMinute)
        assertEquals(520, english.endMinute)
        assertEquals("背 50 个", english.completionStandard)
        val sleep = plan.tasks.first { it.title == "睡觉提醒" }
        assertEquals(DefaultSchedule.EVERY_DAY, sleep.repeatDays)
        assertNull(sleep.endMinute)
        assertTrue(plan.issues.isEmpty())
    }

    @Test fun combinedTimeColumnAndExcelFractionsAreSupported() {
        val rows = listOf(
            listOf("星期", "时间", "任务"),
            listOf("每天", "19:00-20:00", "晚自习")
        )
        val combined = TablePlanConverter.convert(rows, "晚自习.csv")
        assertNull(combined.error)
        val plan = PlanTextParser.parse(combined.text)
        assertEquals(19 * 60, plan.tasks.single().startMinute)
        assertEquals(20 * 60, plan.tasks.single().endMinute)

        val numeric = listOf(
            listOf("开始时间", "结束时间", "任务"),
            listOf("0.333333", "0.361111", "数学")
        )
        val converted = TablePlanConverter.convert(numeric, "excel.xlsx")
        assertNull(converted.error)
        val numericPlan = PlanTextParser.parse(converted.text)
        assertEquals(480, numericPlan.tasks.single().startMinute)
        assertEquals(520, numericPlan.tasks.single().endMinute)
    }

    @Test fun missingHeadersProduceAnErrorInsteadOfBadTasks() {
        val rows = listOf(listOf("foo", "bar"), listOf("08:00-08:40", "英语"))
        val converted = TablePlanConverter.convert(rows, "bad.csv")
        assertNotNull(converted.error)
        assertTrue(converted.error!!.contains("表头"))
    }

    @Test fun xlsxReaderReadsSharedStringsInlineStringsAndBlankCells() {
        val shared = """
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <si><t>星期</t></si><si><t>时间</t></si><si><t>任务</t></si>
              <si><t>周一</t></si><si><t>阅读</t></si><si><t>08:00-09:00</t></si>
            </sst>
        """.trimIndent()
        val sheet = """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c>
                </row>
                <row r="2">
                  <c r="A2" t="s"><v>3</v></c><c r="B2" t="s"><v>5</v></c><c r="C2" t="inlineStr"><is><t>阅读</t></is></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()
        val zip = ByteArrayOutputStream()
        ZipOutputStream(zip).use { out ->
            out.putNextEntry(ZipEntry("xl/sharedStrings.xml")); out.write(shared.toByteArray()); out.closeEntry()
            out.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml")); out.write(sheet.toByteArray()); out.closeEntry()
        }
        val rows = XlsxReader.read(ByteArrayInputStream(zip.toByteArray()))
        assertEquals(listOf("星期", "时间", "任务"), rows[0])
        assertEquals(listOf("周一", "08:00-09:00", "阅读"), rows[1])

        val converted = TablePlanConverter.convert(rows, "阅读计划.xlsx")
        assertNull(converted.error)
        val plan = PlanTextParser.parse(converted.text)
        assertEquals("阅读计划", plan.planTitle)
        assertEquals("阅读", plan.tasks.single().title)
        assertEquals(setOf(1), plan.tasks.single().repeatDays)
    }

    @Test fun xlsxWithoutCellReferencesUsesConsecutiveColumns() {
        val shared = """
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <si><t>星期</t></si><si><t>时间</t></si><si><t>任务</t></si>
              <si><t>周一</t></si><si><t>08:00-09:00</t></si><si><t>阅读</t></si>
            </sst>
        """.trimIndent()
        // Some generators omit the optional r="A1" attributes; cells should
        // still land in columns A, B, C in order instead of all overwriting A.
        val sheet = """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c t="s"><v>0</v></c><c t="s"><v>1</v></c><c t="s"><v>2</v></c>
                </row>
                <row r="2">
                  <c t="s"><v>3</v></c><c t="s"><v>4</v></c><c t="s"><v>5</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()
        val zip = ByteArrayOutputStream()
        ZipOutputStream(zip).use { out ->
            out.putNextEntry(ZipEntry("xl/sharedStrings.xml")); out.write(shared.toByteArray()); out.closeEntry()
            out.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml")); out.write(sheet.toByteArray()); out.closeEntry()
        }
        val rows = XlsxReader.read(ByteArrayInputStream(zip.toByteArray()))
        assertEquals(listOf("星期", "时间", "任务"), rows[0])
        assertEquals(listOf("周一", "08:00-09:00", "阅读"), rows[1])
        val converted = TablePlanConverter.convert(rows, "无引用.xlsx")
        assertNull(converted.error)
        val plan = PlanTextParser.parse(converted.text)
        assertEquals("阅读", plan.tasks.single().title)
    }
}
