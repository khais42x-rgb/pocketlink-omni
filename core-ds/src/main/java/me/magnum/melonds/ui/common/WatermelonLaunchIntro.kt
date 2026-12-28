package me.magnum.melonds.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

class BrandIntroTarget {
    var bounds by mutableStateOf(Rect.Zero)
}

val LocalBrandIntroTarget = staticCompositionLocalOf<BrandIntroTarget?> { null }

@Composable
fun WatermelonLaunchIntro(startedAtMillis: Long?, alternative: Boolean, onFinished: () -> Unit, content: @Composable () -> Unit) {
    var finished by rememberSaveable { mutableStateOf(false) }
    val running = startedAtMillis != null && !finished
    val finish = {
        finished = true
        onFinished()
    }
    LaunchedEffect(running) {
        if (running) finish()
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBrandIntroTarget provides null) {
            content()
        }
    }
}
