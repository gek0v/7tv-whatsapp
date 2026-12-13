package com.seventv.stickers.core.common.text

import com.seventv.stickers.R
import com.seventv.stickers.core.common.result.StickerError
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

/**
 * Locale-aware UI text abstraction supporting string resources, plurals, and dynamic strings
 * without coupling pure Kotlin ViewModels directly to an Android [Context].
 */
@Immutable
sealed interface UiText {
    data class DynamicString(val value: String) : UiText

    class StringResource(
        @StringRes val resId: Int,
        vararg val args: Any
    ) : UiText {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is StringResource) return false
            return resId == other.resId && args.contentEquals(other.args)
        }

        override fun hashCode(): Int {
            var result = resId
            result = 31 * result + args.contentHashCode()
            return result
        }
    }

    class PluralResource(
        @PluralsRes val resId: Int,
        val quantity: Int,
        vararg val args: Any
    ) : UiText {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PluralResource) return false
            return resId == other.resId && quantity == other.quantity && args.contentEquals(other.args)
        }

        override fun hashCode(): Int {
            var result = resId
            result = 31 * result + quantity
            result = 31 * result + args.contentHashCode()
            return result
        }
    }

    @Composable
    fun asString(): String = when (this) {
        is DynamicString -> value
        is StringResource -> stringResource(resId, *args)
        is PluralResource -> pluralStringResource(resId, quantity, *args)
    }

    fun asString(context: Context): String = when (this) {
        is DynamicString -> value
        is StringResource -> context.getString(resId, *args)
        is PluralResource -> context.resources.getQuantityString(resId, quantity, *args)
    }
}

/**
 * Shared localized mapping for [StickerError] across ViewModels and banners.
 */
fun StickerError.toUiText(rateLimitedResId: Int = R.string.error_rate_limited_generic): UiText = when (this) {
    is StickerError.InsufficientStickers ->
        UiText.StringResource(R.string.error_insufficient_stickers, min, actual)
    is StickerError.ExceedsPackLimit ->
        UiText.StringResource(R.string.error_exceeds_pack_limit, max, count)
    is StickerError.NetworkError ->
        UiText.DynamicString(message)
    is StickerError.StorageIoError ->
        cause.message?.let { UiText.DynamicString(it) } ?: UiText.StringResource(R.string.error_storage_io)
    is StickerError.NativeEncodingFailed ->
        UiText.StringResource(R.string.error_native_encoding, details)
    is StickerError.ExceedsSizeLimit ->
        UiText.StringResource(R.string.error_exceeds_size_limit)
    StickerError.CorruptedSourceData ->
        UiText.StringResource(R.string.error_corrupted_source)
    is StickerError.UnsupportedFormat ->
        if (mimeType.contains(" ")) UiText.DynamicString(mimeType)
        else UiText.StringResource(R.string.error_unsupported_format, mimeType)
    StickerError.ResourceNotFound ->
        UiText.StringResource(R.string.error_resource_not_found)
    StickerError.RateLimited ->
        UiText.StringResource(rateLimitedResId)
    is StickerError.PackNotFound ->
        UiText.StringResource(R.string.error_pack_not_found, identifier)
    is StickerError.ValidationError ->
        UiText.DynamicString(message)
}
