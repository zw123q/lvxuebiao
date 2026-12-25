package com.example.studyreminder

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.Editable
import android.util.Log
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.ArrayDeque

class ImportActivity : BaseActivity() {

    private enum class Source { BUILTIN, PASTE }

    private lateinit var repository: TaskRepository
    private lateinit var previewRowsContainer: LinearLayout
    private lateinit var scrollView: androidx.core.widget.NestedScrollView
    private lateinit var templateCard: View
    private lateinit var pastePanel: View
    private lateinit var pasteInput: EditText
    private lateinit var parsedSummary: TextView
    private lateinit var parsedPlanTitle: TextView
    private lateinit var parsedEmpty: TextView
    private lateinit var parsedIssues: TextView
    private lateinit var parsedUndoButton: TextView
    private lateinit var parsedListContainer: LinearLayout
    private lateinit var importHeadline: TextView
    private lateinit var importEyebrowBold: TextView
    private lateinit var importEyebrowRest: TextView
    private lateinit var importSubtitle: TextView
    private lateinit var importReplaceHint: TextView
    private lateinit var importButtonLabel: TextView
    private lateinit var importButtonCount: TextView
    private lateinit var importFootnote: TextView
    private lateinit var importButton: View
    private lateinit var segBuiltin: View
    private lateinit var segPaste: View
    private lateinit var segFile: View
    private lateinit var segBuiltinIcon: ImageView
    private lateinit var segPasteIcon: ImageView
    private lateinit var segFileIcon: ImageView
    private lateinit var segBuiltinText: TextView
    private lateinit var segPasteText: TextView
    private lateinit var segFileText: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var pendingParse: Runnable? = null
    private var importing = false
    private var source = Source.BUILTIN
    private var parsed: ParsedPlan? = null
    private var parsedSourceLabel = "粘贴文本"
    private val undoStack = ArrayDeque<ParsedPlan>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.light(this)
        repository = TaskRepository(this).also { it.ensureSeeded() }
        setContentView(R.layout.activity_import)
        bindViews()
        BottomNavHelper.bind(this, BottomNavHelper.TAB_IMPORT)
        renderBuiltInRows()
        setupActions()

        val restoredText = savedInstanceState?.getString(KEY_PASTE_TEXT)
        val restoredSource = savedInstanceState?.getString(KEY_SOURCE)
        val restoredLabel = savedInstanceState?.getString(KEY_LABEL)
        if (restoredText != null) {
            parsedSourceLabel = restoredLabel ?: "粘贴文本"
            pasteInput.setText(restoredText)
            pasteInput.setSelection(pasteInput.text?.length ?: 0)
        }
        if (restoredSource == Source.PASTE.name) {
            setSource(Source.PASTE, resetLabel = false)
            parsePasteNow()
        } else {
            setSource(Source.BUILTIN)
        }
    }

    private fun bindViews() {
        previewRowsContainer = findViewById(R.id.previewRowsContainer)
        scrollView = findViewById(R.id.scrollView)
        templateCard = findViewById(R.id.templateCard)
        pastePanel = findViewById(R.id.pastePanel)
        pasteInput = findViewById(R.id.pasteInput)
        parsedSummary = findViewById(R.id.parsedSummary)
        parsedPlanTitle = findViewById(R.id.parsedPlanTitle)
        parsedEmpty = findViewById(R.id.parsedEmpty)
        parsedIssues = findViewById(R.id.parsedIssues)
        parsedUndoButton = findViewById(R.id.parsedUndoButton)
        parsedListContainer = findViewById(R.id.parsedListContainer)
        importHeadline = findViewById(R.id.importHeadline)
        importEyebrowBold = findViewById(R.id.importEyebrowBold)
        importEyebrowRest = findViewById(R.id.importEyebrowRest)
        importSubtitle = findViewById(R.id.importSubtitle)
        importReplaceHint = findViewById(R.id.importReplaceHint)
        importButtonLabel = findViewById(R.id.importButtonLabel)
        importButtonCount = findViewById(R.id.importButtonCount)
        importFootnote = findViewById(R.id.importFootnote)
        importButton = findViewById(R.id.importButton)
        segBuiltin = findViewById(R.id.segBuiltin)
        segPaste = findViewById(R.id.segPaste)
        segFile = findViewById(R.id.segFile)
        segBuiltinIcon = findViewById(R.id.segBuiltinIcon)
        segPasteIcon = findViewById(R.id.segPasteIcon)
        segFileIcon = findViewById(R.id.segFileIcon)
        segBuiltinText = findViewById(R.id.segBuiltinText)
        segPasteText = findViewById(R.id.segPasteText)
        segFileText = findViewById(R.id.segFileText)
    }

    private fun setupActions() {
        findViewById<View>(R.id.helpButton).setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.import_dialog_title)
                .setMessage(R.string.import_dialog_message)
                .setPositiveButton(R.string.dialog_ok, null)
                .show()
        }

        segBuiltin.setOnClickListener { setSource(Source.BUILTIN) }
        segPaste.setOnClickListener { setSource(Source.PASTE) }
        segFile.setOnClickListener { openTextFilePicker() }
        findViewById<View>(R.id.expandAll).setOnClickListener { showAllTasksDialog() }
        importButton.setOnClickListener { onImportClicked() }

        findViewById<View>(R.id.pasteSampleButton).setOnClickListener {
            parsedSourceLabel = "粘贴文本"
            undoStack.clear()
            pasteInput.setText(PlanTextParser.SAMPLE_TEXT)
            pasteInput.setSelection(pasteInput.text?.length ?: 0)
            parsePasteNow()
        }
        findViewById<View>(R.id.pasteClearButton).setOnClickListener {
            undoStack.clear()
            pasteInput.setText("")
            parsePasteNow()
            pasteInput.requestFocus()
        }
        parsedUndoButton.setOnClickListener { undoLastEdit() }
        pasteInput.doAfterTextChanged {
            if (source == Source.PASTE) {
                undoStack.clear()
                updateUndoVisibility()
                scheduleParse()
            }
        }
    }

    private fun setSource(newSource: Source, resetLabel: Boolean = true) {
        val previousSource = source
        source = newSource
        if (newSource == Source.PASTE && previousSource == Source.BUILTIN) undoStack.clear()
        if (newSource == Source.BUILTIN) {
            templateCard.visibility = View.VISIBLE
            pastePanel.visibility = View.GONE
            importEyebrowBold.setText(R.string.import_eyebrow_bold)
            importEyebrowRest.setText(R.string.import_eyebrow_rest)
            highlightPhrase(importHeadline, getString(R.string.import_title), "再导入。")
            importSubtitle.text = getString(
                R.string.import_subtitle_dynamic,
                DefaultSchedule.create().size,
                DefaultSchedule.reminderPointCount
            )
        } else {
            templateCard.visibility = View.GONE
            pastePanel.visibility = View.VISIBLE
            if (resetLabel) parsedSourceLabel = "粘贴文本"
            importEyebrowBold.setText(R.string.import_eyebrow_paste_bold)
            importEyebrowRest.setText(R.string.import_eyebrow_paste_rest)
            highlightPhrase(importHeadline, getString(R.string.import_title_paste), "自动排好。")
            importSubtitle.setText(R.string.import_subtitle_paste)
            parsePasteNow()
        }
        styleSegments()
        updateFooterState()
        updateUndoVisibility()
    }

    private fun styleSegments() {
        styleSegment(
            segBuiltin, segBuiltinIcon, segBuiltinText, source == Source.BUILTIN
        )
        styleSegment(
            segPaste, segPasteIcon, segPasteText, source == Source.PASTE
        )
        styleSegment(segFile, segFileIcon, segFileText, false)
    }

    private fun styleSegment(root: View, icon: ImageView, text: TextView, active: Boolean) {
        root.setBackgroundResource(if (active) R.drawable.bg_segment_active else 0)
        val color = ContextCompat.getColor(this, if (active) R.color.ink else R.color.muted)
        icon.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        text.setTextColor(color)
        text.typeface = Typeface.create(
            "sans-serif",
            if (active) Typeface.BOLD else Typeface.NORMAL
        )
        root.isSelected = active
    }

    private fun scheduleParse() {
        pendingParse?.let { handler.removeCallbacks(it) }
        val runnable = Runnable { parsePasteNow() }
        pendingParse = runnable
        handler.postDelayed(runnable, 140L)
    }

    private fun parsePasteNow() {
        val text = pasteInput.text?.toString().orEmpty()
        if (text.isBlank()) {
            parsed = null
            renderParsedResult(null, blankInput = true)
        } else {
            val result = PlanTextParser.parse(text)
            parsed = result
            renderParsedResult(result, blankInput = false)
        }
        updateFooterState()
    }

    private fun renderParsedResult(result: ParsedPlan?, blankInput: Boolean) {
        parsedListContainer.removeAllViews()
        val tasks = result?.tasks.orEmpty()
        renderIssues(result)
        if (tasks.isEmpty()) {
            parsedSummary.setText(if (blankInput) R.string.import_parsed_initial else R.string.import_parsed_none)
            parsedPlanTitle.text = ""
            parsedPlanTitle.visibility = View.GONE
            parsedEmpty.visibility = View.VISIBLE
            parsedEmpty.setText(if (blankInput) R.string.import_parsed_empty else R.string.import_parsed_error)
            updateUndoVisibility()
            return
        }

        parsedPlanTitle.visibility = View.VISIBLE
        parsedEmpty.visibility = View.GONE
        parsedSummary.text = getString(
            R.string.import_parsed_summary,
            tasks.size,
            result?.reminderPointCount ?: 0
        )
        parsedPlanTitle.text = getString(
            R.string.import_parsed_title,
            result?.planTitle.orEmpty()
        )

        tasks.forEachIndexed { index, task ->
            if (index > 0) {
                val divider = View(this)
                divider.setBackgroundColor(ContextCompat.getColor(this, R.color.line_soft))
                parsedListContainer.addView(
                    divider,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1)
                    ).apply { setMargins(dp(4), 0, dp(2), 0) }
                )
            }
            val row = layoutInflater.inflate(R.layout.item_parsed_preview, parsedListContainer, false)
            row.findViewById<TextView>(R.id.ppTimeStart).text = formatClock(task.startMinute)
            row.findViewById<TextView>(R.id.ppTimeEnd).text =
                if (task.isStudy) "– ${formatClock(task.endMinute ?: task.startMinute)}" else "到点"
            row.findViewById<TextView>(R.id.ppTitle).text = task.title
            row.findViewById<TextView>(R.id.ppMeta).text =
                "${repeatSummary(task.repeatDays)} · ${task.triggers.size} 次提醒"
            row.findViewById<TextView>(R.id.ppCount).text =
                if (task.isStudy) "3 次" else "到点"
            row.isClickable = true
            row.setOnClickListener { editParsedTask(task) }
            row.findViewById<View>(R.id.ppRemove).setOnClickListener { removeParsedTask(task) }
            parsedListContainer.addView(row)
        }
        updateUndoVisibility()
    }

    private fun renderIssues(result: ParsedPlan?) {
        val issues = result?.issues.orEmpty()
        if (issues.isEmpty()) {
            parsedIssues.visibility = View.GONE
            parsedIssues.text = ""
            return
        }
        parsedIssues.visibility = View.VISIBLE
        parsedIssues.text = buildString {
            append("有 ${issues.size} 行没有整理进来：\n")
            issues.take(5).forEach { issue ->
                append("第 ${issue.lineNumber} 行 · ${issue.reason}｜")
                append(issue.raw.take(34))
                if (issue.raw.length > 34) append("…")
                append('\n')
            }
            if (issues.size > 5) append("……还有 ${issues.size - 5} 行")
        }.trimEnd()
    }

    private fun updateUndoVisibility() {
        parsedUndoButton.visibility =
            if (source == Source.PASTE && undoStack.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun pushUndo() {
        parsed?.let {
            undoStack.addLast(it)
            while (undoStack.size > 20) undoStack.removeFirst()
        }
        updateUndoVisibility()
    }

    private fun undoLastEdit() {
        val previous = undoStack.pollLast() ?: return
        parsed = previous
        renderParsedResult(previous, blankInput = false)
        updateFooterState()
    }

    private fun replaceParsedTasks(tasks: List<StudyTask>) {
        val current = parsed ?: return
        pushUndo()
        parsed = current.copy(tasks = tasks)
        renderParsedResult(parsed, blankInput = false)
        updateFooterState()
    }

    private fun removeParsedTask(task: StudyTask) {
        val current = parsed ?: return
        replaceParsedTasks(current.tasks.filterNot { it.id == task.id })
    }

    private fun editParsedTask(task: StudyTask) {
        val intent = Intent(this, SettingsActivity::class.java).apply {
            putExtra(SettingsActivity.EXTRA_DRAFT_MODE, true)
            putExtra(
                SettingsActivity.EXTRA_DRAFT_TASK_JSON,
                TaskJson.encodeTask(task).toString()
            )
        }
        startActivityForResult(intent, REQUEST_EDIT_DRAFT_TASK)
    }

    private fun applyDraftEdit(updated: StudyTask) {
        val current = parsed ?: return
        if (current.tasks.none { it.id == updated.id }) return
        val tasks = current.tasks.map { if (it.id == updated.id) updated else it }
            .sortedWith(compareBy({ it.startMinute }, { it.endMinute ?: -1 }, { it.title }))
        replaceParsedTasks(tasks)
    }

    private fun updateFooterState() {
        if (source == Source.BUILTIN) {
            importReplaceHint.setText(R.string.import_replace_hint)
            importButtonLabel.setText(R.string.import_button)
            importButtonCount.setText(R.string.import_button_count)
            importFootnote.setText(R.string.import_footnote)
            setImportEnabled(true)
        } else {
            val count = parsed?.tasks?.size ?: 0
            importReplaceHint.setText(R.string.import_paste_replace_hint)
            importButtonLabel.setText(
                if (count > 0) R.string.import_button_paste else R.string.import_button_paste_empty
            )
            importButtonCount.text = "$count 条"
            importFootnote.setText(R.string.import_paste_footnote)
            setImportEnabled(count > 0)
        }
    }

    private fun setImportEnabled(enabled: Boolean) {
        importButton.isEnabled = enabled
        importButton.isClickable = enabled
        importButton.alpha = if (enabled) 1f else 0.48f
    }

    private fun onImportClicked() {
        if (importing) return
        Log.d(TAG, "onImportClicked source=$source parsedTasks=${parsed?.tasks?.size}")
        if (source == Source.BUILTIN) {
            importBuiltIn()
        } else {
            importParsed()
        }
    }

    private fun importBuiltIn() {
        Log.d(TAG, "importBuiltIn")
        importing = true
        repository.resetToDefaults()
        AlarmScheduler(this).scheduleAll()
        goHome(getString(R.string.toast_import_done))
    }

    private fun importParsed() {
        val plan = parsed ?: return
        if (plan.tasks.isEmpty()) return
        Log.d(TAG, "importParsed title=${plan.planTitle} tasks=${plan.tasks.size} source=$parsedSourceLabel")
        importing = true
        repository.replaceWithImported(plan.tasks, plan.planTitle, parsedSourceLabel)
        AlarmScheduler(this).scheduleAll()
        goHome(getString(R.string.toast_paste_import_done, plan.tasks.size))
    }

    private fun goHome(message: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(TaskRepository.EXTRA_TOAST_MESSAGE, message)
        }
        startActivity(intent)
        finish()
    }

    private fun openTextFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            // Some document providers report .txt files as application/octet-stream.
            // Let the user pick any file; the parser safely ignores non-text lines.
            type = "*/*"
        }
        try {
            startActivityForResult(intent, REQUEST_TEXT_FILE)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.import_no_file_picker, Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_EDIT_DRAFT_TASK) {
            if (resultCode == Activity.RESULT_OK) {
                val raw = data?.getStringExtra(SettingsActivity.EXTRA_DRAFT_TASK_JSON)
                if (!raw.isNullOrBlank()) {
                    runCatching { TaskJson.decodeTask(org.json.JSONObject(raw)) }
                        .getOrNull()?.let { applyDraftEdit(it) }
                }
            }
            return
        }
        if (requestCode != REQUEST_TEXT_FILE || resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        val fileName = queryDisplayName(uri) ?: "导入文件"
        val extension = fileName.substringAfterLast('.', "").lowercase()
        val imported: Pair<String, String>? = when (extension) {
            "xlsx", "xlsm" -> runCatching {
                val rows = contentResolver.openInputStream(uri)?.use { XlsxReader.read(it) }
                    ?: error("无法读取文件")
                val conversion = TablePlanConverter.convert(rows, fileName)
                if (conversion.error != null) error(conversion.error)
                conversion.text to "Excel 导入"
            }.onFailure { error ->
                Toast.makeText(
                    this,
                    "导入 Excel 失败：${error.message ?: "格式不支持"}。请检查表头是否有“时间/开始时间”和“任务”列。",
                    Toast.LENGTH_LONG
                ).show()
            }.getOrNull()
            "csv", "tsv" -> runCatching {
                val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText().take(MAX_IMPORT_CHARS)
                }.orEmpty()
                if (raw.isBlank()) error("文件为空")
                val rows = CsvReader.parse(raw)
                val conversion = TablePlanConverter.convert(rows, fileName)
                val text = if (conversion.error == null) conversion.text else raw
                text to "CSV 导入"
            }.onFailure { error ->
                Toast.makeText(this, "导入 CSV 失败：${error.message ?: "读取失败"}", Toast.LENGTH_LONG).show()
            }.getOrNull()
            else -> runCatching {
                val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText().take(MAX_IMPORT_CHARS)
                }.orEmpty()
                if (raw.isBlank()) error("文件为空")
                raw to "文件导入"
            }.getOrNull()
        }
        if (imported == null) {
            if (extension !in setOf("xlsx", "xlsm", "csv", "tsv")) {
                Toast.makeText(this, R.string.import_file_read_error, Toast.LENGTH_SHORT).show()
            }
            return
        }
        parsedSourceLabel = imported.second
        undoStack.clear()
        pasteInput.setText(imported.first)
        pasteInput.setSelection(pasteInput.text?.length ?: 0)
        setSource(Source.PASTE, resetLabel = false)
        parsePasteNow()
        scrollView.post {
            scrollView.smoothScrollTo(0, pastePanel.top.coerceAtLeast(0))
        }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    } catch (_: Exception) {
        null
    }

    private fun renderBuiltInRows() {
        val tasks = DefaultSchedule.weekdayPreview()
        previewRowsContainer.removeAllViews()
        tasks.forEachIndexed { index, task ->
            val row = layoutInflater.inflate(R.layout.item_import_preview, previewRowsContainer, false)
            row.findViewById<TextView>(R.id.previewTimeStart).text = formatClock(task.startMinute)
            row.findViewById<TextView>(R.id.previewTimeEnd).text =
                if (task.isStudy) "– ${formatClock(task.endMinute ?: task.startMinute)}" else "到点"
            row.findViewById<TextView>(R.id.previewTitle).text = task.title

            val reminderCount = row.findViewById<TextView>(R.id.previewRemCount)
            val count = task.triggers.size
            if (count > 1) {
                reminderCount.text = "$count 次"
                reminderCount.setBackgroundResource(R.drawable.bg_inset_pill)
                reminderCount.setTextColor(ContextCompat.getColor(this, R.color.muted))
                reminderCount.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    R.drawable.ic_bell_tiny, 0, 0, 0
                )
                reminderCount.compoundDrawableTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.muted)
                )
                reminderCount.compoundDrawablePadding = dp(3)
            } else {
                reminderCount.text = "到点"
                reminderCount.setBackgroundResource(R.drawable.bg_pill_iris)
                reminderCount.setTextColor(ContextCompat.getColor(this, R.color.iris_deep))
                reminderCount.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
            }
            previewRowsContainer.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(46)
                )
            )
            if (index < tasks.lastIndex) {
                val divider = View(this)
                divider.setBackgroundColor(ContextCompat.getColor(this, R.color.line_soft))
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                lp.setMargins(dp(8), 0, dp(8), 0)
                previewRowsContainer.addView(divider, lp)
            }
        }
    }

    private fun showAllTasksDialog() {
        val all = DefaultSchedule.create()
        val weekday = all.filter { it.repeatDays == DefaultSchedule.WEEKDAYS }.sortedBy { it.startMinute }
        val everyDay = all.filter { it.repeatDays == DefaultSchedule.EVERY_DAY }.sortedBy { it.startMinute }
        val sunday = all.filter { it.repeatDays == DefaultSchedule.SUNDAY }.sortedBy { it.startMinute }

        fun line(task: StudyTask): String {
            val time = if (task.isStudy) {
                "${formatClock(task.startMinute)}–${formatClock(task.endMinute ?: task.startMinute)}"
            } else {
                formatClock(task.startMinute)
            }
            return "$time  ${task.title}"
        }

        val message = buildString {
            append("周一至周六\n")
            append(weekday.joinToString("\n") { line(it) })
            append("\n\n每天\n")
            append(everyDay.joinToString("\n") { line(it) })
            append("\n\n周日单独\n")
            append(sunday.joinToString("\n") { line(it) })
            append("\n\n共 ${all.size} 条安排 · ${all.sumOf { it.triggers.size }} 个提醒点")
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.import_all_title)
            .setMessage(message)
            .setPositiveButton(R.string.dialog_ok, null)
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PASTE_TEXT, pasteInput.text?.toString())
        outState.putString(KEY_SOURCE, source.name)
        outState.putString(KEY_LABEL, parsedSourceLabel)
    }

    override fun onDestroy() {
        pendingParse?.let { handler.removeCallbacks(it) }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        private const val TAG = "ImportActivity"
        private const val REQUEST_TEXT_FILE = 5101
        private const val REQUEST_EDIT_DRAFT_TASK = 5103
        private const val MAX_IMPORT_CHARS = 12000
        private const val KEY_PASTE_TEXT = "paste_text"
        private const val KEY_SOURCE = "import_source"
        private const val KEY_LABEL = "import_source_label"
    }
}
