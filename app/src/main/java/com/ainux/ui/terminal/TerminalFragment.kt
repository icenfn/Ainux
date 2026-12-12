package com.ainux.ui.terminal

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.alibaba.android.arouter.launcher.ARouter
import com.ainux.R
import com.ainux.ai.AiRepository
import com.ainux.core.Routes
import com.ainux.data.SettingsRepository
import com.ainux.data.entity.LinuxInstanceEntity
import com.ainux.databinding.FragmentTerminalBinding
import com.ainux.linux.LinuxManager
import com.ainux.terminal.CommandState
import com.ainux.terminal.SessionManager
import kotlinx.coroutines.launch

class TerminalFragment : Fragment() {

    private var _binding: FragmentTerminalBinding? = null
    private val binding get() = _binding!!

    private lateinit var linux: LinuxManager
    private lateinit var settings: SettingsRepository
    private lateinit var ai: AiRepository

    private val lineAdapter = LineAdapter()
    private lateinit var drawerAdapter: LinuxDrawerAdapter
    private var installed: List<LinuxInstanceEntity> = emptyList()
    private var mode = MODE_QUEUE

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTerminalBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val context = requireContext()
        linux = LinuxManager.get(context)
        settings = SettingsRepository.get(context)
        ai = AiRepository(context)

        binding.output.layoutManager = LinearLayoutManager(context).apply { stackFromEnd = true }
        binding.output.adapter = lineAdapter
        binding.linuxList.layoutManager = LinearLayoutManager(context)
        drawerAdapter = LinuxDrawerAdapter(::startInstance, ::openSettings, ::confirmUninstall)
        binding.linuxList.adapter = drawerAdapter

        binding.toolbar.setNavigationOnClickListener { binding.drawer.openDrawer(androidx.core.view.GravityCompat.START) }
        binding.storeEntry.setOnClickListener { navigate(Routes.STORE) }
        binding.btnInstall.setOnClickListener { navigate(Routes.STORE) }
        binding.btnRun.setOnClickListener { pickInstance() }
        binding.btnStop.setOnClickListener { linux.stop() }
        binding.btnRestart.setOnClickListener { lifecycleScope.launch { linux.restart() } }
        binding.btnFiles.setOnClickListener { navigate(Routes.FILE_MANAGER) }
        binding.btnMode.setOnClickListener { cycleMode() }
        binding.btnSend.setOnClickListener { send() }
        binding.input.setOnEditorActionListener { _, _, _ -> send(); true }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    linux.installed.collect { list ->
                        installed = list
                        drawerAdapter.submit(list)
                        binding.emptyHint.text = if (list.isEmpty()) getString(R.string.empty_linux) else getString(R.string.run_pick)
                    }
                }
                launch {
                    linux.running.collect { instance ->
                        val running = instance != null
                        binding.toolbar.visibility = if (running) View.VISIBLE else View.GONE
                        binding.terminalState.visibility = if (running) View.VISIBLE else View.GONE
                        binding.emptyState.visibility = if (running) View.GONE else View.VISIBLE
                        binding.toolbar.title = instance?.name ?: getString(R.string.app_name)
                    }
                }
                launch {
                    SessionManager.session.collect { session ->
                        if (session == null) {
                            lineAdapter.submit(emptyList())
                            binding.queueStatus.text = ""
                            return@collect
                        }
                        launch {
                            session.lines.collect { lines ->
                                lineAdapter.submit(lines)
                                if (lines.isNotEmpty()) binding.output.scrollToPosition(lines.size - 1)
                            }
                        }
                        launch {
                            session.queue.collect { queue ->
                                val waiting = queue.count { it.state == CommandState.PENDING }
                                val running = queue.count { it.state == CommandState.RUNNING }
                                binding.queueStatus.text = getString(R.string.queue_status, waiting, running)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun cycleMode() {
        mode = when (mode) {
            MODE_QUEUE -> MODE_RAW
            MODE_RAW -> MODE_NL
            else -> MODE_QUEUE
        }
        binding.btnMode.setText(
            when (mode) {
                MODE_QUEUE -> R.string.input_mode
                MODE_RAW -> R.string.raw_mode
                else -> R.string.nl_mode
            }
        )
    }

    private fun send() {
        val text = binding.input.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        binding.input.setText("")
        val session = SessionManager.current() ?: return
        when (mode) {
            MODE_QUEUE -> session.submit(text)
            MODE_RAW -> session.sendRaw(text, echo = true)
            MODE_NL -> lifecycleScope.launch {
                ai.toCommand(text).onSuccess { command ->
                    if (command.isNotBlank()) session.submit(command)
                }.onFailure { session.submit("echo '${it.message}'") }
            }
        }
    }

    private fun pickInstance() {
        if (installed.isEmpty()) {
            navigate(Routes.STORE)
            return
        }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.run_pick)
            .setItems(installed.map { it.name }.toTypedArray()) { _, index -> startInstance(installed[index]) }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun startInstance(instance: LinuxInstanceEntity) {
        binding.drawer.closeDrawers()
        lifecycleScope.launch {
            linux.start(instance).onFailure { toast(it.message ?: "启动失败") }
        }
    }

    private fun openSettings(instance: LinuxInstanceEntity) {
        binding.drawer.closeDrawers()
        ARouter.getInstance().build(Routes.LINUX_SETTINGS)
            .withLong(Routes.KEY_INSTANCE_ID, instance.id)
            .navigation()
    }

    private fun confirmUninstall(instance: LinuxInstanceEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle(instance.name)
            .setMessage(R.string.action_uninstall)
            .setPositiveButton(R.string.action_uninstall) { _, _ ->
                lifecycleScope.launch { linux.uninstall(instance) }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun navigate(route: String) {
        binding.drawer.closeDrawers()
        ARouter.getInstance().build(route).navigation()
    }

    private fun toast(message: String) {
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val MODE_QUEUE = 0
        private const val MODE_RAW = 1
        private const val MODE_NL = 2
    }
}
