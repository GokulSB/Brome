package com.ripple.chat.ui.profile

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ripple.chat.data.UserProfile
import com.ripple.chat.data.UserProfileManager
import com.ripple.chat.theme.*
import com.ripple.chat.ui.components.BromeToast
import com.ripple.chat.ui.components.ExpressiveScreenHeader
import com.ripple.chat.ui.components.userProfileIconForKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ProfileScreen(
    address: String?,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val appearance = LocalBromeAppearance.current
    val targetAddress = address?.trim().orEmpty()
    val isSelfProfile = targetAddress.isBlank() || targetAddress.equals("me", ignoreCase = true)

    val userProfileState by UserProfileManager.getProfileFlow(context).collectAsState()
    val userProfile = userProfileState ?: UserProfile()

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val saved = UserProfileManager.saveAvatarPhotoFromUri(context, uri)
            BromeToast.show(context, if (saved) "Profile photo updated" else "Could not load photo")
        }
    }

    var resolvedName by remember { mutableStateOf<String?>(null) }
    var resolvedPhotoUri by remember { mutableStateOf<String?>(null) }
    var resolvedEmail by remember { mutableStateOf<String?>(null) }
    var phoneNumbers by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var emails by remember { mutableStateOf<List<String>>(emptyList()) }
    var birthday by remember { mutableStateOf<String?>(null) }
    var anniversary by remember { mutableStateOf<String?>(null) }
    var whatsappNumbers by remember { mutableStateOf<List<String>>(emptyList()) }
    var telegramInfo by remember { mutableStateOf<String?>(null) }
    var organizationInfo by remember { mutableStateOf<String?>(null) }
    var postalAddress by remember { mutableStateOf<String?>(null) }
    var nickname by remember { mutableStateOf<String?>(null) }
    var contactNote by remember { mutableStateOf<String?>(null) }
    val smsRepo = remember(context) { com.ripple.chat.data.SmsRepository(context) }
    var isBlocked by remember(targetAddress) { mutableStateOf(smsRepo.isBlocked(targetAddress)) }
    var sharedLinks by remember { mutableStateOf<List<String>>(emptyList()) }
    var showLinksDialog by remember { mutableStateOf(false) }

    LaunchedEffect(targetAddress) {
        if (isSelfProfile) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                try {
                    val contactIds = mutableSetOf<Long>()
                    val lookupUri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(targetAddress))
                    context.contentResolver.query(
                        lookupUri,
                        arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_URI, ContactsContract.PhoneLookup._ID),
                        null, null, null
                    )?.use { c ->
                        while (c.moveToNext()) {
                            if (resolvedName.isNullOrBlank()) resolvedName = c.getString(0)
                            if (resolvedPhotoUri.isNullOrBlank()) resolvedPhotoUri = c.getString(1)
                            val cid = c.getLong(2)
                            if (cid > 0L) contactIds.add(cid)
                        }
                    }

                    if (contactIds.isNotEmpty()) {
                        val idClause = contactIds.joinToString(",") { "?" }
                        val idArgs = contactIds.map { it.toString() }.toTypedArray()

                        // 1. All Phone Numbers
                        val phonesFound = mutableListOf<Pair<String, String>>()
                        val seenPhones = mutableSetOf<String>()
                        context.contentResolver.query(
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                            arrayOf(
                                ContactsContract.CommonDataKinds.Phone.NUMBER,
                                ContactsContract.CommonDataKinds.Phone.TYPE,
                                ContactsContract.CommonDataKinds.Phone.LABEL
                            ),
                            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} IN ($idClause)",
                            idArgs,
                            null
                        )?.use { pc ->
                            while (pc.moveToNext()) {
                                val num = pc.getString(0)?.trim().orEmpty()
                                val type = pc.getInt(1)
                                val customLbl = pc.getString(2)
                                if (num.isNotBlank() && seenPhones.add(num.filter { it.isDigit() || it == '+' })) {
                                    val lbl = ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, type, customLbl).toString()
                                    phonesFound.add(lbl to num)
                                }
                            }
                        }
                        phoneNumbers = phonesFound

                        // 2. All Emails
                        val emailsFound = mutableListOf<String>()
                        context.contentResolver.query(
                            ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
                            "${ContactsContract.CommonDataKinds.Email.CONTACT_ID} IN ($idClause)",
                            idArgs,
                            null
                        )?.use { ec ->
                            while (ec.moveToNext()) {
                                val em = ec.getString(0)?.trim()
                                if (!em.isNullOrBlank() && em !in emailsFound) emailsFound.add(em)
                            }
                        }
                        emails = emailsFound
                        resolvedEmail = emailsFound.firstOrNull()

                        // 3. Events (Birthday / Anniversary)
                        context.contentResolver.query(
                            ContactsContract.Data.CONTENT_URI,
                            arrayOf(
                                ContactsContract.CommonDataKinds.Event.START_DATE,
                                ContactsContract.CommonDataKinds.Event.TYPE
                            ),
                            "${ContactsContract.Data.CONTACT_ID} IN ($idClause) AND ${ContactsContract.Data.MIMETYPE} = ?",
                            idArgs + ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                            null
                        )?.use { evc ->
                            while (evc.moveToNext()) {
                                val dateStr = evc.getString(0)?.trim()
                                val evType = evc.getInt(1)
                                if (!dateStr.isNullOrBlank()) {
                                    when (evType) {
                                        ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY -> if (birthday == null) birthday = dateStr
                                        ContactsContract.CommonDataKinds.Event.TYPE_ANNIVERSARY -> if (anniversary == null) anniversary = dateStr
                                    }
                                }
                            }
                        }

                        // 4. Organization (Company + Job Title)
                        context.contentResolver.query(
                            ContactsContract.Data.CONTENT_URI,
                            arrayOf(
                                ContactsContract.CommonDataKinds.Organization.COMPANY,
                                ContactsContract.CommonDataKinds.Organization.TITLE
                            ),
                            "${ContactsContract.Data.CONTACT_ID} IN ($idClause) AND ${ContactsContract.Data.MIMETYPE} = ?",
                            idArgs + ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
                            null
                        )?.use { oc ->
                            if (oc.moveToFirst()) {
                                val company = oc.getString(0)?.trim().orEmpty()
                                val title = oc.getString(1)?.trim().orEmpty()
                                organizationInfo = listOf(title, company).filter { it.isNotEmpty() }.joinToString(" · ").ifBlank { null }
                            }
                        }

                        // 5. Postal Address
                        context.contentResolver.query(
                            ContactsContract.Data.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS),
                            "${ContactsContract.Data.CONTACT_ID} IN ($idClause) AND ${ContactsContract.Data.MIMETYPE} = ?",
                            idArgs + ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE,
                            null
                        )?.use { ac ->
                            if (ac.moveToFirst()) {
                                postalAddress = ac.getString(0)?.trim()?.takeIf { it.isNotBlank() }
                            }
                        }

                        // 6. Nickname
                        context.contentResolver.query(
                            ContactsContract.Data.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.Nickname.NAME),
                            "${ContactsContract.Data.CONTACT_ID} IN ($idClause) AND ${ContactsContract.Data.MIMETYPE} = ?",
                            idArgs + ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE,
                            null
                        )?.use { nc ->
                            if (nc.moveToFirst()) {
                                nickname = nc.getString(0)?.trim()?.takeIf { it.isNotBlank() }
                            }
                        }

                        // 7. Notes
                        context.contentResolver.query(
                            ContactsContract.Data.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.Note.NOTE),
                            "${ContactsContract.Data.CONTACT_ID} IN ($idClause) AND ${ContactsContract.Data.MIMETYPE} = ?",
                            idArgs + ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE,
                            null
                        )?.use { noc ->
                            if (noc.moveToFirst()) {
                                contactNote = noc.getString(0)?.trim()?.takeIf { it.isNotBlank() }
                            }
                        }

                        // 8. WhatsApp & Messaging App Accounts linked on this Contact
                        val waFound = mutableListOf<String>()
                        context.contentResolver.query(
                            ContactsContract.Data.CONTENT_URI,
                            arrayOf(
                                ContactsContract.Data.MIMETYPE,
                                ContactsContract.Data.DATA1,
                                ContactsContract.Data.DATA3
                            ),
                            "${ContactsContract.Data.CONTACT_ID} IN ($idClause) AND (${ContactsContract.Data.MIMETYPE} LIKE '%whatsapp%' OR ${ContactsContract.Data.MIMETYPE} LIKE '%telegram%')",
                            idArgs,
                            null
                        )?.use { mc ->
                            while (mc.moveToNext()) {
                                val mime = mc.getString(0).orEmpty()
                                val d1 = mc.getString(1).orEmpty()
                                val d3 = mc.getString(2).orEmpty()
                                if (mime.contains("whatsapp", ignoreCase = true)) {
                                    val candidate = when {
                                        d1.contains("@s.whatsapp.net") -> {
                                            val digits = d1.substringBefore("@").filter { it.isDigit() }
                                            if (digits.isNotBlank()) "+$digits" else ""
                                        }
                                        d3.any { it.isDigit() } -> {
                                            val tail = d3.filter { it.isDigit() || it == '+' }
                                            tail
                                        }
                                        else -> d1.filter { it.isDigit() || it == '+' }
                                    }
                                    if (candidate.isNotBlank() && candidate !in waFound) waFound.add(candidate)
                                } else if (mime.contains("telegram", ignoreCase = true) && telegramInfo == null) {
                                    telegramInfo = d3.ifBlank { d1 }.takeIf { it.isNotBlank() }
                                }
                            }
                        }
                        if (waFound.isEmpty()) {
                            context.contentResolver.query(
                                ContactsContract.RawContacts.CONTENT_URI,
                                arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.SYNC1),
                                "${ContactsContract.RawContacts.CONTACT_ID} IN ($idClause) AND ${ContactsContract.RawContacts.ACCOUNT_TYPE} LIKE '%whatsapp%'",
                                idArgs,
                                null
                            )?.use { rc ->
                                while (rc.moveToNext()) {
                                    val sync1 = rc.getString(1).orEmpty()
                                    val digits = sync1.substringBefore("@").filter { it.isDigit() }
                                    val num = if (digits.isNotBlank()) "+$digits" else rc.getString(0).orEmpty()
                                    if (num.isNotBlank() && num !in waFound) waFound.add(num)
                                }
                            }
                        }
                        whatsappNumbers = waFound
                    }
                } catch (_: Exception) {}
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
                try {
                    val urlRegex = Regex("https?://[^\\s]+")
                    val found = mutableListOf<String>()
                    context.contentResolver.query(
                        Telephony.Sms.CONTENT_URI,
                        arrayOf(Telephony.Sms.BODY),
                        "${Telephony.Sms.ADDRESS} LIKE ?",
                        arrayOf("%${targetAddress.takeLast(8)}%"),
                        Telephony.Sms.DEFAULT_SORT_ORDER
                    )?.use { cursor ->
                        while (cursor.moveToNext() && found.size < 30) {
                            val body = cursor.getString(0) ?: continue
                            urlRegex.findAll(body).forEach { m ->
                                if (m.value !in found) found.add(m.value)
                            }
                        }
                    }
                    sharedLinks = found
                } catch (_: Exception) {}
            }
        }
    }

    val displayName = if (isSelfProfile) {
        userProfile.displayName
    } else {
        resolvedName?.takeIf { it.isNotBlank() } ?: targetAddress.ifBlank { "Contact" }
    }
    val initial = if (isSelfProfile) userProfile.initials else (displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "?")
    val isPhoneSendable = targetAddress.isNotBlank() && !targetAddress.any { it.isLetter() }

    Box(modifier = Modifier.fillMaxSize()) {
        BromeBackground(
            design = appearance.backgroundDesign,
            seed = appearance.backgroundSeed,
            washLevel = appearance.gradientWashLevel
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ExpressiveScreenHeader(
                    eyebrow = if (isSelfProfile) "MY PROFILE" else "CONTACT PROFILE",
                    title = displayName,
                    subtitle = if (isSelfProfile) {
                        userProfile.phoneOrBio.ifBlank { userProfile.profileLink.ifBlank { "Personalize avatar, icon & link" } }
                    } else if (resolvedName != null && targetAddress.isNotBlank()) {
                        targetAddress
                    } else {
                        null
                    },
                    onBack = onBack
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Organic Flower Avatar with optional Edit Photo badge on Self Profile
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(Flower5Shape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .then(
                                if (isSelfProfile) {
                                    Modifier.clickable {
                                        pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val photoModel = if (isSelfProfile) userProfile.avatarPhotoPath else resolvedPhotoUri
                        val selfIcon = if (isSelfProfile) userProfileIconForKey(userProfile.avatarIconKey) else null
                        when {
                            !photoModel.isNullOrBlank() -> {
                                coil.compose.AsyncImage(
                                    model = photoModel,
                                    contentDescription = displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            selfIcon != null -> {
                                Icon(
                                    imageVector = selfIcon,
                                    contentDescription = displayName,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(52.dp).expressiveIconPulse(minScale = 0.94f, maxScale = 1.06f, durationMs = 2400)
                                )
                            }
                            else -> {
                                Text(
                                    text = initial,
                                    fontFamily = BricolageFontFamily,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontSize = 46.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    if (isSelfProfile) {
                        Surface(
                            onClick = {
                                pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.background),
                            modifier = Modifier.size(38.dp).pressScale()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = "Change Photo",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                if (isSelfProfile) {
                    var nameDraft by remember(userProfile.displayName) { mutableStateOf(userProfile.displayName) }
                    var bioDraft by remember(userProfile.phoneOrBio) { mutableStateOf(userProfile.phoneOrBio) }
                    var linkDraft by remember(userProfile.profileLink) { mutableStateOf(userProfile.profileLink) }

                    // Quick Action Buttons for Self Profile
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                    ) {
                        ProfileActionButton(
                            icon = Icons.Rounded.PhotoLibrary,
                            label = "Pick Photo",
                            shape = CircleShape,
                            bg = MaterialTheme.colorScheme.primaryContainer,
                            fg = MaterialTheme.colorScheme.onPrimaryContainer,
                            onClick = {
                                pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                        if (!userProfile.avatarPhotoPath.isNullOrBlank()) {
                            ProfileActionButton(
                                icon = Icons.Rounded.HideImage,
                                label = "Clear Pic",
                                shape = RoundedCornerShape(20.dp),
                                bg = MaterialTheme.colorScheme.errorContainer,
                                fg = MaterialTheme.colorScheme.onErrorContainer,
                                onClick = {
                                    UserProfileManager.clearAvatarPhoto(context)
                                    BromeToast.show(context, "Profile photo cleared")
                                }
                            )
                        }
                        ProfileActionButton(
                            icon = Icons.Rounded.OpenInNew,
                            label = "Open Link",
                            shape = ExpressiveDiagonalLeafShape,
                            bg = MaterialTheme.colorScheme.tertiaryContainer,
                            fg = MaterialTheme.colorScheme.onTertiaryContainer,
                            onClick = {
                                val raw = userProfile.profileLink.trim()
                                if (raw.isEmpty()) {
                                    BromeToast.show(context, "Add a link below first")
                                } else {
                                    val normalized = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
                                    } catch (_: Exception) {
                                        BromeToast.show(context, "Unable to open link")
                                    }
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // User Avatar Icon Selector Card
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("User Avatar Icon", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text("Used when no profile picture is selected (also shown in top bar)", fontFamily = FigtreeFontFamily, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UserProfileManager.AVAILABLE_ICON_KEYS.forEach { (key, label) ->
                                    val isSel = userProfile.avatarIconKey == key
                                    val vec = userProfileIconForKey(key)
                                    Surface(
                                        onClick = {
                                            UserProfileManager.updateProfile(context, avatarIconKey = key)
                                            BromeToast.show(context, "Avatar set to $label")
                                        },
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.width(72.dp).height(64.dp).pressScale()
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            if (vec != null) {
                                                Icon(
                                                    imageVector = vec,
                                                    contentDescription = label,
                                                    tint = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(22.dp).expressiveIconBounce(trigger = isSel)
                                                )
                                            } else {
                                                Text(
                                                    text = userProfile.initials,
                                                    fontFamily = BricolageFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 15.sp,
                                                    color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = label,
                                                fontFamily = FigtreeFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Identity & Custom Link Editor Card
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Identity & Link", fontFamily = BricolageFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            OutlinedTextField(
                                value = nameDraft,
                                onValueChange = { nameDraft = it.take(40) },
                                label = { Text("Display Name") },
                                leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = bioDraft,
                                onValueChange = { bioDraft = it.take(60) },
                                label = { Text("Phone / Status Bio") },
                                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = linkDraft,
                                onValueChange = { linkDraft = it.take(120) },
                                label = { Text("Profile Link (Website, Portfolio, UPI)") },
                                placeholder = { Text("https://example.com") },
                                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        UserProfileManager.updateProfile(
                                            context = context,
                                            displayName = nameDraft,
                                            phoneOrBio = bioDraft,
                                            profileLink = linkDraft
                                        )
                                        BromeToast.show(context, "Profile saved")
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f).height(46.dp).pressScale()
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Profile", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold)
                                }
                                if (linkDraft.isNotBlank()) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cb.setPrimaryClip(ClipData.newPlainText("Profile Link", linkDraft.trim()))
                                            BromeToast.show(context, "Link copied")
                                        },
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Link")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val mutedKeys by com.ripple.chat.data.ContactMuteManager.mutedKeys.collectAsState()
                    LaunchedEffect(context) { com.ripple.chat.data.ContactMuteManager.ensureLoaded(context) }
                    val isContactMuted = remember(mutedKeys, targetAddress) {
                        com.ripple.chat.data.ContactMuteManager.isMuted(context, targetAddress)
                    }

                    // Expressive Action Buttons for Contact Profile
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                    ) {
                        ProfileActionButton(
                            icon = Icons.AutoMirrored.Rounded.Chat,
                            label = "Chat",
                            shape = CircleShape,
                            bg = MaterialTheme.colorScheme.primaryContainer,
                            fg = MaterialTheme.colorScheme.onPrimaryContainer,
                            onClick = {
                                if (targetAddress.isNotBlank()) onOpenChat(targetAddress)
                                else onBack()
                            }
                        )
                        ProfileActionButton(
                            icon = Icons.Rounded.Phone,
                            label = "Audio",
                            shape = RoundedCornerShape(20.dp),
                            bg = MaterialTheme.colorScheme.tertiaryContainer,
                            fg = MaterialTheme.colorScheme.onTertiaryContainer,
                            onClick = {
                                if (isPhoneSendable) {
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$targetAddress")))
                                    } catch (_: Exception) {
                                        BromeToast.show(context, "Unable to open dialer")
                                    }
                                } else {
                                    BromeToast.show(context, "No phone number for this sender")
                                }
                            }
                        )
                        ProfileActionButton(
                            icon = Icons.Rounded.Videocam,
                            label = "Video",
                            shape = ExpressiveDiagonalLeafShape,
                            bg = MaterialTheme.colorScheme.secondaryContainer,
                            fg = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = {
                                if (isPhoneSendable) {
                                    try {
                                        val videoIntent = Intent("com.android.phone.Videocall").apply {
                                            data = Uri.parse("tel:$targetAddress")
                                        }
                                        context.startActivity(videoIntent)
                                    } catch (_: Exception) {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$targetAddress")))
                                        } catch (_: Exception) {
                                            BromeToast.show(context, "Video call app unavailable")
                                        }
                                    }
                                } else {
                                    BromeToast.show(context, "No phone number for video call")
                                }
                            }
                        )
                        ProfileActionButton(
                            icon = if (isContactMuted) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                            label = if (isContactMuted) "Muted" else "Mute",
                            shape = RoundedCornerShape(20.dp),
                            bg = if (isContactMuted) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            fg = if (isContactMuted) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                if (targetAddress.isNotBlank()) {
                                    val nowMuted = com.ripple.chat.data.ContactMuteManager.toggleMuted(context, targetAddress)
                                    BromeToast.show(context, if (nowMuted) "Notifications muted for this contact" else "Notifications unmuted")
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Segmented M3 Expressive Contact Details Card (Birthday, WhatsApp, Phones, Emails, Address, Notes...)
                    data class ContactInfoActionRow(
                        val icon: ImageVector,
                        val title: String,
                        val subtitle: String,
                        val onClick: () -> Unit
                    )

                    val detailRows = buildList {
                        if (phoneNumbers.isNotEmpty()) {
                            phoneNumbers.forEach { (label, num) ->
                                add(
                                    ContactInfoActionRow(
                                        icon = Icons.Rounded.Phone,
                                        title = "$label Number",
                                        subtitle = num,
                                        onClick = {
                                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cb.setPrimaryClip(ClipData.newPlainText("Phone", num))
                                            BromeToast.show(context, "Copied $num")
                                        }
                                    )
                                )
                            }
                        } else {
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.Phone,
                                    title = "Copy Number / Address",
                                    subtitle = targetAddress.ifBlank { "Brome Messages User" },
                                    onClick = {
                                        if (targetAddress.isNotBlank()) {
                                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cb.setPrimaryClip(ClipData.newPlainText("Address", targetAddress))
                                            BromeToast.show(context, "Copied $targetAddress")
                                        }
                                    }
                                )
                            )
                        }

                        whatsappNumbers.forEach { waNum ->
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.Forum,
                                    title = "WhatsApp Contact",
                                    subtitle = "$waNum · Tap to open WhatsApp chat",
                                    onClick = {
                                        val digits = waNum.filter { it.isDigit() }
                                        if (digits.isNotEmpty()) {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")))
                                            } catch (_: Exception) {
                                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cb.setPrimaryClip(ClipData.newPlainText("WhatsApp", waNum))
                                                BromeToast.show(context, "Copied WhatsApp: $waNum")
                                            }
                                        }
                                    }
                                )
                            )
                        }

                        telegramInfo?.let { tg ->
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.Send,
                                    title = "Telegram",
                                    subtitle = tg,
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Telegram", tg))
                                        BromeToast.show(context, "Copied $tg")
                                    }
                                )
                            )
                        }

                        birthday?.let { bday ->
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.Cake,
                                    title = "Birthday",
                                    subtitle = bday,
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Birthday", bday))
                                        BromeToast.show(context, "Birthday copied: $bday")
                                    }
                                )
                            )
                        }

                        anniversary?.let { anniv ->
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.Event,
                                    title = "Anniversary",
                                    subtitle = anniv,
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Anniversary", anniv))
                                        BromeToast.show(context, "Anniversary copied: $anniv")
                                    }
                                )
                            )
                        }

                        emails.forEach { email ->
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.Email,
                                    title = "Email",
                                    subtitle = email,
                                    onClick = {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")))
                                        } catch (_: Exception) {
                                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cb.setPrimaryClip(ClipData.newPlainText("Email", email))
                                            BromeToast.show(context, "Copied $email")
                                        }
                                    }
                                )
                            )
                        }

                        organizationInfo?.let { org ->
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.Business,
                                    title = "Organization",
                                    subtitle = org,
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Organization", org))
                                        BromeToast.show(context, "Copied $org")
                                    }
                                )
                            )
                        }

                        postalAddress?.let { addr ->
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.LocationOn,
                                    title = "Address",
                                    subtitle = addr,
                                    onClick = {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(addr)}")))
                                        } catch (_: Exception) {
                                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cb.setPrimaryClip(ClipData.newPlainText("Address", addr))
                                            BromeToast.show(context, "Copied address")
                                        }
                                    }
                                )
                            )
                        }

                        nickname?.let { nick ->
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.AlternateEmail,
                                    title = "Nickname",
                                    subtitle = nick,
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Nickname", nick))
                                        BromeToast.show(context, "Copied $nick")
                                    }
                                )
                            )
                        }

                        contactNote?.let { note ->
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.Description,
                                    title = "Contact Notes",
                                    subtitle = note,
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Note", note))
                                        BromeToast.show(context, "Copied note")
                                    }
                                )
                            )
                        }

                        val linksCountLabel = if (sharedLinks.isEmpty()) "None found" else "${sharedLinks.size} links shared"
                        add(
                            ContactInfoActionRow(
                                icon = Icons.Rounded.Link,
                                title = "Shared Links",
                                subtitle = linksCountLabel,
                                onClick = { showLinksDialog = true }
                            )
                        )

                        val saveContactLabel = if (resolvedName != null) "View in Contacts" else "Add to Contacts"
                        add(
                            ContactInfoActionRow(
                                icon = Icons.Rounded.PersonAdd,
                                title = saveContactLabel,
                                subtitle = resolvedEmail ?: "Open system contacts sheet",
                                onClick = {
                                    try {
                                        val insertIntent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                                            type = ContactsContract.RawContacts.CONTENT_TYPE
                                            if (targetAddress.isNotBlank()) {
                                                putExtra(ContactsContract.Intents.Insert.PHONE, targetAddress)
                                            }
                                        }
                                        context.startActivity(insertIntent)
                                    } catch (_: Exception) {
                                        BromeToast.show(context, "Contacts app unavailable")
                                    }
                                }
                            )
                        )

                        if (targetAddress.isNotBlank()) {
                            val blockTitle = if (isBlocked) "Unblock Sender" else "Block Sender"
                            val blockSub = if (isBlocked) "Blocked · Future messages go to Spam" else "Move future messages from this sender to Spam"
                            add(
                                ContactInfoActionRow(
                                    icon = Icons.Rounded.Block,
                                    title = blockTitle,
                                    subtitle = blockSub,
                                    onClick = {
                                        if (isBlocked) {
                                            smsRepo.unblockAddress(targetAddress)
                                            isBlocked = false
                                            BromeToast.show(context, "Unblocked $targetAddress")
                                        } else {
                                            smsRepo.blockAddress(targetAddress)
                                            isBlocked = true
                                            BromeToast.show(context, "Blocked $targetAddress")
                                        }
                                        context.sendBroadcast(Intent("com.ripple.chat.NEW_SMS").apply { setPackage(context.packageName) })
                                    }
                                )
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        detailRows.forEachIndexed { idx, item ->
                            Surface(
                                shape = expressiveGroupedShape(idx, detailRows.size, outerRadius = 28.dp, innerRadius = 8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ProfileRow(
                                    icon = item.icon,
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    onClick = item.onClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLinksDialog) {
        AlertDialog(
            onDismissRequest = { showLinksDialog = false },
            title = { Text("Shared Links") },
            text = {
                if (sharedLinks.isEmpty()) {
                    Text("No links found in SMS messages with this contact.")
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sharedLinks.forEach { link ->
                            Text(
                                text = link,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                        } catch (_: Exception) {}
                                    }
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLinksDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun ProfileActionButton(
    icon: ImageVector,
    label: String,
    shape: Shape = Cookie8Shape,
    bg: Color = MaterialTheme.colorScheme.primaryContainer,
    fg: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: () -> Unit = {}
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pressScale().clickable { onClick() }
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(shape).background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            fontFamily = FigtreeFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun ProfileRow(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                title,
                fontFamily = BricolageFontFamily,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    subtitle,
                    fontFamily = FigtreeFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        }
    }
}
