package com.rftv.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.Uri
import android.util.Log

/** Read-only Android input inventory; no view, focus, launcher or package mutations. */
internal object TvInputInventory {
    private const val CHANNEL_MIME = "vnd.android.cursor.item/channel"
    data class Handler(val packageName: String, val activityName: String)
    interface Source<T> {
        fun inputs(): List<T>
        fun id(input: T): String
        fun type(input: T): Int
        fun passthrough(input: T): Boolean
        fun parentId(input: T): String?
        fun label(input: T): String?
        fun channelUri(inputId: String): String
        fun resolveHandler(uri: String, mime: String): Handler?
        fun state(inputId: String): Int?
    }

    fun read(context: Context): List<TvInputSourceCandidate> {
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        return read(object : Source<TvInputInfo> {
            override fun inputs() = manager?.tvInputList.orEmpty()
            override fun id(input: TvInputInfo) = input.id
            override fun type(input: TvInputInfo) = input.type
            override fun passthrough(input: TvInputInfo) = input.isPassthroughInput
            override fun parentId(input: TvInputInfo) = input.parentId
            override fun label(input: TvInputInfo) = input.loadLabel(context)?.toString()
            override fun channelUri(inputId: String) =
                TvContract.buildChannelUriForPassthroughInput(inputId).toString()
            override fun resolveHandler(uri: String, mime: String): Handler? {
                val viewIntent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mime)
                val info = context.packageManager.resolveActivity(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)
                    ?.activityInfo ?: return null
                return Handler(info.packageName, info.name)
            }
            override fun state(inputId: String) = manager?.getInputState(inputId)
        }, onInputError = { Log.w("RFTVInputs", "Unable to read one TV input", it) },
            onInventoryError = { Log.w("RFTVInputs", "Unable to enumerate TV inputs", it) })
    }

    fun <T> read(
        source: Source<T>,
        onInputError: (Exception) -> Unit = {},
        onInventoryError: (Exception) -> Unit = {}
    ): List<TvInputSourceCandidate> = try {
        TvInputSourcePolicy.readIndependently(source.inputs(), onInputError) { input ->
            val type = source.type(input)
            val passthrough = source.passthrough(input)
            val parentId = source.parentId(input)
            val kind = TvInputSourcePolicy.physicalKind(type, passthrough, parentId)
                ?: return@readIndependently null
            val id = source.id(input)
            val uri = source.channelUri(id)
            val handler = source.resolveHandler(uri, CHANNEL_MIME)?.takeIf {
                it.packageName.isNotBlank() && it.packageName != "android" &&
                    !it.activityName.endsWith("ResolverActivity")
            } ?: return@readIndependently null
            val title = TvInputSourcePolicy.portTitle(kind, source.label(input))
            val state = try {
                source.state(id)
            } catch (error: InterruptedException) {
                throw error
            } catch (_: Exception) {
                null
            }
            TvInputSourceCandidate(
                id, title, TvInputSourcePolicy.connectionLabel(state), uri, CHANNEL_MIME,
                handler.packageName, TvInputSourcePolicy.hasActiveConnection(state),
                type, passthrough, parentId
            )
        }
    } catch (error: InterruptedException) {
        throw error
    } catch (error: Exception) {
        onInventoryError(error)
        emptyList()
    }
}
