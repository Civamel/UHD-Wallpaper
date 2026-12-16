package com.civamel.ultrahdwallpaper

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

private data class MoreAppItem(
    val documentId: String,
    val name: String,
    val description: String,
    val packageId: String,
    val logoUrl: String,
    val rating: String,
    val size: String,
    val order: Long
)

private data class MoreAppsState(
    val items: List<MoreAppItem> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null
)

private val playGreen = Color(0xFF00B94F)
private val moreAppsFrameTop = Color(0xFF702A3A)
private val moreAppsFrameBottom = Color(0xFF702A3A)
private val moreAppsCloseYellow = Color(0xFFFFD54F)
private val moreAppsCloseShape = RoundedCornerShape(7.dp)
private val playBlue = Color(0xFF1769D2)
private val playTitle = Color(0xFF101010)
private val playDescription = Color(0xFF294579)
private val playPill = Color(0xFFE9ECEF)

@Composable
fun MoreAppsSection(languageIndex: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val playStoreLogo = remember(context) {
        runCatching {
            context.assets.open("Logo-Play-Store.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        }.getOrNull()
    }
    val firestoreResult = remember(context) {
        runCatching {
            val config = context.assets.open("firebase-moreapp-civamel.json")
                .bufferedReader()
                .use { org.json.JSONObject(it.readText()) }
            val projectInfo = config.getJSONObject("project_info")
            val clientInfo = config.getJSONArray("client")
                .getJSONObject(0)
                .getJSONObject("client_info")
            val apiKey = config.getJSONArray("client")
                .getJSONObject(0)
                .getJSONArray("api_key")
                .getJSONObject(0)
                .getString("current_key")
            val options = FirebaseOptions.Builder()
                .setApplicationId(clientInfo.getString("mobilesdk_app_id"))
                .setApiKey(apiKey)
                .setProjectId(projectInfo.getString("project_id"))
                .setGcmSenderId(projectInfo.getString("project_number"))
                .setStorageBucket(projectInfo.optString("storage_bucket").takeIf { it.isNotBlank() })
                .build()
            val secondaryApp = FirebaseApp.getApps(context)
                .firstOrNull { it.name == "MoreAppCivamel" }
                ?: FirebaseApp.initializeApp(context, options, "MoreAppCivamel")
            FirebaseFirestore.getInstance(secondaryApp)
        }
    }
    val firestore = firestoreResult.getOrNull()
    var retryCount by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf(MoreAppsState()) }

    DisposableEffect(firestore, retryCount) {
        state = MoreAppsState(loading = true)
        if (firestore == null) {
            state = MoreAppsState(
                loading = false,
                error = firestoreResult.exceptionOrNull()?.localizedMessage ?: "Firebase More Apps tidak dapat diinisialisasi."
            )
            onDispose { }
        } else {
            val registration = firestore.collection("apps").addSnapshotListener { snapshot, listenerError ->
                when {
                    listenerError != null -> {
                        android.util.Log.e("UltraHDMoreApps", "Firestore apps listener failed", listenerError)
                        state = MoreAppsState(loading = false, error = listenerError.localizedMessage ?: "Tidak dapat membaca daftar aplikasi.")
                    }
                    snapshot == null -> state = MoreAppsState(loading = false, error = "Firebase tidak mengirim data. Periksa koneksi internet.")
                    snapshot.metadata.isFromCache && snapshot.isEmpty -> {
                        android.util.Log.d("FlexNoteMoreApps", "Empty cached snapshot; waiting for server data")
                    }
                    else -> {
                        val items = snapshot.documents.map { document ->
                            val name = document.getString("name")?.takeIf { it.isNotBlank() }
                                ?: document.getString("title")?.takeIf { it.isNotBlank() }
                                ?: document.id
                            val packageId = document.getString("packageId")
                                ?: document.getString("package_id")
                                ?: ""
                            val ratingValue = document.get("rating")
                            val sizeValue = document.get("size") ?: document.get("appSize") ?: document.get("app_size")
                            MoreAppItem(
                                documentId = document.id,
                                name = name,
                                description = document.getString("description").orEmpty(),
                                packageId = packageId,
                                logoUrl = document.getString("logoUrl") ?: document.getString("logo_url").orEmpty(),
                                rating = ratingValue?.toString()?.takeIf { it.isNotBlank() }.orEmpty(),
                                size = sizeValue?.toString()?.takeIf { it.isNotBlank() }.orEmpty(),
                                order = document.getLong("order") ?: Long.MAX_VALUE
                            )
                        }.sortedWith(compareBy<MoreAppItem> { it.order }.thenBy { it.name.lowercase() })
                        state = MoreAppsState(items = items, loading = false)
                        android.util.Log.d("FlexNoteMoreApps", "Firestore project=moreapp-civamel collection=apps documents=${snapshot.size()} fromCache=${snapshot.metadata.isFromCache}")
                    }
                }
            }
            onDispose { registration.remove() }
        }
    }

    LaunchedEffect(retryCount) {
        delay(20_000L)
        if (state.loading) {
            state = MoreAppsState(
                loading = false,
                error = "Belum menerima jawaban Firestore. Periksa project moreapp-civamel, database (default), koleksi apps, lalu coba lagi."
            )
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
            .clip(RoundedCornerShape(30.dp))
            .background(Brush.verticalGradient(listOf(moreAppsFrameTop, moreAppsFrameBottom)))
            .padding(7.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(55.dp)
                    .background(moreAppsFrameTop).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (playStoreLogo != null) {
                    Image(
                        bitmap = playStoreLogo,
                        contentDescription = "Google Play Store",
                        modifier = Modifier.size(44.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Icon(Icons.Default.Apps, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                }
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.width(2.dp).height(42.dp).background(Color.White.copy(alpha = 0.95f)))
                Spacer(Modifier.width(12.dp))
                Text(
                    "Get On Play Store",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 23.dp, bottomEnd = 23.dp))
                    .background(Color.White)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 54.dp)
            ) {
                when {
                    state.loading -> Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = playGreen)
                        Text("Memuat aplikasi...", color = Color(0xFF555555), fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
                    }
                    state.error != null -> Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Tidak dapat memuat aplikasi", color = playTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(state.error.orEmpty(), color = Color(0xFF666666), fontSize = 12.sp)
                        TextButton(onClick = { retryCount++ }) { Text("Coba Lagi", color = playGreen) }
                    }
                    state.items.isEmpty() -> Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Apps, contentDescription = null, tint = playGreen, modifier = Modifier.size(30.dp))
                        Text("Belum ada aplikasi yang ditambahkan", color = playTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Belum ada dokumen aplikasi yang terbaca dari Firebase.", color = Color(0xFF666666), fontSize = 12.sp)
                        TextButton(onClick = { retryCount++ }) { Text("Muat Ulang", color = playGreen) }
                    }
                    else -> {
                        state.items.forEachIndexed { index, app ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(13.dp))
                                        .background(Color(0xFFF2F2F2)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (app.logoUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = app.logoUrl,
                                            contentDescription = app.name,
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(13.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(Icons.Default.Apps, contentDescription = null, tint = Color(0xFF777777), modifier = Modifier.size(26.dp))
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        app.name,
                                        color = playTitle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (app.description.isNotBlank()) {
                                        Text(
                                            app.description,
                                            color = playDescription,
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                    if (app.rating.isNotBlank() || app.size.isNotBlank()) {
                                        Row(
                                            modifier = Modifier.padding(top = 5.dp),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (app.rating.isNotBlank()) {
                                                Row(
                                                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(playPill)
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(app.rating.replace('.', ','), color = Color(0xFF111111), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                                    Spacer(Modifier.width(4.dp))
                                                    Icon(Icons.Default.Star, contentDescription = "Rating", tint = playBlue, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                            if (app.size.isNotBlank()) {
                                                Text(
                                                    app.size,
                                                    color = Color(0xFF111111),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(playPill)
                                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.width(7.dp))
                                Box(
                                    modifier = Modifier.width(72.dp).height(34.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable {
                                            if (app.packageId.isNotBlank()) {
                                                val url = "https://play.google.com/store/apps/details?id=${app.packageId}"
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                            }
                                        }
                                        .background(playGreen)
                                        .border(1.dp, Color(0xFF00A943), RoundedCornerShape(7.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "Install",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                    )
                                }
                            }
                            if (index < state.items.lastIndex) {
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 10.dp)
                .width(94.dp).height(32.dp)
                .shadow(4.dp, moreAppsCloseShape)
                .clip(moreAppsCloseShape)
                .background(moreAppsCloseYellow)
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Text("CLOSE", color = Color(0xFF111111), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
