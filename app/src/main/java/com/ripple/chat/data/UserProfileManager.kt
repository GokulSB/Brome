package com.ripple.chat.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

data class UserProfile(
    val displayName: String = "Brome User",
    val phoneOrBio: String = "",
    val avatarIconKey: String = "INITIALS",
    val avatarPhotoPath: String? = null,
    val profileLink: String = ""
) {
    val initials: String
        get() {
            val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "BR"
            }
        }
}

object UserProfileManager {
    private const val PREFS_NAME = "brome_user_profile_prefs"
    private const val KEY_NAME = "display_name"
    private const val KEY_BIO = "phone_or_bio"
    private const val KEY_ICON = "avatar_icon_key"
    private const val KEY_PHOTO = "avatar_photo_path"
    private const val KEY_LINK = "profile_link"

    val AVAILABLE_ICON_KEYS = listOf(
        "INITIALS" to "Monogram",
        "PERSON" to "Person",
        "FACE" to "Smile",
        "BOLT" to "Bolt",
        "SPARKLES" to "Sparkles",
        "STAR" to "Star",
        "PETS" to "Pets",
        "ROCKET" to "Rocket",
        "PALETTE" to "Artist"
    )

    private val _profile = MutableStateFlow<UserProfile?>(null)

    fun getProfileFlow(context: Context): StateFlow<UserProfile?> {
        if (_profile.value == null) {
            _profile.value = load(context)
        }
        return _profile.asStateFlow()
    }

    fun getProfile(context: Context): UserProfile {
        return _profile.value ?: load(context).also { _profile.value = it }
    }

    private fun load(context: Context): UserProfile {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val photoPath = prefs.getString(KEY_PHOTO, null)?.takeIf { File(it).exists() }
        return UserProfile(
            displayName = prefs.getString(KEY_NAME, "Brome User") ?: "Brome User",
            phoneOrBio = prefs.getString(KEY_BIO, "") ?: "",
            avatarIconKey = prefs.getString(KEY_ICON, "INITIALS") ?: "INITIALS",
            avatarPhotoPath = photoPath,
            profileLink = prefs.getString(KEY_LINK, "") ?: ""
        )
    }

    fun updateProfile(
        context: Context,
        displayName: String? = null,
        phoneOrBio: String? = null,
        avatarIconKey: String? = null,
        profileLink: String? = null
    ) {
        val app = context.applicationContext
        val current = getProfile(app)
        val updated = current.copy(
            displayName = displayName?.trim()?.ifBlank { "Brome User" } ?: current.displayName,
            phoneOrBio = phoneOrBio?.trim() ?: current.phoneOrBio,
            avatarIconKey = avatarIconKey ?: current.avatarIconKey,
            profileLink = profileLink?.trim() ?: current.profileLink
        )
        persist(app, updated)
    }

    fun saveAvatarPhotoFromUri(context: Context, uri: Uri): Boolean {
        val app = context.applicationContext
        return try {
            val dest = File(app.filesDir, "user_profile_avatar_${System.currentTimeMillis()}.jpg")
            // Remove older copies cleanly
            app.filesDir.listFiles()?.filter { it.name.startsWith("user_profile_avatar_") }?.forEach {
                try { it.delete() } catch (_: Exception) {}
            }
            app.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            } ?: return false
            val current = getProfile(app)
            persist(app, current.copy(avatarPhotoPath = dest.absolutePath))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun clearAvatarPhoto(context: Context) {
        val app = context.applicationContext
        val current = getProfile(app)
        current.avatarPhotoPath?.let { path ->
            try { File(path).delete() } catch (_: Exception) {}
        }
        persist(app, current.copy(avatarPhotoPath = null))
    }

    private fun persist(context: Context, profile: UserProfile) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_NAME, profile.displayName)
            .putString(KEY_BIO, profile.phoneOrBio)
            .putString(KEY_ICON, profile.avatarIconKey)
            .putString(KEY_PHOTO, profile.avatarPhotoPath)
            .putString(KEY_LINK, profile.profileLink)
            .apply()
        _profile.value = profile
    }
}
