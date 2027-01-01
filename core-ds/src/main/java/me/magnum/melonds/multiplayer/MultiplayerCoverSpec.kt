package me.magnum.melonds.multiplayer

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.magnum.melonds.R
import me.magnum.melonds.ui.romlist.composables.DsBoxArtAspectRatio
import me.magnum.melonds.ui.theme.SpaceGrotesk
import me.magnum.melonds.ui.theme.watermelon
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin

data class CoverSpec(val presetId: String, val regionColors: Map<String, Long>, val label: String? = null)

data class CoverPreset(val id: String, val name: String, val regions: List<String>, val defaultColors: Map<String, Long>)

val CoverPresets: List<CoverPreset> = listOf(
    CoverPreset("pokeball", "Poké Ball", listOf("top", "bottom", "band", "button"), mapOf("top" to 0xFFE3352BL, "bottom" to 0xFFF6F5F3L, "band" to 0xFF23222BL, "button" to 0xFFF6F5F3L)),
    CoverPreset("cartridge", "Cartridge", listOf("shell", "label", "accent"), mapOf("shell" to 0xFF343240L, "label" to 0xFFF6F5F3L, "accent" to 0xFF38BDF8L)),
    CoverPreset("split_banner", "Split Banner", listOf("left", "right", "banner"), mapOf("left" to 0xFFF44336L, "right" to 0xFF38BDF8L, "banner" to 0xFF141317L)),
    CoverPreset("crest_star", "Crest / Star", listOf("bg", "crest", "star"), mapOf("bg" to 0xFF1E1D24L, "crest" to 0xFFD4A017L, "star" to 0xFFF6F5F3L)),
    CoverPreset("solid_minimal", "Solid Minimal", listOf("bg", "ring", "dot"), mapOf("bg" to 0xFF1E1D24L, "ring" to 0xFF38BDF8L, "dot" to 0xFFF6F5F3L))
)

fun coverPreset(id: String): CoverPreset = CoverPresets.find { it.id == id } ?: CoverPresets.last()

object CoverSpecStore {
    private const val PREFS = "pocketlink_cover_specs"

    fun load(context: Context, key: String): CoverSpec? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val preset = obj.getString("preset")
            val label = obj.optString("label", "").ifBlank { null }
            val colorsMap = mutableMapOf<String, Long>()
            val colorsObj = obj.optJSONObject("colors")
            if (colorsObj != null) {
                for (k in colorsObj.keys()) {
                    colorsMap[k] = colorsObj.getLong(k)
                }
            }
            CoverSpec(preset, colorsMap, label)
        }.getOrNull()
    }

    fun save(context: Context, key: String, spec: CoverSpec) {
        val obj = JSONObject().apply {
            put("preset", spec.presetId)
            if (!spec.label.isNullOrBlank()) put("label", spec.label)
            val colorsObj = JSONObject()
            spec.regionColors.forEach { (k, v) -> colorsObj.put(k, v) }
            put("colors", colorsObj)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key, obj.toString()).apply()
    }

    fun clear(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(key).apply()
    }
}

@Composable
fun CoverSpecArt(spec: CoverSpec, modifier: Modifier = Modifier) {
    val preset = coverPreset(spec.presetId)
    val colors = preset.regions.associateWith { region ->
        Color(spec.regionColors[region] ?: preset.defaultColors[region] ?: 0xFF1E1D24L)
    }

    Box(modifier.background(colors[preset.regions.first()] ?: Color.DarkGray)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (spec.presetId) {
                "pokeball" -> {
                    val bottomColor = colors["bottom"] ?: Color.White
                    val topColor = colors["top"] ?: Color.Red
                    val bandColor = colors["band"] ?: Color.Black
                    val buttonColor = colors["button"] ?: Color.White

                    drawRect(bottomColor)
                    drawRect(topColor, size = androidx.compose.ui.geometry.Size(w, h / 2f))
                    val bandH = h * 0.09f
                    drawRect(bandColor, topLeft = androidx.compose.ui.geometry.Offset(0f, h / 2f - bandH / 2f), size = androidx.compose.ui.geometry.Size(w, bandH))
                    val btnR = w * 0.15f
                    drawCircle(bandColor, radius = btnR * 1.25f, center = center)
                    drawCircle(buttonColor, radius = btnR, center = center)
                }
                "cartridge" -> {
                    val shellColor = colors["shell"] ?: Color.Gray
                    val labelColor = colors["label"] ?: Color.White
                    val accentColor = colors["accent"] ?: Color.Cyan

                    drawRect(shellColor)
                    val insetX = w * 0.14f
                    val insetY = h * 0.1f
                    val labelW = w - insetX * 2f
                    val labelH = h * 0.52f
                    drawRect(labelColor, topLeft = androidx.compose.ui.geometry.Offset(insetX, insetY), size = androidx.compose.ui.geometry.Size(labelW, labelH))
                    val accentH = h * 0.1f
                    drawRect(accentColor, topLeft = androidx.compose.ui.geometry.Offset(0f, h - accentH), size = androidx.compose.ui.geometry.Size(w, accentH))
                }
                "split_banner" -> {
                    val leftColor = colors["left"] ?: Color.Red
                    val rightColor = colors["right"] ?: Color.Cyan
                    val bannerColor = colors["banner"] ?: Color.Black

                    drawRect(leftColor, size = androidx.compose.ui.geometry.Size(w / 2f, h))
                    drawRect(rightColor, topLeft = androidx.compose.ui.geometry.Offset(w / 2f, 0f), size = androidx.compose.ui.geometry.Size(w / 2f, h))
                    withTransform({
                        rotate(-12f, center)
                    }) {
                        drawRect(bannerColor, topLeft = androidx.compose.ui.geometry.Offset(0f, h / 2f - (h * 0.2f) / 2f), size = androidx.compose.ui.geometry.Size(w, h * 0.2f))
                    }
                }
                "crest_star" -> {
                    val bg = colors["bg"] ?: Color.DarkGray
                    val crest = colors["crest"] ?: Color.Yellow
                    val star = colors["star"] ?: Color.White

                    drawRect(bg)
                    drawCircle(crest, radius = minOf(w, h) * 0.3f, center = center)
                    val path = Path().apply {
                        val outerR = minOf(w, h) * 0.19f
                        val innerR = outerR * 0.42f
                        for (i in 0 until 10) {
                            val r = if (i % 2 == 0) outerR else innerR
                            val angle = (i * 36.0 - 90.0) * (Math.PI / 180.0)
                            val px = center.x + r * cos(angle).toFloat()
                            val py = center.y + r * sin(angle).toFloat()
                            if (i == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                    drawPath(path, star)
                }
                else -> { // solid_minimal
                    val bg = colors["bg"] ?: Color.DarkGray
                    val ring = colors["ring"] ?: Color.Cyan
                    val dot = colors["dot"] ?: Color.White

                    drawRect(bg)
                    drawCircle(ring, radius = minOf(w, h) * 0.28f, center = center, style = Stroke(w * 0.06f))
                    drawCircle(dot, radius = minOf(w, h) * 0.07f, center = center)
                }
            }
        }
        if (!spec.label.isNullOrBlank()) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(spec.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun CoverEditorDialog(
    title: String,
    initial: CoverSpec?,
    defaultPresetId: String,
    onDismiss: () -> Unit,
    onSave: (CoverSpec) -> Unit,
) {
    val colors = watermelon
    val paletteColors = listOf(
        0xFFF44336L, 0xFFFF9800L, 0xFFFFD54FL, 0xFF4CAF50L, 0xFF38BDF8L, 0xFF0284C7L,
        0xFF7C4DFFL, 0xFFF6F5F3L, 0xFFB3B1BDL, 0xFF343240L, 0xFF141317L, 0xFFD4A017L
    )

    var currentPresetId by remember(initial) { mutableStateOf(initial?.presetId ?: defaultPresetId) }
    val preset = coverPreset(currentPresetId)
    val regionColors = remember(initial, currentPresetId) {
        val map = mutableStateMapOf<String, Long>()
        val defaults = preset.defaultColors
        val source = initial?.regionColors ?: emptyMap()
        preset.regions.forEach { reg ->
            map[reg] = source[reg] ?: defaults[reg] ?: 0xFF1E1D24L
        }
        map
    }
    var currentLabel by remember(initial) { mutableStateOf(initial?.label ?: "") }
    var selectedRegion by remember(currentPresetId) { mutableStateOf(preset.regions.first()) }
    var hexInput by remember(selectedRegion, regionColors[selectedRegion]) {
        mutableStateOf(String.format("#%06X", (regionColors[selectedRegion] ?: 0xFFFFFFL) and 0xFFFFFFL))
    }

    val currentSpec = remember(currentPresetId, regionColors.toMap(), currentLabel) {
        CoverSpec(currentPresetId, regionColors.toMap(), currentLabel.ifBlank { null })
    }

    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 560.dp)) {
        Text(title, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Spacer(Modifier.height(4.dp))

        Box(
            Modifier.fillMaxWidth().aspectRatio(DsBoxArtAspectRatio)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, colors.text.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            CoverSpecArt(currentSpec, Modifier.fillMaxSize())
        }

        Spacer(Modifier.height(8.dp))
        // Preset chips
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CoverPresets.forEach { p ->
                val selected = p.id == currentPresetId
                Pressable(
                    onClick = {
                        currentPresetId = p.id
                        val newPreset = coverPreset(p.id)
                        val defs = newPreset.defaultColors
                        regionColors.clear()
                        newPreset.regions.forEach { reg ->
                            regionColors[reg] = initial?.regionColors?.get(reg) ?: defs[reg] ?: 0xFF1E1D24L
                        }
                        selectedRegion = newPreset.regions.first()
                    },
                    shape = RoundedCornerShape(18.dp),
                    background = if (selected) colors.surface2 else Color.Transparent,
                    border = if (selected) colors.red else colors.text.copy(alpha = 0.2f),
                    modifier = Modifier.height(36.dp).padding(horizontal = 12.dp),
                ) {
                    Text(p.name, color = if (selected) colors.text else colors.text2, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        // Region chips
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            preset.regions.forEach { reg ->
                val isSel = reg == selectedRegion
                Pressable(
                    onClick = { selectedRegion = reg },
                    shape = RoundedCornerShape(8.dp),
                    background = if (isSel) colors.surface2 else Color.Transparent,
                    border = if (isSel) colors.red else colors.text.copy(alpha = 0.15f),
                    modifier = Modifier.weight(1f).height(36.dp),
                ) {
                    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(Color(regionColors[reg] ?: 0xFFFFFFFFL)).border(1.dp, Color.White, CircleShape))
                        Text(reg.uppercase(), color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        // Palette
        LazyVerticalGrid(GridCells.Fixed(6), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(80.dp)) {
            items(paletteColors) { colorVal ->
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color(colorVal))
                        .border(2.dp, if (regionColors[selectedRegion] == colorVal) Color.White else Color.Transparent, CircleShape)
                        .clickable {
                            regionColors[selectedRegion] = colorVal
                        }
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = hexInput,
            onValueChange = {
                hexInput = it
                val clean = it.removePrefix("#").trim()
                if (clean.length == 6) {
                    runCatching {
                        val parsed = clean.toLong(16) or 0xFF000000L
                        regionColors[selectedRegion] = parsed
                    }
                }
            },
            label = { Text("Hex Color (#RRGGBB)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = TextFieldDefaults.outlinedTextFieldColors(textColor = colors.text, cursorColor = colors.red),
        )

        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = currentLabel,
            onValueChange = { if (it.length <= 8) currentLabel = it },
            label = { Text("Initials / label (optional)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = TextFieldDefaults.outlinedTextFieldColors(textColor = colors.text, cursorColor = colors.red),
        )

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pressable(
                onClick = { onSave(currentSpec) },
                shape = RoundedCornerShape(24.dp),
                background = colors.green,
                border = null,
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(stringResource(R.string.mp_save), color = Color.White, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
            }
            Pressable(
                onClick = {
                    currentPresetId = defaultPresetId
                    val defs = coverPreset(defaultPresetId).defaultColors
                    coverPreset(defaultPresetId).regions.forEach { reg ->
                        regionColors[reg] = defs[reg] ?: 0xFF1E1D24L
                    }
                    currentLabel = ""
                },
                shape = RoundedCornerShape(24.dp),
                background = colors.surface2,
                border = colors.text.copy(alpha = 0.13f),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text("Reset", color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
            }
            Pressable(
                onClick = onDismiss,
                shape = RoundedCornerShape(24.dp),
                background = colors.surface2,
                border = colors.text.copy(alpha = 0.13f),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(stringResource(R.string.cancel), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}
