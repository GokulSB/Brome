package com.ripple.chat.ui.chat

import com.ripple.chat.ui.components.BromeHeaderIconButton
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ripple.chat.ui.contacts.ContactItem
import com.ripple.chat.ui.contacts.ContactsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageScreen(
    onNavigateToChat: (String, String?, String?, String?, String?) -> Unit,
    onBack: () -> Unit,
    viewModel: ContactsViewModel = viewModel()
) {
    val context = LocalContext.current
    val contacts by viewModel.contacts.collectAsState()
    
    var searchQuery by remember { mutableStateOf("") }
    val selectedContacts = remember { mutableStateListOf<ContactItem>() }
    var selectedTab by remember { mutableStateOf("All") }

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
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

    val filteredContacts = remember(contacts, searchQuery, selectedTab) {
        val tabFiltered = when(selectedTab) {
            "Phone" -> contacts.filter { it.accountTypes.any { t -> t.contains("phone") || t.contains("device") || t == "null" } }
            "SIM" -> contacts.filter { it.accountTypes.any { t -> t.contains("sim") } }
            "WhatsApp" -> contacts.filter { it.accountTypes.any { t -> t.contains("whatsapp") } }
            "Email" -> contacts.filter { it.accountTypes.any { t -> t.contains("google") || t.contains("email") } }
            else -> contacts
        }
        
        if (searchQuery.isBlank()) tabFiltered else {
            tabFiltered.filter { 
                it.name.contains(searchQuery, ignoreCase = true) || 
                it.number.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    val newMsgAppearance = com.ripple.chat.theme.LocalBromeAppearance.current
    Box(modifier = Modifier.fillMaxSize()) {
        com.ripple.chat.theme.BromeBackground(
            design = newMsgAppearance.backgroundDesign,
            seed = newMsgAppearance.backgroundSeed,
            washLevel = newMsgAppearance.gradientWashLevel
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                com.ripple.chat.ui.components.ExpressiveScreenHeader(
                    eyebrow = "COMPOSE",
                    title = "New Message",
                    onBack = onBack
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Search Pill (48dp)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(48.dp)
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = com.ripple.chat.theme.FigtreeFontFamily,
                        fontSize = 15.sp
                    ),
                    singleLine = true,
                    decorationBox = { innerTextField ->
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        "Search contacts or numbers...",
                                        fontFamily = com.ripple.chat.theme.FigtreeFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                        fontSize = 15.sp
                                    )
                                }
                                innerTextField()
                            }
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Filter chips row below search
            val isDarkTheme = com.ripple.chat.theme.LocalIsDarkTheme.current
            val inactiveBadgeBg = if (isDarkTheme) com.ripple.chat.theme.ChipMutedBgDark else MaterialTheme.colorScheme.surfaceContainerHighest
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    Triple("All", Icons.Rounded.Contacts, contacts.size),
                    Triple("Phone", Icons.Rounded.Phone, contacts.count { it.accountTypes.any { t -> t.contains("phone") || t.contains("device") || t == "null" } }),
                    Triple("SIM", Icons.Rounded.SimCard, contacts.count { it.accountTypes.any { t -> t.contains("sim") } }),
                    Triple("WhatsApp", Icons.Rounded.Chat, contacts.count { it.accountTypes.any { t -> t.contains("whatsapp") } }),
                    Triple("Email", Icons.Rounded.Email, contacts.count { it.accountTypes.any { t -> t.contains("google") || t.contains("email") } })
                )
                items(tabs) { (label, icon, count) ->
                    val isSelected = selectedTab == label
                    Surface(
                        onClick = { selectedTab = label },
                        shape = CircleShape,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.height(40.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                icon,
                                contentDescription = label,
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = label,
                                fontFamily = com.ripple.chat.theme.FigtreeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary
                            )
                            if (count > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else inactiveBadgeBg,
                                    modifier = Modifier.height(20.dp).defaultMinSize(minWidth = 20.dp)
                                ) {
                                    Box(modifier = Modifier.padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = count.toString(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) {
                                                if (isDarkTheme) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                            } else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selected contacts chips
            if (selectedContacts.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(selectedContacts) { contact ->
                        InputChip(
                            selected = true,
                            onClick = { selectedContacts.remove(contact) },
                            label = { Text(contact.name, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                            trailingIcon = {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                            },
                            shape = CircleShape,
                            colors = InputChipDefaults.inputChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Contacts list (Segmented M3 Expressive Cards)
            if (hasPermission) {
                val typedDigits = searchQuery.filter { it.isDigit() || it == '+' }
                val canAddTypedNumber = typedDigits.count { it.isDigit() } >= 5 &&
                    selectedContacts.none { it.number.filter { ch -> ch.isDigit() } == typedDigits.filter { ch -> ch.isDigit() } } &&
                    filteredContacts.none { it.number.filter { ch -> ch.isDigit() } == typedDigits.filter { ch -> ch.isDigit() } }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp, start = 16.dp, end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (canAddTypedNumber) {
                        item(key = "manual_recipient_$typedDigits") {
                            Surface(
                                onClick = {
                                    selectedContacts.add(
                                        ContactItem(
                                            id = -System.currentTimeMillis(),
                                            name = typedDigits,
                                            number = typedDigits,
                                            photoUri = null,
                                            accountTypes = setOf("manual")
                                        )
                                    )
                                    searchQuery = ""
                                },
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Add \"$typedDigits\"",
                                            fontFamily = com.ripple.chat.theme.BricolageFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = if (selectedContacts.isNotEmpty()) "Add recipient to group chat" else "Send message to this number",
                                            fontFamily = com.ripple.chat.theme.FigtreeFontFamily,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                    Icon(Icons.Rounded.AddCircle, contentDescription = "Add", tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                            }
                        }
                    }
                    items(filteredContacts.size, key = { idx -> filteredContacts[idx].id }) { index ->
                        val contact = filteredContacts[index]
                        val isSelected = selectedContacts.contains(contact)
                        val avatarShape = when (index % 4) {
                            0 -> CircleShape
                            1 -> RoundedCornerShape(16.dp)
                            2 -> com.ripple.chat.theme.ExpressiveDiagonalLeafShape
                            else -> com.ripple.chat.theme.ExpressiveOrganicEggShape
                        }
                        Surface(
                            shape = com.ripple.chat.theme.expressiveGroupedShape(index, filteredContacts.size, outerRadius = 28.dp, innerRadius = 8.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isSelected) selectedContacts.remove(contact)
                                    else selectedContacts.add(contact)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!contact.photoUri.isNullOrEmpty()) {
                                    coil.compose.AsyncImage(
                                        model = android.net.Uri.parse(contact.photoUri),
                                        contentDescription = contact.name,
                                        modifier = Modifier.size(48.dp).clip(avatarShape),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(avatarShape)
                                            .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = contact.name.firstOrNull()?.uppercase() ?: "?",
                                            fontFamily = com.ripple.chat.theme.BricolageFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 18.sp,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.name,
                                        fontFamily = com.ripple.chat.theme.BricolageFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = contact.number,
                                        fontFamily = com.ripple.chat.theme.FigtreeFontFamily,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Select",
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Permission required to read Contacts",
                        fontFamily = com.ripple.chat.theme.FigtreeFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Gold Squircle FAB / Group Start Pill
        if (selectedContacts.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = {
                    val numbers = selectedContacts.mapNotNull {
                        com.ripple.chat.utils.MessageParser.cleanAddress(it.number)
                    }.distinct()
                    val numbersStr = numbers.joinToString(",")
                    val contactName = if (selectedContacts.size == 1) selectedContacts.first().name else selectedContacts.joinToString(", ") { it.name }
                    val photoUri = if (selectedContacts.size == 1) selectedContacts.first().photoUri else null
                    val threadId = try {
                        android.provider.Telephony.Threads.getOrCreateThreadId(context, numbers.toSet())
                    } catch (e: Exception) {
                        -1L
                    }
                    val targetChatId = if (threadId > 0) threadId.toString() else numbersStr
                    onNavigateToChat(targetChatId, numbersStr, "PERSONAL", contactName, photoUri)
                },
                icon = {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Start Chat")
                },
                text = {
                    Text(
                        text = if (selectedContacts.size > 1) "Group (${selectedContacts.size})" else "Start Chat",
                        fontFamily = com.ripple.chat.theme.BricolageFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    )
                },
                shape = com.ripple.chat.theme.ExpressiveFabShape,
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(24.dp)
            )
        }
    }
}

@Composable
fun FilterRailItem(icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int, isActive: Boolean, onClick: () -> Unit, activeTint: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.size(42.dp).background(if (isActive) activeTint.copy(alpha = 0.2f) else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = if (isActive) activeTint else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        }
        if (count > 0) {
            Text(count.toString(), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
        }
    }
}
