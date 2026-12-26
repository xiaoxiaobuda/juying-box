package com.github.avbox.osc.ui

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URL

/** 应用内更新：固定云端仓库地址，一键检查并下载安装与上游合并后的定制 APK。 */
class UpdateActivity : AppCompatActivity() {
    companion object {
        private const val UPSTREAM = "https://github.com/XiaochangXu/AVBox"
        private const val UPDATE_URL = "https://raw.githubusercontent.com/xiaoxiaobuda/juying-box/main/update.json"
        private const val APK_NAME = "聚映盒-update.apk"

        fun start(context: Context) = context.startActivity(Intent(context, UpdateActivity::class.java))
    }

    private var downloadId = -1L
    private var progress: AlertDialog? = null
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != downloadId) return
            install()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check()
    }

    override fun onResume() {
        super.onResume()
        if (downloadId >= 0) registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
    }

    override fun onPause() {
        if (downloadId >= 0) runCatching { unregisterReceiver(receiver) }
        super.onPause()
    }

    override fun onDestroy() {
        progress?.dismiss()
        progress = null
        super.onDestroy()
    }

    private fun check() {
        progress = AlertDialog.Builder(this)
            .setTitle("正在检查云端更新")
            .setMessage("上游 $UPSTREAM · 聚映盒定制")
            .setCancelable(false)
            .show()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { resolve() } }
            progress?.dismiss()
            progress = null
            val current = packageManager.getPackageInfo(packageName, 0).longVersionCode
            result.onSuccess { (latest, apk, notes) ->
                if (latest <= current) {
                    alert("已是最新版本", "当前版本 ${packageManager.getPackageInfo(packageName, 0).versionName}，无需更新。")
                } else {
                    toast(notes.ifBlank { "发现新版本，开始下载…" })
                    download(apk)
                }
            }.onFailure {
                alert("检查更新失败", it.message ?: "无法连接云端更新源")
            }
        }
    }

    private fun resolve(): Triple<Int, String, String> {
        val conn = URL(UPDATE_URL).openConnection()
        conn.connectTimeout = 8000
        conn.readTimeout = 20000
        val json = JSONObject(conn.getInputStream().bufferedReader().use { it.readText() })
        val code = json.optInt("versionCode")
        val apk = json.optString("apkUrl")
        require(code > 0 && apk.startsWith("http")) { "更新服务返回无效清单" }
        return Triple(code, apk, json.optString("notes"))
    }

    private fun download(apkUrl: String) {
        toast("开始下载安装包…")
        val req = DownloadManager.Request(Uri.parse(apkUrl))
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, APK_NAME)
            .setMimeType("application/vnd.android.package-archive")
        downloadId = (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
        registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
    }

    private fun install() {
        val file = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), APK_NAME)
        if (!file.exists()) {
            toast("安装包下载失败，请重试")
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }.onFailure { toast("无法拉起安装，请手动打开下载目录安装") }
    }

    private fun alert(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
