package app.zura.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.zura.MainActivity
import app.zura.core.model.ChatMeta

/**
 * Publishes the most recent chats as sharing shortcuts, so they appear as one-tap targets in the
 * very first row of the Android sharesheet (Direct Share). Monogram icons are drawn in-process —
 * no avatar downloads, no image library.
 */
object DirectShare {
    const val CATEGORY = "app.zura.category.SHARE_TARGET"
    private const val MAX = 4

    /**
     * [photo]: a contact's profile photo (null → the monogram). The conversation shortcut's icon is
     * what Android shows on that chat's message notifications, so it must be the real photo.
     */
    suspend fun publish(context: Context, chats: List<ChatMeta>, photo: suspend (String?) -> Bitmap? = { null }) {
        val picked = chats.filter { it.peerIds.isNotEmpty() || it.pinned }.take(MAX)
        val photos = picked.associate { it.id to runCatching { photo(it.avatarPath) }.getOrNull() }
        val shortcuts = picked.asSequence().mapIndexed { rank, c ->
            ShortcutInfoCompat.Builder(context, c.id)
                .setShortLabel(c.title)
                .setLongLived(true)
                .setRank(rank)
                .setIcon(IconCompat.createWithAdaptiveBitmap(photos[c.id]?.let(::adaptive) ?: monogram(c.title, c.avatarHue)))
                .setPerson(Person.Builder().setName(c.title).setKey(c.id).build())
                .setCategories(setOf(CATEGORY))
                .setIntent(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(MainActivity.EXTRA_CHAT, c.id))
                .build()
        }.toList()
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts) }
    }

    /** A photo centred in an adaptive-icon canvas (the outer third is masked by the launcher). */
    private fun adaptive(src: Bitmap): Bitmap {
        val size = 108 * 2
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val side = minOf(src.width, src.height)
        val crop = android.graphics.Rect((src.width - side) / 2, (src.height - side) / 2, (src.width + side) / 2, (src.height + side) / 2)
        Canvas(out).drawBitmap(src, crop, android.graphics.Rect(0, 0, size, size), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun monogram(name: String, hue: Float): Bitmap {
        val size = 108 * 2
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.HSVToColor(floatArrayOf(hue % 360f, 0.45f, 0.7f)))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = size * 0.32f; textAlign = Paint.Align.CENTER }
        c.drawText(name.trim().take(1).uppercase(), size / 2f, size / 2f - (p.descent() + p.ascent()) / 2, p)
        return bmp
    }
}
