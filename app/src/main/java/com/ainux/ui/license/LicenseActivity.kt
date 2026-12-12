package com.ainux.ui.license

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.alibaba.android.arouter.facade.annotation.Route
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.data.SettingsRepository
import com.ainux.databinding.ActivityLicenseBinding
import com.ainux.databinding.ItemLicenseBinding
import com.ainux.ui.theme.ThemeController

data class OpenSourceEntry(val name: String, val usage: String, val url: String, val license: String)

object OpenSourceCatalog {
    val entries = listOf(
        OpenSourceEntry("Alibaba ARouter", "页面路由框架", "https://github.com/alibaba/ARouter", "Apache-2.0"),
        OpenSourceEntry("AndroidX Room", "SQLite 数据存储", "https://developer.android.com/training/data-storage/room", "Apache-2.0"),
        OpenSourceEntry("AndroidX Security Crypto", "API Key 加密存储", "https://developer.android.com/jetpack/androidx/releases/security", "Apache-2.0"),
        OpenSourceEntry("Material Components for Android", "Material You 界面组件", "https://github.com/material-components/material-components-android", "Apache-2.0"),
        OpenSourceEntry("Kotlin Coroutines", "异步与命令队列", "https://github.com/Kotlin/kotlinx.coroutines", "Apache-2.0"),
        OpenSourceEntry("langchain4j", "大模型对接与工具调用", "https://github.com/langchain4j/langchain4j", "Apache-2.0"),
        OpenSourceEntry("langchain4j-kotlin", "Kotlin 协程扩展", "https://github.com/langchain4j/langchain4j", "Apache-2.0"),
        OpenSourceEntry("modelcontextprotocol/kotlin-sdk", "MCP 服务端（Streamable HTTP）", "https://github.com/modelcontextprotocol/kotlin-sdk", "MIT"),
        OpenSourceEntry("Ktor", "MCP 服务端的 HTTP 引擎（CIO）", "https://github.com/ktorio/ktor", "Apache-2.0"),
        OpenSourceEntry("kotlinx.serialization", "MCP 协议的 JSON 序列化", "https://github.com/Kotlin/kotlinx.serialization", "Apache-2.0"),
        OpenSourceEntry("usb-serial-for-android", "USB 串口驱动", "https://github.com/mik3y/usb-serial-for-android", "MIT"),
        OpenSourceEntry("OkHttp", "HTTP 客户端", "https://github.com/square/okhttp", "Apache-2.0"),
        OpenSourceEntry("Apache Commons Compress", "rootfs 归档解压", "https://commons.apache.org/proper/commons-compress/", "Apache-2.0"),
        OpenSourceEntry("XZ for Java", "xz 压缩支持", "https://github.com/tukaani/xz-java", "0BSD"),
        OpenSourceEntry("Termux proot", "Linux 容器运行时", "https://github.com/termux/proot", "GPL-2.0"),
        OpenSourceEntry("Google Material Design Icons", "应用图标", "https://github.com/google/material-design-icons", "Apache-2.0"),
        OpenSourceEntry("langchain4j-anthropic", "Anthropic 模型对接", "https://github.com/langchain4j/langchain4j", "Apache-2.0"),
        OpenSourceEntry("langchain4j-mistral-ai", "Mistral AI 模型对接", "https://github.com/langchain4j/langchain4j", "Apache-2.0"),
        OpenSourceEntry("langchain4j-ollama", "Ollama 本地模型对接", "https://github.com/langchain4j/langchain4j", "Apache-2.0"),
        OpenSourceEntry("langchain4j-local-ai", "LocalAI 本地模型对接", "https://github.com/langchain4j/langchain4j", "Apache-2.0"),
        OpenSourceEntry("langchain4j-hugging-face", "Hugging Face 推理对接", "https://github.com/langchain4j/langchain4j", "Apache-2.0"),
        OpenSourceEntry("langchain4j-community-zhipu-ai", "智谱 GLM 模型对接", "https://github.com/langchain4j/langchain4j-community", "Apache-2.0"),
        OpenSourceEntry("Google Guava", "智谱模块的集合工具依赖", "https://github.com/google/guava", "Apache-2.0"),
        OpenSourceEntry("JJWT", "智谱模块的 JWT 签名", "https://github.com/jwtk/jjwt", "Apache-2.0"),
        OpenSourceEntry("AndroidX DocumentFile", "SAF 文件管理", "https://developer.android.com/jetpack/androidx/releases/documentfile", "Apache-2.0")
    )
}

@Route(path = Routes.LICENSE)
class LicenseActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLicenseBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeController.applyColor(this, SettingsRepository.get(this).themeColor.value)
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityLicenseBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBars.applyToAppBar(binding.toolbar)
        SystemBars.apply(binding.list, bottom = true)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = Adapter(OpenSourceCatalog.entries) { entry ->
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(entry.url))) }
        }
    }

    private class Adapter(
        private val items: List<OpenSourceEntry>,
        private val onClick: (OpenSourceEntry) -> Unit
    ) : RecyclerView.Adapter<Adapter.Holder>() {

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemLicenseBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.binding.name.text = item.name
            holder.binding.usage.text = "${item.license} · ${item.usage}"
            holder.binding.root.setOnClickListener { onClick(item) }
        }

        class Holder(val binding: ItemLicenseBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
