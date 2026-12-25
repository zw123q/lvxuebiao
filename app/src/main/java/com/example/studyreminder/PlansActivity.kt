package com.example.studyreminder

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Multiple saved plans + JSON backup/restore. */
class PlansActivity : BaseActivity() {
    private lateinit var repository: TaskRepository
    private lateinit var currentTitle: TextView
    private lateinit var currentMeta: TextView
    private lateinit var savedContainer: LinearLayout
    private lateinit var savedEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.light(this)
        repository = TaskRepository(this).also { it.ensureSeeded() }
        setContentView(R.layout.activity_plans)
        highlightPhrase(
            findViewById(R.id.plansHeadline),
            getString(R.string.plans_headline),
            "备份。"
        )
        currentTitle = findViewById(R.id.currentPlanTitle)
        currentMeta = findViewById(R.id.currentPlanMeta)
        savedContainer = findViewById(R.id.savedPlansContainer)
        savedEmpty = findViewById(R.id.savedPlansEmpty)
        findViewById<View>(R.id.backButton).setOnClickListener { finish() }
        findViewById<View>(R.id.saveCurrentPlanButton).setOnClickListener { promptSaveCurrent() }
        findViewById<View>(R.id.exportBackupButton).setOnClickListener { startExport() }
        findViewById<View>(R.id.importBackupButton).setOnClickListener { startImport() }
        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        if (::repository.isInitialized) refreshUi()
    }

    private fun refreshUi() {
        currentTitle.text = repository.getPlanTitle()
        currentMeta.text = getString(
            R.string.plans_current_meta,
            repository.getTasks().size,
            repository.getPlanSource()
        )
        renderSavedPlans()
    }

    private fun renderSavedPlans() {
        val plans = PlanLibrary.getPlans(this)
        savedContainer.removeAllViews()
        savedEmpty.visibility = if (plans.isEmpty()) View.VISIBLE else View.GONE
        val formatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
        plans.forEach { plan ->
            val row = layoutInflater.inflate(R.layout.item_saved_plan, savedContainer, false)
            row.findViewById<TextView>(R.id.savedPlanTitle).text = plan.title
            val date = Instant.ofEpochMilli(plan.updatedAt).atZone(ZoneId.systemDefault())
                .format(formatter)
            row.findViewById<TextView>(R.id.savedPlanMeta).text = getString(
                R.string.plans_saved_meta,
                plan.tasks.size,
                plan.source,
                date
            )
            row.findViewById<View>(R.id.savedPlanLoad).setOnClickListener { confirmLoad(plan) }
            row.findViewById<View>(R.id.savedPlanDelete).setOnClickListener { confirmDelete(plan) }
            savedContainer.addView(row)
        }
    }

    private fun promptSaveCurrent() {
        val input = EditText(this).apply {
            hint = getString(R.string.plans_save_dialog_hint)
            setText(repository.getPlanTitle())
            setSelection(text.length)
            setSingleLine(true)
        }
        val wrapper = LinearLayout(this).apply {
            setPadding(42, 8, 42, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.plans_save_dialog_title)
            .setView(wrapper)
            .setPositiveButton(R.string.plans_save_confirm) { _, _ ->
                val title = input.text?.toString()?.trim().orEmpty()
                    .ifBlank { repository.getPlanTitle() }
                PlanLibrary.savePlan(this, title, repository.getPlanSource(), repository.getTasks())
                Toast.makeText(this, R.string.plans_save_done, Toast.LENGTH_SHORT).show()
                refreshUi()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmLoad(plan: SavedPlan) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.plans_load_dialog_title)
            .setMessage(getString(R.string.plans_load_dialog_msg, plan.title))
            .setPositiveButton(R.string.plans_load_confirm) { _, _ ->
                repository.replaceWithImported(plan.tasks, plan.title, plan.source)
                AlarmScheduler(this).scheduleAll()
                Toast.makeText(
                    this,
                    getString(R.string.plans_load_done, plan.title),
                    Toast.LENGTH_SHORT
                ).show()
                refreshUi()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDelete(plan: SavedPlan) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.plans_delete_confirm)
            .setMessage(getString(R.string.plans_delete_dialog_msg, plan.title))
            .setPositiveButton(R.string.plans_delete_confirm) { _, _ ->
                PlanLibrary.deletePlan(this, plan.id)
                refreshUi()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun startExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "lvxuebiao-backup.json")
        }
        try {
            startActivityForResult(intent, REQUEST_EXPORT)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.plans_backup_export_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun startImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try {
            startActivityForResult(intent, REQUEST_IMPORT)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.permission_toast_settings_missing, Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        if (requestCode == REQUEST_EXPORT) {
            val uri = data?.data ?: return
            val success = runCatching {
                contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(BackupManager.exportJson(this))
                } ?: error("no stream")
            }.isSuccess
            Toast.makeText(
                this,
                if (success) R.string.plans_backup_export_done else R.string.plans_backup_export_error,
                Toast.LENGTH_SHORT
            ).show()
        } else if (requestCode == REQUEST_IMPORT) {
            val uri = data?.data ?: return
            val text = runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText().take(3_000_000)
                }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                Toast.makeText(this, getString(R.string.plans_backup_import_error, "文件为空"), Toast.LENGTH_LONG).show()
                return
            }
            val result = BackupManager.importJson(this, text)
            result.onSuccess {
                Toast.makeText(this, R.string.plans_backup_import_done, Toast.LENGTH_SHORT).show()
                val intent = Intent(this, MainActivity::class.java).apply {
                    // A restored theme / ringtone / startup flag needs fresh
                    // resources, so rebuild the task from a new MainActivity.
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(intent)
                finish()
            }.onFailure { error ->
                Toast.makeText(
                    this,
                    getString(R.string.plans_backup_import_error, error.message ?: "格式错误"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    companion object {
        private const val REQUEST_EXPORT = 7101
        private const val REQUEST_IMPORT = 7102
    }
}
