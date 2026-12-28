package me.magnum.melonds.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.magnum.melonds.R

@Composable
fun WatermelonMark(modifier: Modifier = Modifier, width: Dp = 38.dp) {
    Image(
        painter = painterResource(R.drawable.ic_pocketlink_ds_logo),
        contentDescription = null,
        modifier = modifier.size(width),
    )
}
