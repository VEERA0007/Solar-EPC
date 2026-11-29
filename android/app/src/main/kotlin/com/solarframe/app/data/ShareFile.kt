package com.solarframe.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Hands a real file (a .dxf, .dae or .csv) to WhatsApp, Drive, e-mail or a file manager, so it keeps its name and extension. */
object ShareFile {
    fun write(ctx: Context, fileName: String, text: String): Uri {
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, fileName)
        f.writeText(text)
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }

    fun share(ctx: Context, uri: Uri, mime: String, title: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    fun safeName(s: String): String = s.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }.joinToString("").take(40).ifEmpty { "design" }
}
