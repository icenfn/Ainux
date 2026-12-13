package com.ainux.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.ainux.R
import com.ainux.ai.AiRepository
import com.ainux.ai.TtsManager
import com.ainux.core.SystemBars
import com.ainux.core.diagnostics.ErrorLogStore
import com.ainux.core.diagnostics.LogLevel
import com.ainux.ui.common.DrawerController
import com.ainux.data.AinuxDatabase
import com.ainux.data.SettingsRepository
import com.ainux.data.entity.ConversationEntity
import com.ainux.data.entity.MessageEntity
import com.ainux.databinding.FragmentAiBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * ChatGPT-web style chat: a centred conversation column, user bubbles on the right, plain assistant
 * answers on the left, and a rounded composer at the bottom. The drawer keeps the conversation list.
 */
class AiFragment : Fragment() {

    private var _binding: FragmentAiBinding? = null
    private val binding get() = _binding!!

    private lateinit var drawerCtl: DrawerController

    private lateinit var db: AinuxDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var ai: AiRepository
    private var tts: TtsManager? = null

    private lateinit var conversationAdapter: ConversationAdapter
    private val messageAdapter = MessageAdapter(::onMessageLongClick, ::onCopyText, ::onSpeakText)

    private var currentId: Long = -1L
    private var messageJob: Job? = null
    private var sending = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAiBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val context = requireContext()
        db = AinuxDatabase.get(context)
        settings = SettingsRepository.get(context)
        ai = AiRepository(context)
        tts = TtsManager(context)

        SystemBars.apply(binding.composer, bottom = true)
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

        binding.messages.layoutManager = LinearLayoutManager(context).apply { stackFromEnd = true }
        binding.messages.adapter = messageAdapter
        binding.conversations.layoutManager = LinearLayoutManager(context)
        conversationAdapter = ConversationAdapter(::selectConversation, ::onConversationLongClick)
        binding.conversations.adapter = conversationAdapter

        binding.toolbar.setNavigationOnClickListener { drawerCtl.open() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_tts) {
                val next = !settings.ttsAuto.value
                settings.setTtsAuto(next)
                updateTtsIcon()
                if (!next) tts?.stop()
            }
            true
        }
        updateTtsIcon()

        binding.newChat.setOnClickListener {
            drawerCtl.close()
            createConversation(getString(R.string.action_new_chat))
        }
        binding.btnSend.setOnClickListener { send() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                db.conversationDao().observeAll().collect { list ->
                    if (currentId == -1L && list.isNotEmpty()) selectConversation(list.first())
                    conversationAdapter.submit(list, currentId)
                    binding.toolbar.title = list.firstOrNull { it.id == currentId }?.title
                        ?: getString(R.string.tab_ai)
                }
            }
        }
    }

    private fun updateTtsIcon() {
        binding.toolbar.menu.findItem(R.id.action_tts)?.setIcon(
            if (settings.ttsAuto.value) R.drawable.ic_volume_up else R.drawable.ic_volume_off
        )
    }

    private fun selectConversation(conversation: ConversationEntity) {
        currentId = conversation.id
        binding.toolbar.title = conversation.title
        drawerCtl.close()
        observeMessages(conversation.id)
    }

    private fun observeMessages(id: Long) {
        messageJob?.cancel()
        messageJob = viewLifecycleOwner.lifecycleScope.launch {
            db.messageDao().observeByConversation(id).collect { list ->
                messageAdapter.submit(list)
                updateEmptyState()
                scrollToEnd()
            }
        }
    }

    private fun createConversation(title: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            val id = db.conversationDao().insert(ConversationEntity(title = title))
            currentId = id
            observeMessages(id)
        }
    }

    private fun send() {
        val text = binding.input.text?.toString()?.trim().orEmpty()
        if (text.isEmpty() || sending) return
        binding.input.setText("")
        viewLifecycleOwner.lifecycleScope.launch {
            if (currentId == -1L) {
                currentId = db.conversationDao().insert(ConversationEntity(title = text.take(20)))
                observeMessages(currentId)
            }
            sendNow(text)
        }
    }

    private suspend fun sendNow(text: String) {
        val id = currentId
        if (id == -1L) return
        sending = true
        binding.btnSend.isEnabled = false
        messageAdapter.setTyping(true)
        updateEmptyState()
        scrollToEnd()
        val result = ai.send(id, text)
        messageAdapter.setTyping(false)
        updateEmptyState()
        sending = false
        binding.btnSend.isEnabled = true
        result.onSuccess { answer ->
            if (settings.ttsAuto.value) tts?.speak(answer)
        }.onFailure { error ->
            // Record the real cause for the diagnostics page, then answer with a fixed message
            // instead of a toast so the failure stays in the conversation.
            ErrorLogStore.log(requireContext(), LogLevel.Error, "AI 对话", error.message ?: "请求失败", error)
            db.messageDao().insert(
                MessageEntity(
                    conversationId = id,
                    role = AiRepository.ROLE_ASSISTANT,
                    content = getString(R.string.ai_error_reply)
                )
            )
            db.conversationDao().touch(id)
        }
    }

    private fun updateEmptyState() {
        binding.emptyState.visibility =
            if (messageAdapter.itemCount == 0) View.VISIBLE else View.GONE
    }

    private fun scrollToEnd() {
        binding.messages.post {
            val last = messageAdapter.itemCount - 1
            if (last >= 0) binding.messages.scrollToPosition(last)
        }
    }

    private fun onCopyText(text: String) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Ainux", text))
        Toast.makeText(requireContext(), R.string.msg_copied, Toast.LENGTH_SHORT).show()
    }

    private fun onSpeakText(text: String) {
        tts?.speak(text)
    }

    private fun onConversationLongClick(conversation: ConversationEntity) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(conversation.title)
            .setItems(arrayOf(getString(R.string.action_pin), getString(R.string.action_delete))) { _, which ->
                viewLifecycleOwner.lifecycleScope.launch {
                    when (which) {
                        0 -> db.conversationDao().setPinned(conversation.id, !conversation.pinned)
                        1 -> {
                            db.messageDao().deleteByConversation(conversation.id)
                            db.conversationDao().deleteById(conversation.id)
                            if (currentId == conversation.id) {
                                currentId = -1L
                                messageAdapter.submit(emptyList())
                                updateEmptyState()
                            }
                        }
                    }
                }
            }
            .show()
    }

    private fun onMessageLongClick(message: MessageEntity) {
        MaterialAlertDialogBuilder(requireContext())
            .setItems(arrayOf(getString(R.string.action_pin), getString(R.string.action_delete))) { _, which ->
                viewLifecycleOwner.lifecycleScope.launch {
                    when (which) {
                        0 -> db.messageDao().setPinned(message.id, !message.pinned)
                        1 -> db.messageDao().deleteById(message.id)
                    }
                }
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        tts?.shutdown()
        tts = null
        _binding = null
    }
}
