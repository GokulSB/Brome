package com.ripple.chat.ui.contacts

import com.ripple.chat.ui.components.BromeHeaderContainer
import com.ripple.chat.ui.components.BromeBodyContainer
import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ripple.chat.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ripple.chat.theme.*
import com.ripple.chat.ui.components.VariantBShapedAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ContactItem(
    val id: Long,
    val name: String,
    val number: String,
    val photoUri: String? = null,
    val isFavorite: Boolean = false,
    val accountTypes: Set<String> = emptySet()
)

class ContactsViewModel(application: Application) : AndroidViewModel(application) {
    private val _contacts = MutableStateFlow<List<ContactItem>>(emptyList())
    val contacts: StateFlow<List<ContactItem>> = _contacts.asStateFlow()

    private val _favorites = MutableStateFlow<List<ContactItem>>(emptyList())
    val favorites: StateFlow<List<ContactItem>> = _favorites.asStateFlow()

    fun toggleFavorite(contactId: Long) {
        val prefs = getApplication<Application>().getSharedPreferences("ripplechat_favorites", Context.MODE_PRIVATE)
        val favs = prefs.getStringSet("favs", emptySet())?.toMutableSet() ?: mutableSetOf()
        val idStr = contactId.toString()
        if (favs.contains(idStr)) favs.remove(idStr) else favs.add(idStr)
        prefs.edit().putStringSet("favs", favs).apply()
        loadContacts()
    }

    fun loadContacts() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                val context = getApplication<Application>()
                val accountTypesMap = mutableMapOf<Long, MutableSet<String>>()
                try {
                    val rawUri = ContactsContract.RawContacts.CONTENT_URI
                    val rawProj = arrayOf(
                        ContactsContract.RawContacts.CONTACT_ID,
                        ContactsContract.RawContacts.ACCOUNT_TYPE
                    )
                    context.contentResolver.query(rawUri, rawProj, null, null, null)?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                        val typeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                        while (cursor.moveToNext()) {
                            val contactId = cursor.getLong(idIdx)
                            val type = cursor.getString(typeIdx) ?: "phone"
                            val types = accountTypesMap.getOrPut(contactId) { mutableSetOf() }
                            types.add(type.lowercase())
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                val result = mutableListOf<ContactItem>()
                val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone._ID,
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                )

                val prefs = context.getSharedPreferences("ripplechat_favorites", Context.MODE_PRIVATE)
                val favs = prefs.getStringSet("favs", emptySet()) ?: emptySet()

                try {
                    context.contentResolver.query(uri, projection, null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                        val contactIdIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                        val thumbIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                        while (cursor.moveToNext()) {
                            val photoStr = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                            val thumbStr = if (thumbIdx >= 0) cursor.getString(thumbIdx) else null
                            val resolvedPhoto = photoStr ?: thumbStr

                            result.add(
                                ContactItem(
                                    id = cursor.getLong(idIdx),
                                    name = cursor.getString(nameIdx) ?: "Unknown",
                                    number = cursor.getString(numberIdx) ?: "",
                                    photoUri = resolvedPhoto,
                                    isFavorite = favs.contains(cursor.getLong(idIdx).toString()),
                                    accountTypes = accountTypesMap[cursor.getLong(contactIdIdx)] ?: emptySet()
                                )
                            )
                        }
                    }
                } catch (e: Exception) { e.printStackTrace() }

                result.distinctBy { it.number.replace(Regex("[^0-9+]"), "") }
            }
            _contacts.value = list
            _favorites.value = list.filter { it.isFavorite }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    onNavigateToChat: (String, String?, String?, String?) -> Unit,
    viewModel: ContactsViewModel = viewModel()
) {
    val context = LocalContext.current
    val contacts by viewModel.contacts.collectAsState()
    var searchQuery by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
        if (isGranted) viewModel.loadContacts()
    }

    LaunchedEffect(hasPermission) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        } else {
            viewModel.loadContacts()
        }
    }

    val filteredContacts = remember(contacts, searchQuery) {
        if (searchQuery.isBlank()) contacts else {
            contacts.filter {
                it.name.contains(searchQuery, ignoreCase = true) || it.number.contains(searchQuery)
            }
        }
    }

    val frequentContacts = remember(contacts) { contacts.take(5) }
    val alphabet = remember { ('A'..'Z').toList() }

    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(modifier = Modifier.height(10.dp))

            com.ripple.chat.ui.components.ExpressiveScreenHeader(
                eyebrow = "DIRECTORY",
                title = stringResource(R.string.contacts_title),
                actions = {
                    com.ripple.chat.ui.components.BromeHeaderIconButton(
                        onClick = {
                            try {
                                val insertIntent = android.content.Intent(android.content.Intent.ACTION_INSERT).apply {
                                    type = android.provider.ContactsContract.Contacts.CONTENT_TYPE
                                }
                                context.startActivity(insertIntent)
                            } catch (_: Exception) {}
                        },
                        icon = Icons.Rounded.PersonAdd,
                        contentDescription = "Add Contact"
                    )
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Search Pill (48dp)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                "Search contacts",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                fontFamily = FigtreeFontFamily,
                                fontSize = 14.sp
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontFamily = FigtreeFontFamily,
                                fontSize = 14.sp
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!hasPermission) {
                // Permission Card
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Contacts Permission Required",
                            fontFamily = BricolageFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Brome needs permission to display your contacts and start conversations easily.",
                            fontFamily = FigtreeFontFamily,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                            shape = CircleShape,
                            modifier = Modifier.height(48.dp).pressScale()
                        ) {
                            Text("Allow", fontFamily = FigtreeFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Column(modifier = Modifier.weight(1f)) {
                        // FREQUENT Row
                        if (frequentContacts.isNotEmpty() && searchQuery.isBlank()) {
                            Text(
                                text = "FREQUENT",
                                fontFamily = FigtreeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
                            )

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.padding(bottom = 16.dp)
                            ) {
                                items(frequentContacts, key = { "freq_${it.id}" }) { contact ->
                                    val firstName = contact.name.split(" ").firstOrNull() ?: contact.name

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(62.dp)
                                            .clickable {
                                                val clean = com.ripple.chat.utils.MessageParser.cleanAddress(contact.number) ?: contact.number
                                                val threadId = try { android.provider.Telephony.Threads.getOrCreateThreadId(context, clean) } catch (_: Exception) { -1L }
                                                val targetId = if (threadId > 0) threadId.toString() else clean
                                                onNavigateToChat(targetId, clean, contact.name, contact.photoUri)
                                            }
                                            .pressScale()
                                    ) {
                                        VariantBShapedAvatar(
                                            name = contact.name,
                                            photoUri = contact.photoUri,
                                            size = 56.dp
                                        )
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(
                                            text = firstName,
                                            fontSize = 12.sp,
                                            fontFamily = FigtreeFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "ALL CONTACTS",
                            fontFamily = FigtreeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                        )

                        // ALL CONTACTS Segmented M3 Expressive List
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            itemsIndexed(filteredContacts, key = { _, c -> c.id }) { index, contact ->
                                val maskedNumber = maskPhoneNumber(contact.number)
                                val avatarShape = when (index % 4) {
                                    0 -> CircleShape
                                    1 -> RoundedCornerShape(18.dp)
                                    2 -> ExpressiveDiagonalLeafShape
                                    else -> ExpressiveOrganicEggShape
                                }
                                val (avBg, avFg) = when (index % 3) {
                                    0 -> Pair(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                    1 -> Pair(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                                    else -> Pair(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                }

                                val scrollAnim = LocalBromeAppearance.current.listScrollAnimation
                                Surface(
                                    onClick = {
                                        val clean = com.ripple.chat.utils.MessageParser.cleanAddress(contact.number) ?: contact.number
                                        val threadId = try { android.provider.Telephony.Threads.getOrCreateThreadId(context, clean) } catch (_: Exception) { -1L }
                                        val targetId = if (threadId > 0) threadId.toString() else clean
                                        onNavigateToChat(targetId, clean, contact.name, contact.photoUri)
                                    },
                                    shape = expressiveGroupedShape(index, filteredContacts.size, outerRadius = 28.dp, innerRadius = 8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 76.dp)
                                        .expressiveListScrollTransform(listState, contact.id, scrollAnim)
                                        .then(expressiveItemMotion(scrollAnim))
                                        .pressScale()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(avatarShape)
                                                .background(avBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!contact.photoUri.isNullOrBlank()) {
                                                coil.compose.AsyncImage(
                                                    model = contact.photoUri,
                                                    contentDescription = contact.name,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                )
                                            } else {
                                                Text(
                                                    text = contact.name.trim().firstOrNull()?.uppercase() ?: "?",
                                                    fontFamily = BricolageFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 19.sp,
                                                    color = avFg
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(14.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = contact.name,
                                                fontFamily = BricolageFontFamily,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 16.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = maskedNumber,
                                                fontFamily = FigtreeFontFamily,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Surface(
                                            onClick = {
                                                val clean = com.ripple.chat.utils.MessageParser.cleanAddress(contact.number) ?: contact.number
                                                val threadId = try { android.provider.Telephony.Threads.getOrCreateThreadId(context, clean) } catch (_: Exception) { -1L }
                                                val targetId = if (threadId > 0) threadId.toString() else clean
                                                onNavigateToChat(targetId, clean, contact.name, contact.photoUri)
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(44.dp).pressScale()
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.Message,
                                                    contentDescription = "Message",
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .expressiveIconPulse(minScale = 0.94f, maxScale = 1.06f, durationMs = 2600)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // A-Z Fast Scroll Rail
                    Column(
                        modifier = Modifier
                            .width(20.dp)
                            .fillMaxHeight()
                            .padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        alphabet.forEach { letter ->
                            Text(
                                text = letter.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clickable {
                                        val idx = filteredContacts.indexOfFirst {
                                            it.name.startsWith(letter, ignoreCase = true)
                                        }
                                        if (idx != -1) {
                                            coroutineScope.launch { listState.scrollToItem(idx) }
                                        }
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun maskPhoneNumber(num: String): String {
    val clean = num.trim()
    if (clean.length < 7) return clean
    val start = clean.take(3)
    val end = clean.takeLast(2)
    return "$start•• ••$end"
}
