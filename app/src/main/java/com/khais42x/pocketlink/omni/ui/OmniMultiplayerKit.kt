package com.khais42x.pocketlink.omni.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import me.magnum.melonds.ui.romlist.composables.DsBoxArtAspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import com.khais42x.pocketlink.omni.R
import com.khais42x.pocketlink.omni.library.RomEntry
import me.magnum.melonds.multiplayer.MultiplayerNearby
import me.magnum.melonds.multiplayer.MultiplayerRoom
import me.magnum.melonds.multiplayer.MultiplayerViewModel

@Composable
internal fun WatermelonMark(modifier: Modifier = Modifier, width: Dp = 38.dp) {
    Image(
        painter = painterResource(me.magnum.melonds.R.drawable.ic_pocketlink_ds_logo),
        contentDescription = null,
        modifier = modifier.size(width),
    )
}

internal fun tileColor(colors: WatermelonColors, focused: Boolean, selected: Boolean): Color =
    colors.text.copy(alpha = if (focused) 0.15f else if (selected) 0.10f else 0.06f)

@Composable
internal fun Mono(text: String, modifier: Modifier = Modifier, color: Color = watermelon.text2, size: TextUnit = 11.sp, spacing: TextUnit = 1.sp) {
    Text(text = text, modifier = modifier, color = color, fontSize = size, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, letterSpacing = spacing, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun TileTitle(text: String, modifier: Modifier = Modifier, color: Color = watermelon.text, size: TextUnit = 16.sp) {
    Text(text = text, modifier = modifier, color = color, fontSize = size, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Pressable(onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false, border: Color? = null, label: String? = null, content: @Composable BoxScope.() -> Unit) {
    val colors = watermelon
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val borderColor = when {
        focused -> colors.red
        selected -> colors.red.copy(alpha = 0.6f)
        border != null -> border
        else -> Color.Transparent
    }
    Surface(
        onClick = onClick,
        shape = shape,
        color = tileColor(colors, focused, selected),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 2.dp else 1.dp, borderColor, shape),
    ) {
        Box(modifier = Modifier.fillMaxSize(), content = content)
    }
}

@Composable
internal fun MenuTile(onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false, leading: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = watermelon
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val borderColor = when {
        focused -> colors.red
        selected -> colors.red.copy(alpha = 0.6f)
        else -> Color.Transparent
    }
    Surface(
        onClick = onClick,
        shape = shape,
        color = tileColor(colors, focused, selected),
        modifier = modifier
            .height(52.dp)
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 2.dp else 1.dp, borderColor, shape),
    ) {
        Row(modifier = Modifier.fillMaxSize().padding(start = 11.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected || focused) {
                Box(modifier = Modifier.size(width = 3.dp, height = 20.dp).clip(RoundedCornerShape(2.dp)).background(colors.red))
                Spacer(Modifier.width(10.dp))
            } else {
                Spacer(Modifier.width(13.dp))
            }
            if (leading != null) {
                leading()
                Spacer(Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center, content = content)
        }
    }
}

@Composable
internal fun multiplayerTitle(): AnnotatedString {
    val title = stringResource(me.magnum.melonds.R.string.multiplayer_title)
    val green = watermelon.green
    return buildAnnotatedString {
        if (title.startsWith("Multi") && title.length > 5) {
            append("Multi")
            withStyle(SpanStyle(color = green)) { append(title.substring(5)) }
        } else append(title)
    }
}

@Composable
internal fun MultiplayerHeader(title: AnnotatedString, subtitle: String? = null, onProfile: () -> Unit) {
    val colors = watermelon
    Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        WatermelonMark(width = 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 21.sp, letterSpacing = (-0.3).sp)
            if (subtitle != null) Mono(subtitle, size = 11.sp, spacing = 1.sp)
        }
        Surface(onClick = onProfile, shape = RoundedCornerShape(21.dp), color = colors.surface2, modifier = Modifier.height(42.dp)) {
            Row(modifier = Modifier.padding(end = 14.dp, start = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(32.dp).clip(CircleShape).background(colors.green), contentAlignment = Alignment.Center) {
                    Icon(painter = painterResource(dev.neofodere.agba.R.drawable.ic_star_filled), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("Player", fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.text)
            }
        }
    }
}

@Composable
internal fun MultiplayerFooter(vararg hints: Pair<String, String>) {
    val colors = watermelon
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        hints.forEach { (key, label) ->
            Hint(key, label)
        }
    }
}

@Composable
internal fun Hint(key: String, label: String) {
    val colors = watermelon
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp)).background(colors.surface2), contentAlignment = Alignment.Center) {
            Text(key, color = colors.text, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = colors.text2, fontFamily = SpaceGrotesk, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun Pulse() {
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(initialValue = 0.8f, targetValue = 1.2f, animationSpec = infiniteRepeatable(animation = tween(900), repeatMode = RepeatMode.Reverse), label = "scale")
    val alpha by transition.animateFloat(initialValue = 1f, targetValue = 0.4f, animationSpec = infiniteRepeatable(animation = tween(900), repeatMode = RepeatMode.Reverse), label = "alpha")
    Box(modifier = Modifier.size(8.dp).scale(scale).clip(CircleShape).background(watermelon.green.copy(alpha = alpha)))
}

@Composable
internal fun roomTitle(room: MultiplayerViewModel.Nearby): String =
    if (room.play == MultiplayerRoom.Play.CHAT) stringResource(me.magnum.melonds.R.string.mp_play_chat) else stringResource(me.magnum.melonds.R.string.mp_room_of, room.host.nickname)

@Composable
internal fun roomMeta(room: MultiplayerViewModel.Nearby): Pair<String, Color> {
    val colors = watermelon
    val other = room.app.isNotEmpty() && room.app != MultiplayerNearby.OWN_APP
    val kind = when {
        other -> room.app.uppercase()
        room.play == MultiplayerRoom.Play.DOWNLOAD -> stringResource(me.magnum.melonds.R.string.mp_tag_download)
        room.direct -> stringResource(me.magnum.melonds.R.string.mp_tag_direct)
        else -> stringResource(me.magnum.melonds.R.string.mp_tag_wifi)
    }
    val color = when {
        other -> colors.text
        room.direct -> colors.green
        else -> colors.text2
    }
    return "${room.players}/${room.maximum} · $kind" to color
}

@Composable
internal fun RoomCard(room: MultiplayerViewModel.Nearby?, titleText: String? = null, metaText: String? = null, onClick: () -> Unit, onFocused: () -> Unit) {
    val colors = watermelon
    val t = if (room != null) roomTitle(room) else titleText ?: ""
    val (m, tint) = if (room != null) roomMeta(room) else (metaText ?: "") to colors.text2
    Column(Modifier.width(136.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pressable(onClick = onClick, modifier = Modifier.size(136.dp, 122.dp), border = colors.text.copy(alpha = 0.13f), label = t) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(painter = painterResource(R.drawable.ic_pokeball), contentDescription = null, tint = colors.text2, modifier = Modifier.size(64.dp))
            }
        }
        Text(t, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Mono(m, color = tint, spacing = 0.5.sp)
    }
}

@Composable
internal fun GamePickerOverlay(
    roms: List<RomEntry>,
    onSelect: (RomEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 580.dp).heightIn(max = 480.dp)) {
        Text(
            text = stringResource(me.magnum.melonds.R.string.mp_pick_guest_game),
            color = colors.text,
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            letterSpacing = (-0.3).sp,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            items(roms, key = { it.uri.toString() }) { item ->
                Pressable(
                    onClick = { onSelect(item) },
                    modifier = Modifier.fillMaxWidth().aspectRatio(DsBoxArtAspectRatio),
                    label = item.title,
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_pokeball),
                            contentDescription = null,
                            tint = colors.text2,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.title,
                            color = colors.text,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        MenuTile(onDismiss, Modifier.fillMaxWidth().height(48.dp)) {
            TileTitle(stringResource(me.magnum.melonds.R.string.cancel))
        }
    }
}

@Composable
internal fun MultiplayerSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = watermelon
    BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize().background(Color(0xB80A090C)), contentAlignment = Alignment.Center) {
        Column(modifier = modifier.clip(RoundedCornerShape(14.dp)).background(colors.surface).border(1.dp, colors.text.copy(alpha = 0.13f), RoundedCornerShape(14.dp)).padding(16.dp), content = content)
    }
}
