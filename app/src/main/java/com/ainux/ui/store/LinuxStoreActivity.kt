package com.ainux.ui.store

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.alibaba.android.arouter.facade.annotation.Route
import com.ainux.R
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.data.SettingsRepository
import com.ainux.databinding.ActivityStoreBinding
import com.ainux.databinding.SheetInstallBinding
import com.ainux.linux.Distro
import com.ainux.linux.DistroCatalog
import com.ainux.linux.DistroVersion
import com.ainux.linux.InstallState
import com.ainux.linux.LinuxManager
import com.ainux.ui.theme.ThemeController
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch

@Route(path = Routes.STORE)
class LinuxStoreActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStoreBinding
    private lateinit var linux: LinuxManager
    private val adapter = DistroAdapter(::promptInstall)
    private var installingName: String? = null

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        promptImport(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeController.applyColor(this, SettingsRepository.get(this).themeColor.value)
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityStoreBinding.inflate(layoutInflater)
        setContentView(binding.root)
        linux = LinuxManager.get(this)

        SystemBars.applyToAppBar(binding.toolbar)
        SystemBars.apply(binding.root, bottom = true)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        adapter.submit(DistroCatalog.distros())
        binding.toolbar.inflateMenu(R.menu.menu_store)
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_import) {
                picker.launch(arrayOf("*/*"))
                true
            } else {
                false
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                linux.installState.collect { state ->
                    when (state) {
                        is InstallState.Idle -> {
                            binding.progressCard.visibility = View.GONE
                            binding.status.text = ""
                        }
                        is InstallState.Running -> {
                            val progress = state.progress
                            binding.progressCard.visibility = View.VISIBLE
                            binding.status.text = ""
                            binding.progressTitle.text = getString(
                                R.string.store_installing,
                                installingName ?: getString(R.string.store_title)
                            )
                            binding.progressBar.isIndeterminate = progress.indeterminate
                            binding.progressBar.progress = progress.percent.coerceIn(0, 100)
                            binding.progressStage.text = if (progress.percent >= 0) {
                                getString(R.string.store_progress_stage, progress.stage, progress.percent)
                            } else {
                                progress.stage
                            }
                            binding.progressLog.text = progress.log
                        }
                        is InstallState.Failed -> {
                            binding.progressCard.visibility = View.GONE
                            binding.status.text = getString(R.string.msg_error, state.message)
                        }
                    }
                    binding.toolbar.menu.findItem(R.id.action_import)?.isEnabled =
                        state !is InstallState.Running
                }
            }
        }
    }

    private fun promptInstall(distro: Distro, version: DistroVersion) {
        val sheet = SheetInstallBinding.inflate(layoutInflater)
        sheet.title.text = "${distro.name} ${version.label}"
        sheet.subtitle.text = distro.summary
        sheet.warning.visibility = if (version.verified) View.GONE else View.VISIBLE
        sheet.name.setText("${distro.name} ${version.label}")
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(sheet.root)
        sheet.btnCancel.setOnClickListener { dialog.dismiss() }
        sheet.btnInstall.setOnClickListener {
            val name = sheet.name.text?.toString().orEmpty()
            installingName = name.ifBlank { "${distro.name} ${version.label}" }
            dialog.dismiss()
            lifecycleScope.launch {
                linux.install(distro, version, name, sheet.note.text?.toString().orEmpty())
                    .onSuccess { toast(getString(R.string.store_install_done)) }
                    .onFailure { toast(it.message ?: getString(R.string.msg_error, "")) }
            }
        }
        dialog.show()
    }

    private fun promptImport(uri: Uri) {
        val sheet = SheetInstallBinding.inflate(layoutInflater)
        sheet.title.text = getString(R.string.store_import_title)
        sheet.subtitle.text = uri.lastPathSegment.orEmpty()
        val defaultName = uri.lastPathSegment?.substringAfterLast('/') ?: "本地镜像"
        sheet.name.setText(defaultName)
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(sheet.root)
        sheet.btnCancel.setOnClickListener { dialog.dismiss() }
        sheet.btnInstall.setOnClickListener {
            val name = sheet.name.text?.toString().orEmpty()
            installingName = name.ifBlank { defaultName }
            sheet.btnInstall.isEnabled = false
            dialog.dismiss()
            lifecycleScope.launch {
                linux.importLocal(uri, name, sheet.note.text?.toString().orEmpty())
                    .onSuccess { toast(getString(R.string.store_install_done)) }
                    .onFailure { toast(it.message ?: getString(R.string.msg_error, "")) }
            }
        }
        dialog.show()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
