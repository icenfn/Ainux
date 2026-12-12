package com.ainux.ui.store

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.alibaba.android.arouter.facade.annotation.Route
import com.ainux.R
import com.ainux.core.Routes
import com.ainux.databinding.ActivityStoreBinding
import com.ainux.databinding.DialogInstallBinding
import com.ainux.linux.Distro
import com.ainux.linux.DistroCatalog
import com.ainux.linux.DistroVersion
import com.ainux.linux.InstallState
import com.ainux.linux.LinuxManager
import com.ainux.ui.theme.ThemeController
import com.ainux.data.SettingsRepository
import kotlinx.coroutines.launch

@Route(path = Routes.STORE)
class LinuxStoreActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStoreBinding
    private lateinit var linux: LinuxManager
    private val adapter = DistroAdapter(::promptInstall)

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        promptImport(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeController.applyColor(this, SettingsRepository.get(this).themeColor.value)
        super.onCreate(savedInstanceState)
        binding = ActivityStoreBinding.inflate(layoutInflater)
        setContentView(binding.root)
        linux = LinuxManager.get(this)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        adapter.submit(DistroCatalog.distros())
        binding.btnImport.setOnClickListener { picker.launch(arrayOf("*/*")) }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                linux.installState.collect { state ->
                    binding.status.text = when (state) {
                        is InstallState.Idle -> ""
                        is InstallState.Running -> getString(R.string.store_installing, state.message)
                        is InstallState.Failed -> getString(R.string.msg_error, state.message)
                    }
                    binding.btnImport.isEnabled = state !is InstallState.Running
                }
            }
        }
    }

    private fun promptInstall(distro: Distro, version: DistroVersion) {
        val dialogBinding = DialogInstallBinding.inflate(layoutInflater)
        dialogBinding.name.setText("${distro.name} ${version.label}")
        AlertDialog.Builder(this)
            .setTitle(R.string.action_install_now)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.action_install_now) { _, _ ->
                lifecycleScope.launch {
                    linux.install(
                        distro,
                        version,
                        dialogBinding.name.text?.toString().orEmpty(),
                        dialogBinding.note.text?.toString().orEmpty()
                    ).onSuccess {
                        Toast.makeText(this@LinuxStoreActivity, R.string.store_install_done, Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(this@LinuxStoreActivity, it.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun promptImport(uri: Uri) {
        val dialogBinding = DialogInstallBinding.inflate(layoutInflater)
        dialogBinding.name.setText(uri.lastPathSegment?.substringAfterLast('/') ?: "本地镜像")
        AlertDialog.Builder(this)
            .setTitle(R.string.store_import_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.action_import) { _, _ ->
                lifecycleScope.launch {
                    linux.importLocal(
                        uri,
                        dialogBinding.name.text?.toString().orEmpty(),
                        dialogBinding.note.text?.toString().orEmpty()
                    ).onSuccess {
                        Toast.makeText(this@LinuxStoreActivity, R.string.store_install_done, Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(this@LinuxStoreActivity, it.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }
}
