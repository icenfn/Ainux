package com.ainux.ui.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.alibaba.android.arouter.launcher.ARouter
import com.ainux.R
import com.ainux.ai.AiRepository
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.ui.common.DrawerController
import com.ainux.data.SettingsRepository
import com.ainux.data.entity.LinuxInstanceEntity
import com.ainux.databinding.FragmentTerminalBinding
import com.ainux.linux.LinuxManager
import com.ainux.terminal.CommandState
import com.ainux.terminal.SessionManager
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class TerminalFragment : Fragment() {

    private var _binding: FragmentTerminalBinding? = null
    private val binding get() = _binding!!

    private lateinit var drawerCtl: DrawerController

    private lateinit var linux: LinuxManager
    private lateinit var settings: SettingsRepository
    private lateinit var ai: AiRepository

    private val lineAdapter = LineAdapter()
    private lateinit var drawerAdapter: LinuxDrawerAdapter
    private var installed: List<LinuxInstanceEntity> = emptyList()
    private var mode = MODE_QUEUE
    private var atBottom = true
    private var ctrlArmed = false
    private var ctrlButton: MaterialButton? = null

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

        mode = when {
            settings.naturalLanguage.value -> MODE_NL
            settings.rawMode.value -> MODE_RAW
            else -> MODE_QUEUE
        }
        applyModeUi()

        val layoutManager = LinearLayoutManager(context).apply { stackFromEnd = true }
        binding.output.layoutManager = layoutManager
        binding.output.adapter = lineAdapter
        binding.output.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                atBottom = layoutManager.findLastVisibleItemPosition() >= lineAdapter.itemCount - 2
            }
        })
        binding.linuxList.layoutManager = LinearLayoutManager(context)
        drawerAdapter = LinuxDrawerAdapter(::startInstance, ::openSettings, ::confirmUninstall)
        binding.linuxList.adapter = drawerAdapter

        drawerCtl = DrawerController(binding.drawerRoot, binding.drawerScrim)
        SystemBars.applyToAppBar(binding.toolbar)
        SystemBars.apply(binding.drawerRoot, top = true, bottom = true)
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (drawerCtl.isOpen) {
                        drawerCtl.close()
                    } else {
                        isEnabled = false
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        )

        binding.toolbar.setNavigationOnClickListener { drawerCtl.open() }
        binding.storeEntry.setOnClickListener { navigate(Routes.STORE) }
        binding.btnInstall.setOnClickListener { navigate(Routes.STORE) }
        binding.btnRun.setOnClickListener { pickInstance() }
        binding.btnStop.setOnClickListener { linux.stop() }
        binding.btnRestart.setOnClickListener { lifecycleScope.launch { linux.restart() } }
        binding.btnFiles.setOnClickListener { navigate(Routes.FILE_MANAGER) }
        binding.btnMore.setOnClickListener { showMoreMenu(it) }
        binding.btnMode.setOnClickListener { cycleMode() }
        binding.btnSend.setOnClickListener { send() }
        binding.input.setOnEditorActionListener { _, _, _ -> send(); true }

        buildSpecialKeys()
        observe()
    }

    private fun observe() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    linux.installed.collect { list ->
                        installed = list
                        drawerAdapter.submit(list)
                        binding.emptyHint.text =
                            if (list.isEmpty()) getString(R.string.empty_linux) else getString(R.string.run_pick)
                    }
                }
                launch {
                    linux.running.collect { instance ->
                        val running = instance != null
                        val visibility = if (running) View.VISIBLE else View.GONE
                        binding.toolbar.visibility = View.VISIBLE
                        binding.btnStop.visibility = visibility
                        binding.btnRestart.visibility = visibility
                        binding.btnFiles.visibility = visibility
                        binding.btnMore.visibility = visibility
                        binding.terminalState.visibility = visibility
                        binding.emptyState.visibility = if (running) View.GONE else View.VISIBLE
                        binding.toolbar.title = instance?.name ?: getString(R.string.app_name)
                    }
                }
                launch {
                    SessionManager.session.collect { session ->
                        if (session == null) {
                            lineAdapter.submitList(emptyList())
                            binding.queueStatus.text = ""
                            binding.interactiveHint.visibility = View.GONE
                            return@collect
                        }
                        session.setRawMode(mode == MODE_RAW)
                        launch {
                            session.lines.collect { lines ->
                                lineAdapter.submitList(lines) {
                                    if (atBottom && lines.isNotEmpty()) {
                                        binding.output.scrollToPosition(lines.size - 1)
                                    }
                                }
                            }
                        }
                        launch {
                            session.queue.collect { queue ->
                                val waiting = queue.count { it.state == CommandState.PENDING }
                                val running = queue.count { it.state == CommandState.RUNNING }
                                binding.queueStatus.text = getString(R.string.queue_status, waiting, running)
                            }
                        }
                        launch {
                            session.interactive.collect { interactive ->
                                binding.interactiveHint.visibility = if (interactive) View.VISIBLE else View.GONE
                            }
                        }
                        launch {
                            session.running.collect { alive ->
                                if (!alive && linux.running.value != null) linux.stop()
                            }
                        }
                    }
                }
                launch {
                    settings.fontSize.collect { size ->
                        lineAdapter.fontSize = size
                        lineAdapter.notifyDataSetChanged()
                    }
                }
                launch {
                    settings.keepScreenOn.collect { keep -> binding.root.keepScreenOn = keep }
                }
            }
        }
    }

    private fun buildSpecialKeys() {
        val context = requireContext()
        val keys = listOf(
            "ESC" to "\u001B",
            "TAB" to "\t",
            "Ctrl+C" to "\u0003",
            "↑" to "\u001B[A",
            "↓" to "\u001B[B",
            "←" to "\u001B[D",
            "→" to "\u001B[C",
            "HOME" to "\u001B[H",
            "END" to "\u001B[F",
            "PGUP" to "\u001B[5~",
            "PGDN" to "\u001B[6~",
            "DEL" to "\u007F",
            "-" to "-",
            "/" to "/",
            "|" to "|",
            "~" to "~"
        )
        keys.forEach { (label, sequence) ->
            binding.specialKeys.addView(specialButton(context, label) {
                val session = SessionManager.current() ?: return@specialButton
                if (ctrlArmed && sequence.length == 1 && sequence[0].isLetter()) {
                    session.sendKey(((sequence[0].uppercaseChar().code) and 0x1F).toChar().toString())
                    disarmCtrl()
                } else {
                    session.sendKey(sequence)
                }
            })
        }
        val ctrl = specialButton(context, "CTRL") {
            ctrlArmed = !ctrlArmed
            ctrlButton?.isSelected = ctrlArmed
            ctrlButton?.setTextColor(
                if (ctrlArmed) requireContext().getColor(R.color.ainux_terminal_fg) else
                    com.google.android.material.color.MaterialColors.getColor(
                        ctrlButton!!,
                        com.google.android.material.R.attr.colorPrimary
                    )
            )
        }
        ctrlButton = ctrl
        binding.specialKeys.addView(ctrl, 1)
    }

    private fun specialButton(context: Context, label: String, onClick: () -> Unit): MaterialButton =
        MaterialButton(
            context,
            null,
            com.google.android.material.R.attr.borderlessButtonStyle
        ).apply {
            text = label
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10), 0, dp(10), 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setOnClickListener { onClick() }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun disarmCtrl() {
        ctrlArmed = false
        ctrlButton?.isSelected = false
    }

    private fun showMoreMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, MENU_CLEAR, 0, R.string.action_clear_screen)
        popup.menu.add(0, MENU_COPY_ALL, 1, R.string.action_copy_all)
        popup.menu.add(0, MENU_SHARE, 2, R.string.action_share_output)
        popup.menu.add(0, MENU_CLEAR_QUEUE, 3, R.string.action_clear_queue)
        popup.setOnMenuItemClickListener { item ->
            val session = SessionManager.current()
            when (item.itemId) {
                MENU_CLEAR -> session?.clear()
                MENU_COPY_ALL -> {
                    val text = session?.plainText().orEmpty()
                    copyToClipboard(text)
                }
                MENU_SHARE -> {
                    val text = session?.plainText().orEmpty()
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    startActivity(Intent.createChooser(intent, getString(R.string.action_share_output)))
                }
                MENU_CLEAR_QUEUE -> session?.clearQueue()
            }
            true
        }
        popup.show()
    }

    private fun copyToClipboard(text: String) {
        val manager = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("Ainux", text))
        toast(getString(R.string.msg_copied))
    }

    private fun cycleMode() {
        val next = when (mode) {
            MODE_QUEUE -> MODE_RAW
            MODE_RAW -> MODE_NL
            else -> MODE_QUEUE
        }
        if (next == MODE_NL) {
            lifecycleScope.launch {
                if (!ai.hasActiveModel()) {
                    toast(getString(R.string.msg_no_model_configured))
                    return@launch
                }
                mode = next
                applyModeUi()
            }
            return
        }
        mode = next
        applyModeUi()
    }

    private fun applyModeUi() {
        binding.btnMode.setText(
            when (mode) {
                MODE_QUEUE -> R.string.input_mode
                MODE_RAW -> R.string.raw_mode
                else -> R.string.nl_mode
            }
        )
        binding.input.setHint(
            when (mode) {
                MODE_QUEUE -> R.string.hint_input_queue
                MODE_RAW -> R.string.hint_input_raw
                else -> R.string.hint_input_nl
            }
        )
        settings.setRawMode(mode == MODE_RAW)
        settings.setNaturalLanguage(mode == MODE_NL)
        SessionManager.current()?.setRawMode(mode == MODE_RAW)
    }

    private fun send() {
        val text = binding.input.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        binding.input.setText("")
        val session = SessionManager.current() ?: return
        if (ctrlArmed) {
            val first = text.first()
            if (first.isLetter()) {
                session.sendKey(((first.uppercaseChar().code) and 0x1F).toChar().toString())
                disarmCtrl()
                if (text.length > 1) session.sendRaw(text.drop(1))
                return
            }
            disarmCtrl()
        }
        when (mode) {
            MODE_QUEUE -> session.submit(text)
            MODE_RAW -> session.sendRaw(text)
            MODE_NL -> lifecycleScope.launch {
                ai.toCommand(text).onSuccess { command ->
                    if (command.isNotBlank()) session.submit(command)
                }.onFailure { toast(it.message ?: getString(R.string.msg_error, "AI")) }
            }
        }
    }

    private fun pickInstance() {
        if (installed.isEmpty()) {
            navigate(Routes.STORE)
            return
        }
        drawerCtl.open()
    }

    private fun startInstance(instance: LinuxInstanceEntity) {
        drawerCtl.close()
        lifecycleScope.launch {
            linux.start(instance).onFailure { toast(it.message ?: "启动失败") }
        }
    }

    private fun openSettings(instance: LinuxInstanceEntity) {
        drawerCtl.close()
        ARouter.getInstance().build(Routes.LINUX_SETTINGS)
            .withLong(Routes.KEY_INSTANCE_ID, instance.id)
            .navigation()
    }

    private fun confirmUninstall(instance: LinuxInstanceEntity) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(instance.name)
            .setMessage(R.string.action_uninstall)
            .setPositiveButton(R.string.action_uninstall) { _, _ ->
                lifecycleScope.launch { linux.uninstall(instance) }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun navigate(route: String) {
        drawerCtl.close()
        ARouter.getInstance().build(route).navigation()
    }

    private fun toast(message: String) {
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        ctrlButton = null
    }

    companion object {
        private const val MODE_QUEUE = 0
        private const val MODE_RAW = 1
        private const val MODE_NL = 2
        private const val MENU_CLEAR = 1
        private const val MENU_COPY_ALL = 2
        private const val MENU_SHARE = 3
        private const val MENU_CLEAR_QUEUE = 4
    }
}
