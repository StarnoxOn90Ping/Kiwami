package nox.kiwami.home

import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import nox.kiwami.R
import nox.kiwami.connections.anilist.Anilist
import nox.kiwami.connections.anilist.AnilistSearch.SearchType
import nox.kiwami.connections.anilist.AnilistSearch.SearchType.Companion.toAnilistString
import nox.kiwami.connections.mal.MalProfile
import nox.kiwami.connections.sync.MalSyncWorker
import nox.kiwami.connections.tracking.TrackerAccounts
import nox.kiwami.incognitoNotification
import nox.kiwami.media.MediaCardActions
import nox.kiwami.media.SearchActivity
import nox.kiwami.media.cardBold
import nox.kiwami.media.cardSemi
import nox.kiwami.navBarHeight
import nox.kiwami.profile.activity.FeedActivity
import nox.kiwami.profile.notification.NotificationActivity
import nox.kiwami.settings.ExtensionsActivity
import nox.kiwami.settings.SettingsActivity
import nox.kiwami.settings.TrackersSheetFragment
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.settings.saving.PrefName
import nox.kiwami.toast
import nox.kiwami.ui.components.KiwamiSwitch
import nox.kiwami.ui.theme.Kiwami

internal enum class HomeMenu { SEARCH, PROFILE }

private typealias Choose = (() -> Unit) -> Unit

@Composable
internal fun FragmentActivity.QuickPanel(
    layer: HomeLayer, home: HomeHeaderState?, maxPanelHeight: Dp, handle: Modifier,
    dismiss: () -> Unit, choose: (() -> Unit) -> Unit
) {
    val colors = Kiwami.colors
    val panelDensity = androidx.compose.ui.platform.LocalDensity.current
    val panelRim = rememberPanelRim()
    val inset = with(panelDensity) { navBarHeight.toDp() }
    val tint = remember(colors) {
        Brush.verticalGradient(listOf(colors.primary.copy(alpha = .14f), colors.primary.copy(alpha = 0f)))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = layer.progress }
            .background(colors.background.copy(alpha = .55f))
            .clickable(interactionSource = null, indication = null,
                onClickLabel = stringResource(R.string.close), onClick = dismiss))
        Box(Modifier.fillMaxWidth().heightIn(max = maxPanelHeight).onSizeChanged {
            layer.travelPx = (it.height - navBarHeight - with(panelDensity) { 89.dp.roundToPx() }).coerceAtLeast(1).toFloat()
        }.graphicsLayer {
            shape = panelRim
            clip = true
            translationY = layer.offsetPx
        }.background(colors.surface)) {
            Spacer(Modifier.fillMaxWidth().height(96.dp).background(tint))
            Column(Modifier.fillMaxWidth().padding(top = PanelHandleHeight, bottom = inset)
                .graphicsLayer {
                    alpha = layer.surfaceProgress
                    translationY = (1f - layer.reveal) * 16.dp.toPx()
                }.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (layer.menu == HomeMenu.SEARCH) {
                    Text(stringResource(R.string.search), Modifier.padding(bottom = 12.dp),
                        fontSize = 20.sp, fontFamily = cardBold, color = colors.onSurface)
                    fun search(type: SearchType) = choose {
                        startActivity(Intent(this@QuickPanel, SearchActivity::class.java)
                            .putExtra("type", type.toAnilistString()))
                    }
                    MenuRow(R.string.anime, R.drawable.ic_round_video_library_24) { search(SearchType.ANIME) }
                    MenuRow(R.string.manga, R.drawable.ic_round_import_contacts_24) { search(SearchType.MANGA) }
                    MenuRow(R.string.users, R.drawable.ic_round_person_24) { search(SearchType.USER) }
                    MenuRow(R.string.characters, R.drawable.ic_round_animation_24) { search(SearchType.CHARACTER) }
                    MenuRow(R.string.staff, R.drawable.ic_round_edit_note_24) { search(SearchType.STAFF) }
                    MenuRow(R.string.studios, R.drawable.ic_round_movie_filter_24) { search(SearchType.STUDIO) }
                } else {
                    ProfileMenu(home, choose)
                }
            }
            Box(handle)
        }
    }
}

@Composable
private fun MenuRow(label: Int, icon: Int, action: () -> Unit) {
    val colors = Kiwami.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = action)
        .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(painterResource(icon), null, Modifier.size(36.dp)
            .background(colors.iconTile, RoundedCornerShape(12.dp)).padding(8.dp), tint = colors.primary)
        Text(stringResource(label), Modifier.weight(1f), fontSize = 15.sp, fontFamily = cardSemi, color = colors.onSurface)
        Icon(painterResource(R.drawable.ic_round_arrow_forward_ios_24), null,
            Modifier.size(14.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun FragmentActivity.ProfileMenu(home: HomeHeaderState?, choose: Choose) {
    val host = this
    val colors = Kiwami.colors
    val cards = remember(host) { MediaCardActions(host, 0) }
    val ani = TrackerAccounts.anilistConnected
    val mal = TrackerAccounts.malConnected
    val guest = !ani && !mal
    val service = when {
        ani && mal -> R.string.service_both
        ani -> R.string.service_anilist
        mal -> R.string.mal_title
        else -> R.string.guest_sub
    }
    fun login() = choose { LoginSheetFragment.newInstance(false).show(supportFragmentManager, "login_sheet") }
    fun launch(target: Class<*>) = choose { startActivity(Intent(host, target)) }

    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.card)) {
        val picture = home?.avatar ?: if (ani) Anilist.avatar else if (mal) MalProfile.picture else null
        val bg = home?.banner ?: Anilist.bg.takeIf { ani }
        val blur = bg == null && mal && !ani
        val banner = rememberHomeBitmap(cards, if (blur) picture else bg, if (blur) 100.dp else maxWidth,
            106.dp, home?.bannerVersion ?: 0L, blurred = blur, deferMillis = 80L)
        HomeImage(banner, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
            colors.surface.copy(alpha = .9f), colors.surface.copy(alpha = .68f)))))
        Row(Modifier.fillMaxWidth().heightIn(min = 106.dp).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val avatar = rememberHomeBitmap(cards, picture, 60.dp, 60.dp, home?.avatarVersion ?: 0L)
            Box(Modifier.size(60.dp).clip(CircleShape).background(colors.card)
                .clickable(enabled = guest || ani) { if (guest) login() else home?.profile() },
                contentAlignment = Alignment.Center) {
                if (avatar.value != null) HomeImage(avatar, Modifier.matchParentSize(), home?.username)
                else Icon(painterResource(R.drawable.ic_round_person_24), stringResource(service), tint = colors.primary)
            }
            Column(Modifier.weight(1f)) {
                val name = if (guest) stringResource(R.string.guest_name) else home?.username ?: stringResource(service)
                Text(name, fontFamily = cardBold, fontSize = 17.sp, color = colors.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (ani) Icon(painterResource(R.drawable.ic_anilist), null, Modifier.size(16.dp), tint = colors.primary)
                    Text(stringResource(service), Modifier.weight(1f, fill = false), color = colors.onSurface, fontSize = 12.sp)
                    if (mal) Icon(painterResource(R.drawable.ic_mal), null, Modifier.size(28.dp, 15.dp), tint = colors.primary)
                }
            }
            when {
                ani -> {
                    val unread = Anilist.unreadNotificationCount
                    Box(Modifier.size(48.dp).clip(CircleShape).background(colors.surface)
                        .clickable { launch(NotificationActivity::class.java) }, contentAlignment = Alignment.Center) {
                        Icon(painterResource(if (unread > 0) R.drawable.ic_round_notifications_active_24
                            else R.drawable.ic_round_notifications_none_24), stringResource(R.string.notifications),
                            tint = colors.primary)
                        if (unread > 0) Text(unread.toString(), Modifier.align(Alignment.TopEnd)
                            .background(colors.error, CircleShape).padding(horizontal = 5.dp),
                            fontSize = 11.sp, color = colors.onError)
                    }
                }
                mal -> Icon(painterResource(R.drawable.ic_round_sync_24), stringResource(R.string.menu_sync_now),
                    Modifier.size(48.dp).clip(CircleShape).clickable {
                        MalSyncWorker.enqueueFlush(host)
                        toast(R.string.mal_sync_started)
                    }.padding(12.dp), tint = colors.primary)
                else -> Text(stringResource(R.string.sign_in), Modifier.clip(CircleShape)
                    .clickable { login() }.padding(10.dp), color = colors.primary, fontFamily = cardSemi)
            }
        }
    }
    var incognito by remember { mutableStateOf(PrefManager.getVal<Boolean>(PrefName.Incognito)) }
    KiwamiSwitch(stringResource(R.string.incognito_mode), incognito, {
        incognito = it
        PrefManager.setVal(PrefName.Incognito, it)
        incognitoNotification(host)
    })
    MenuRow(R.string.activities, R.drawable.ic_round_forum_24) { launch(FeedActivity::class.java) }
    MenuRow(R.string.extension_settings, R.drawable.ic_round_extension_24) { launch(ExtensionsActivity::class.java) }
    MenuRow(R.string.menu_trackers, R.drawable.ic_round_sync_24) {
        choose { TrackersSheetFragment().show(supportFragmentManager, "trackers_sheet") }
    }
    if (home?.social == true) Box(Modifier.fillMaxWidth().animateContentSize()) { StoryMenu(home) }
    MenuRow(R.string.settings, R.drawable.ic_round_settings_24) { launch(SettingsActivity::class.java) }
}
