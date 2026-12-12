package com.ainux.ui.ai

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.GravityCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.ainux.R
import com.ainux.ai.AiRepository
import com.ainux.ai.TtsManager
import com.ainux.data.AinuxDatabase
import com.ainux.data.SettingsRepository
import com.ainux.data.entity.ConversationEntity
import com.ainux.data.entity.MessageEntity
import com.ainux.databinding.FragmentAiBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AiFragment : Fragment() {

    private var _binding: FragmentAiBinding? = null
    private val binding get() = _binding!!

    private lateinit var db: AinuxDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var ai: AiRepository
    private var tts: TtsManager? = null

    private lateinit var conversationAdapter: ConversationAdapter
    private val messageAdapter = MessageAdapter(::onMessageLongClick)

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

        binding.messages.layoutManager = LinearLayoutManager(context).apply { stackFromEnd = true }
        binding.messages.adapter = messageAdapter
        binding.conversations.layoutManager = LinearLayoutManager(context)
        conversationAdapter = ConversationAdapter(::selectConversation, ::onConversationLongClick)
        binding.conversations.adapter = conversationAdapter

        binding.toolbar.setNavigationOnClickListener { binding.drawer.openDrawer(GravityCompat.START) }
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
            binding.drawer.closeDrawers()
            createConversation(getString(R.string.action_new_chat))
        }
        binding.btnSend.setOnClickListener { send() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    db.conversationDao().observeAll().collect { list ->
                        if (currentId == -1L && list.isNotEmpty()) selectConversation(list.first())
                        conversationAdapter.submit(list, currentId)
                        binding.toolbar.title = list.firstOrNull { it.id == currentId }?.title
                            ?: getString(R.string.tab_ai)
                    }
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
        binding.drawer.closeDrawers()
        observeMessages(conversation.id)
    }

    private fun observeMessages(id: Long) {
        messageJob?.cancel()
        messageJob = viewLifecycleOwner.lifecycleScope.launch {
            db.messageDao().observeByConversation(id).collect { list ->
                messageAdapter.submit(list)
                if (list.isNotEmpty()) binding.messages.scrollToPosition(list.size - 1)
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
        if (currentId == -1L) {
            createConversation(text.take(20))
            viewLifecycleOwner.lifecycleScope.launch { sendNow(text) }
        } else {
            viewLifecycleOwner.lifecycleScope.launch { sendNow(text) }
        }
    }

    private suspend fun sendNow(text: String) {
        val id = currentId
        if (id == -1L) return
        sending = true
        ai.send(id, text)
            .onSuccess { answer ->
                if (settings.ttsAuto.value) tts?.speak(answer)
            }
            .onFailure { error ->
                Toast.makeText(requireContext(), getString(R.string.msg_error, error.message ?: ""), Toast.LENGTH_LONG).show()
            }
        sending = false
    }

    private fun onConversationLongClick(conversation: ConversationEntity) {
        AlertDialog.Builder(requireContext())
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
                            }
                        }
                    }
                }
            }
            .show()
    }

    private fun onMessageLongClick(message: MessageEntity) {
        AlertDialog.Builder(requireContext())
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
