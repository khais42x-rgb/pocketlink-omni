package me.magnum.melonds.multiplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.magnum.melonds.R
import me.magnum.melonds.ui.romlist.composables.DsBoxArtAspectRatio
import me.magnum.melonds.ui.theme.SpaceGrotesk
import me.magnum.melonds.ui.theme.watermelon
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot

data class PixelTemplate(val id: String, val name: String, val pixels: List<Int>, val palette: List<Long>, val partNames: Map<Int, String> = emptyMap())

data class CoverSpec(
    val templateId: String,
    val pixels: List<Int>?,
    val palette: List<Long>,
    val background: String,
    val bg1: Long,
    val bg2: Long,
    val offsetX: Float,
    val offsetY: Float,
    val scale: Float,
    val label: String? = null
)

data class CoverPreset(val id: String, val name: String, val regions: List<String>, val defaultColors: Map<String, Long>)

val CoverPresets: List<CoverPreset> = listOf(
    CoverPreset("pokeball", "Poké Ball", listOf("top", "bottom", "band", "button"), mapOf("top" to 0xFFE3352BL, "bottom" to 0xFFF6F5F3L, "band" to 0xFF23222BL, "button" to 0xFFF6F5F3L)),
    CoverPreset("cartridge", "Cartridge", listOf("shell", "label", "accent"), mapOf("shell" to 0xFF343240L, "label" to 0xFFF6F5F3L, "accent" to 0xFF38BDF8L)),
    CoverPreset("split_banner", "Split Banner", listOf("left", "right", "banner"), mapOf("left" to 0xFFF44336L, "right" to 0xFF38BDF8L, "banner" to 0xFF141317L)),
    CoverPreset("crest_star", "Crest / Star", listOf("bg", "crest", "star"), mapOf("bg" to 0xFF1E1D24L, "crest" to 0xFFD4A017L, "star" to 0xFFF6F5F3L)),
    CoverPreset("solid_minimal", "Solid Minimal", listOf("bg", "ring", "dot"), mapOf("bg" to 0xFF1E1D24L, "ring" to 0xFF38BDF8L, "dot" to 0xFFF6F5F3L))
)

fun coverPreset(id: String): CoverPreset = CoverPresets.find { it.id == id } ?: CoverPresets.last()

fun builtinPixelTemplate(id: String): PixelTemplate {
    val size = 32
    val grid = MutableList(size * size) { 0 }
    val palette = mutableListOf(0L, 0xFFEE1515L, 0xFFF0F0F0L, 0xFF222222L, 0xFFFFFFFFL, 0xFF333333L, 0xFFD4A017L, 0xFF1E1D24L, 0xFF4CAF50L, 0xFFFF9800L, 0xFF9C27B0L, 0xFF00BCD4L, 0xFF795548L, 0xFF607D8BL, 0xFFFFEB3BL)
    val partNames = mutableMapOf<Int, String>()

    when (id) {
        "pokeball_gba" -> {
            palette[1] = 0xFF058240L // Emerald green top shell
            palette[2] = 0xFF1A1A1AL // Dark shell bottom
            palette[3] = 0xFF2D6A4FL // Band
            palette[4] = 0xFFFFB703L // Gold ring
            palette[5] = 0xFFD4A017L // Gold core
            partNames[1] = "Top Shell"
            partNames[2] = "Bottom Shell"
            partNames[3] = "Band"
            partNames[4] = "Ring"
            partNames[5] = "Core"

            for (y in 0 until size) {
                for (x in 0 until size) {
                    val dx = x - 15.5
                    val dy = y - 15.5
                    val dist = hypot(dx, dy)
                    val idx = y * size + x
                    if (dist <= 14.0) {
                        if (y < 15) grid[idx] = 1 else grid[idx] = 2
                        if (y in 14..17) grid[idx] = 3
                    }
                    if (dist <= 4.2) grid[idx] = 4
                    if (dist <= 3.2) grid[idx] = 5
                }
            }
        }
        "pokeball_ds" -> {
            partNames[1] = "Top Shell"
            partNames[2] = "Bottom Shell"
            partNames[3] = "Band"
            partNames[4] = "Ring"
            partNames[5] = "Core"

            for (y in 0 until size) {
                for (x in 0 until size) {
                    val dx = x - 15.5
                    val dy = y - 15.5
                    val dist = hypot(dx, dy)
                    val idx = y * size + x
                    if (dist <= 14.0) {
                        if (y < 15) grid[idx] = 1 else grid[idx] = 2
                        if (y in 14..17) grid[idx] = 3
                    }
                    if (dist <= 4.2) grid[idx] = 4
                    if (dist <= 3.2) grid[idx] = 5
                }
            }
        }
        "pokeball_platinum" -> {
            palette[1] = 0xFF5B6770L
            palette[2] = 0xFFD2D7DFL
            palette[3] = 0xFF1B263BL
            palette[4] = 0xFF38BDF8L
            palette[5] = 0xFF8D99AEL
            partNames[1] = "Top Shell"
            partNames[2] = "Bottom Shell"
            partNames[3] = "Band"
            partNames[4] = "Ring"
            partNames[5] = "Core"

            for (y in 0 until size) {
                for (x in 0 until size) {
                    val dx = x - 15.5
                    val dy = y - 15.5
                    val dist = hypot(dx, dy)
                    val idx = y * size + x
                    if (dist <= 14.0) {
                        if (y < 15) grid[idx] = 1 else grid[idx] = 2
                        if (y in 14..17) grid[idx] = 3
                    }
                    if (dist <= 4.2) grid[idx] = 4
                    if (dist <= 3.2) grid[idx] = 5
                }
            }
        }
        "pokeball_heartgold" -> {
            palette[1] = 0xFFD4AF37L
            palette[2] = 0xFFFFF3B0L
            palette[3] = 0xFF3B2F2FL
            palette[4] = 0xFFFFB703L
            palette[5] = 0xFFFB8500L
            partNames[1] = "Top Shell"
            partNames[2] = "Bottom Shell"
            partNames[3] = "Band"
            partNames[4] = "Ring"
            partNames[5] = "Core"

            for (y in 0 until size) {
                for (x in 0 until size) {
                    val dx = x - 15.5
                    val dy = y - 15.5
                    val dist = hypot(dx, dy)
                    val idx = y * size + x
                    if (dist <= 14.0) {
                        if (y < 15) grid[idx] = 1 else grid[idx] = 2
                        if (y in 14..17) grid[idx] = 3
                    }
                    if (dist <= 4.2) grid[idx] = 4
                    if (dist <= 3.2) grid[idx] = 5
                }
            }
        }
        "pokeball_soulsilver" -> {
            palette[1] = 0xFF8D99AEL
            palette[2] = 0xFFEDF2F4L
            palette[3] = 0xFF2B2D42L
            palette[4] = 0xFF48CAE4L
            palette[5] = 0xFF0077B6L
            partNames[1] = "Top Shell"
            partNames[2] = "Bottom Shell"
            partNames[3] = "Band"
            partNames[4] = "Ring"
            partNames[5] = "Core"

            for (y in 0 until size) {
                for (x in 0 until size) {
                    val dx = x - 15.5
                    val dy = y - 15.5
                    val dist = hypot(dx, dy)
                    val idx = y * size + x
                    if (dist <= 14.0) {
                        if (y < 15) grid[idx] = 1 else grid[idx] = 2
                        if (y in 14..17) grid[idx] = 3
                    }
                    if (dist <= 4.2) grid[idx] = 4
                    if (dist <= 3.2) grid[idx] = 5
                }
            }
        }
        "pixel_pokeball" -> {
            partNames[1] = "Top Shell"
            partNames[2] = "Bottom Shell"
            partNames[3] = "Band"
            partNames[4] = "Button"
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val dx = x - 15.5
                    val dy = y - 15.5
                    val dist = hypot(dx, dy)
                    val idx = y * size + x
                    if (dist <= 14.0) {
                        if (y < 15) grid[idx] = 1 else grid[idx] = 2
                        if (y in 14..17) grid[idx] = 3
                    }
                    if (dist <= 4.2) grid[idx] = 4
                    if (dist <= 3.2) grid[idx] = 2
                }
            }
        }
        "pixel_ring" -> {
            partNames[1] = "Crest"
            partNames[2] = "Star"
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val dx = x - 15.5
                    val dy = y - 15.5
                    val dist = hypot(dx, dy)
                    val idx = y * size + x
                    if (dist in 9.5..12.5) grid[idx] = 6
                    else if (dist <= 5.0) grid[idx] = 2
                    else if (dist <= 2.2) grid[idx] = 4
                }
            }
        }
        "pixel_cartridge" -> {
            partNames[1] = "Shell"
            partNames[2] = "Label"
            partNames[3] = "Accent"
            for (y in 4 until 28) {
                for (x in 6 until 26) {
                    val idx = y * size + x
                    grid[idx] = 4
                }
            }
            for (y in 7 until 16) {
                for (x in 9 until 23) {
                    val idx = y * size + x
                    grid[idx] = 2
                }
            }
            for (y in 24 until 26) {
                for (x in 6 until 26) {
                    val idx = y * size + x
                    grid[idx] = 5
                }
            }
            for (y in 17 until 23) {
                grid[y * size + 13] = 3
                grid[y * size + 18] = 3
            }
        }
        else -> {
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val dx = x - 15.5
                    val dy = y - 15.5
                    val dist = hypot(dx, dy)
                    val idx = y * size + x
                    if (dist <= 14.0) grid[idx] = 7
                    if (dist in 9.0..11.0) grid[idx] = 5
                    if (dist <= 3.0) grid[idx] = 2
                }
            }
        }
    }
    return PixelTemplate(id, when(id) {
        "pokeball_gba" -> "GBA Emerald"
        "pokeball_ds" -> "DS Poké Ball"
        "pokeball_platinum" -> "Platinum Ball"
        "pokeball_heartgold" -> "HeartGold Ball"
        "pokeball_soulsilver" -> "SoulSilver Ball"
        "pixel_pokeball" -> "Poké Ball"
        "pixel_ring" -> "Crest / Star"
        "pixel_cartridge" -> "Cartridge"
        else -> "Solid Minimal"
    }, grid, palette, partNames)
}

object TemplateStore {
    private const val PREFS = "pocketlink_cover_templates"

    fun loadAll(context: Context): List<PixelTemplate> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.all.values.mapNotNull { raw ->
            runCatching {
                val obj = JSONObject(raw.toString())
                val id = obj.getString("id")
                val name = obj.getString("name")
                val pxArray = obj.getJSONArray("pixels")
                val px = mutableListOf<Int>()
                for (i in 0 until pxArray.length()) px.add(pxArray.getInt(i))
                val palArray = obj.getJSONArray("palette")
                val pal = mutableListOf<Long>()
                for (i in 0 until palArray.length()) {
                    val s = palArray.getString(i)
                    pal.add(s.removePrefix("#").toLong(16))
                }
                PixelTemplate(id, name, px, pal)
            }.getOrNull()
        }
    }

    fun save(context: Context, t: PixelTemplate) {
        val obj = JSONObject().apply {
            put("id", t.id)
            put("name", t.name)
            put("pixels", JSONArray(t.pixels))
            val palArray = JSONArray()
            t.palette.forEach { palArray.put(String.format("#%08X", it)) }
            put("palette", palArray)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(t.id, obj.toString()).apply()
    }
}

fun templateFromBitmap(name: String, bmp: Bitmap): PixelTemplate {
    val scaled = Bitmap.createScaledBitmap(bmp, 32, 32, false)
    val pixels = MutableList(1024) { 0 }
    val colorCounts = mutableMapOf<Int, Int>()

    for (y in 0 until 32) {
        for (x in 0 until 32) {
            val c = scaled.getPixel(x, y)
            val a = android.graphics.Color.alpha(c)
            if (a < 128) continue
            val rgb = c and 0x00FFFFFF
            colorCounts[rgb] = (colorCounts[rgb] ?: 0) + 1
        }
    }

    val topColors = colorCounts.entries.sortedByDescending { it.value }.take(12).map { it.key }
    val palette = mutableListOf(0L, 0xFFFFFFFFL)
    topColors.forEach { rgb -> palette.add(rgb.toLong() or 0xFF000000L) }
    while (palette.size < 16) palette.add(0xFFFFFFFFL)

    for (y in 0 until 32) {
        for (x in 0 until 32) {
            val c = scaled.getPixel(x, y)
            if (android.graphics.Color.alpha(c) < 128) {
                pixels[y * 32 + x] = 0
                continue
            }
            val rgb = (c and 0x00FFFFFF).toLong() or 0xFF000000L
            var bestIdx = 1
            var bestDist = Double.MAX_VALUE
            for (i in 1 until palette.size) {
                val p = palette[i]
                val dr = (android.graphics.Color.red(c) - android.graphics.Color.red(p.toInt())).toDouble()
                val dg = (android.graphics.Color.green(c) - android.graphics.Color.green(p.toInt())).toDouble()
                val db = (android.graphics.Color.blue(c) - android.graphics.Color.blue(p.toInt())).toDouble()
                val dist = dr * dr + dg * dg + db * db
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = i
                }
            }
            pixels[y * 32 + x] = bestIdx
        }
    }
    return PixelTemplate("user_" + System.currentTimeMillis(), name, pixels, palette)
}

object CoverSpecStore {
    private const val PREFS = "pocketlink_cover_specs"

    fun load(context: Context, key: String): CoverSpec? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            if (!obj.has("v") || obj.getInt("v") != 2) {
                val preset = obj.optString("preset", "pokeball")
                val label = obj.optString("label", "").ifBlank { null }
                val colorsObj = obj.optJSONObject("colors")
                val (tplId, slotMap) = when (preset) {
                    "cartridge" -> "pixel_cartridge" to mapOf("shell" to 1, "label" to 2, "accent" to 3)
                    "crest_star", "solid_minimal" -> "pixel_ring" to mapOf("crest" to 1, "star" to 2, "ring" to 1, "dot" to 2)
                    else -> "pokeball_ds" to mapOf("top" to 1, "bottom" to 2, "band" to 3, "button" to 4)
                }
                val tpl = builtinPixelTemplate(tplId)
                val newPalette = tpl.palette.toMutableList()
                if (colorsObj != null) {
                    colorsObj.keys().forEach { reg ->
                        val slot = slotMap[reg] ?: return@forEach
                        if (slot < newPalette.size) {
                            newPalette[slot] = colorsObj.getLong(reg)
                        }
                    }
                }
                return CoverSpec(tplId, null, newPalette, "solid", 0xFF1E1D24L, 0xFF38BDF8L, 0f, 0f, 1f, label)
            }

            val templateId = obj.getString("templateId")
            val label = obj.optString("label", "").ifBlank { null }
            val pxArray = obj.optJSONArray("pixels")
            val px = if (pxArray != null) {
                val list = mutableListOf<Int>()
                for (i in 0 until pxArray.length()) list.add(pxArray.getInt(i))
                list
            } else null
            val palArray = obj.getJSONArray("palette")
            val pal = mutableListOf<Long>()
            for (i in 0 until palArray.length()) {
                val s = palArray.getString(i)
                pal.add(if (s.startsWith("#")) s.removePrefix("#").toLong(16) else s.toLong())
            }
            val bg = obj.optString("background", "solid")
            val bg1 = obj.optLong("bg1", 0xFF1E1D24L)
            val bg2 = obj.optLong("bg2", 0xFF38BDF8L)
            val offX = obj.optDouble("offsetX", 0.0).toFloat()
            val offY = obj.optDouble("offsetY", 0.0).toFloat()
            val scale = obj.optDouble("scale", 1.0).toFloat()
            CoverSpec(templateId, px, pal, bg, bg1, bg2, offX, offY, scale, label)
        }.getOrNull()
    }

    fun save(context: Context, key: String, spec: CoverSpec) {
        val obj = JSONObject().apply {
            put("v", 2)
            put("templateId", spec.templateId)
            if (spec.pixels != null) put("pixels", JSONArray(spec.pixels))
            val palArray = JSONArray()
            spec.palette.forEach { palArray.put(String.format("#%08X", it)) }
            put("palette", palArray)
            put("background", spec.background)
            put("bg1", spec.bg1)
            put("bg2", spec.bg2)
            put("offsetX", spec.offsetX.toDouble())
            put("offsetY", spec.offsetY.toDouble())
            put("scale", spec.scale.toDouble())
            if (!spec.label.isNullOrBlank()) put("label", spec.label)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key, obj.toString()).apply()
    }

    fun clear(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(key).apply()
    }
}

@Composable
fun CoverSpecArt(spec: CoverSpec, modifier: Modifier = Modifier) {
    val tpl = remember(spec.templateId) {
        builtinPixelTemplate(spec.templateId)
    }
    val pixels = spec.pixels ?: tpl.pixels
    val palette = remember(spec.palette) {
        val p = spec.palette.toMutableList()
        while (p.size < 16) p.add(0xFFFFFFL)
        p
    }

    val bg1Col = Color(spec.bg1)
    val bg2Col = Color(spec.bg2)

    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (spec.background) {
                "linear" -> drawRect(Brush.linearGradient(listOf(bg1Col, bg2Col)))
                "radial" -> drawRect(Brush.radialGradient(listOf(bg2Col, bg1Col)))
                "glow" -> drawRect(Brush.radialGradient(listOf(bg2Col.copy(alpha = 0.55f), bg1Col)))
                "checker" -> {
                    drawRect(bg1Col)
                    val step = minOf(w, h) / 8f
                    var cy = 0f
                    var alt = false
                    while (cy < h) {
                        var cx = if (alt) step else 0f
                        while (cx < w) {
                            drawRect(bg2Col.copy(alpha = 0.35f), topLeft = Offset(cx, cy), size = Size(step, step))
                            cx += step * 2f
                        }
                        cy += step
                        alt = !alt
                    }
                }
                else -> drawRect(bg1Col)
            }

            val cell = (minOf(w, h) / 32f) * spec.scale
            val originX = (w / 2f) - (cell * 16f) + (spec.offsetX * w / 2f)
            val originY = (h / 2f) - (cell * 16f) + (spec.offsetY * h / 2f)

            for (y in 0 until 32) {
                for (x in 0 until 32) {
                    val idx = y * 32 + x
                    if (idx < pixels.size) {
                        val slot = pixels[idx]
                        if (slot in 1 until palette.size) {
                            val color = Color(palette[slot] or 0xFF000000L)
                            drawRect(
                                color,
                                topLeft = Offset(originX + x * cell, originY + y * cell),
                                size = Size(cell + 1f, cell + 1f)
                            )
                        }
                    }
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
                Text(spec.label ?: "", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun CoverEditorDialog(
    title: String,
    initial: CoverSpec?,
    defaultPresetId: String,
    bannerTemplate: PixelTemplate? = null,
    onDismiss: () -> Unit,
    onSave: (CoverSpec) -> Unit,
    onRevert: (() -> Unit)? = null,
) {
    val colors = watermelon
    val context = LocalContext.current
    val paletteColors = listOf(
        0xFFF44336L, 0xFFFF9800L, 0xFFFFD54FL, 0xFF4CAF50L, 0xFF38BDF8L, 0xFF0284C7L,
        0xFF7C4DFFL, 0xFFF6F5F3L, 0xFFB3B1BDL, 0xFF343240L, 0xFF141317L, 0xFFD4A017L
    )

    val mappedDefaultTplId = when (defaultPresetId) {
        "cartridge" -> "pixel_cartridge"
        "crest_star", "solid_minimal" -> "pixel_ring"
        else -> "pokeball_ds"
    }

    var currentTemplateId by remember(initial) {
        mutableStateOf(initial?.templateId ?: bannerTemplate?.id ?: mappedDefaultTplId)
    }
    val allTemplates = remember {
        val list = mutableStateListOf(
            builtinPixelTemplate("pokeball_gba"),
            builtinPixelTemplate("pokeball_ds"),
            builtinPixelTemplate("pokeball_platinum"),
            builtinPixelTemplate("pokeball_heartgold"),
            builtinPixelTemplate("pokeball_soulsilver"),
            builtinPixelTemplate("pixel_pokeball"),
            builtinPixelTemplate("pixel_ring"),
            builtinPixelTemplate("pixel_cartridge")
        )
        if (bannerTemplate != null && list.none { it.id == bannerTemplate.id }) list.add(bannerTemplate)
        list.addAll(TemplateStore.loadAll(context).filter { existing -> list.none { it.id == existing.id } })
        list
    }
    val currentTpl = allTemplates.find { it.id == currentTemplateId } ?: builtinPixelTemplate(mappedDefaultTplId)

    val workingPixels = remember(initial, currentTemplateId) {
        val p = initial?.pixels?.toMutableList() ?: currentTpl.pixels.toMutableList()
        while (p.size < 1024) p.add(0)
        mutableStateListOf(*p.toTypedArray())
    }
    val workingPalette = remember(initial, currentTemplateId) {
        val pal = initial?.palette?.toMutableList() ?: currentTpl.palette.toMutableList()
        while (pal.size < 16) pal.add(0xFFFFFFL)
        mutableStateListOf(*pal.toTypedArray())
    }

    var backgroundType by remember(initial) { mutableStateOf(initial?.background ?: "solid") }
    var bg1 by remember(initial) { mutableStateOf(initial?.bg1 ?: 0xFF1E1D24L) }
    var bg2 by remember(initial) { mutableStateOf(initial?.bg2 ?: 0xFF38BDF8L) }
    var offsetX by remember(initial) { mutableStateOf(initial?.offsetX ?: 0f) }
    var offsetY by remember(initial) { mutableStateOf(initial?.offsetY ?: 0f) }
    var scale by remember(initial) { mutableStateOf(initial?.scale ?: 1f) }
    var label by remember(initial) { mutableStateOf(initial?.label ?: "") }

    var activeTab by remember { mutableStateOf("Templates") }
    var selectedSlot by remember { mutableStateOf(1) }
    var bgTarget by remember { mutableStateOf(1) }
    var pixelsEdited by remember { mutableStateOf(false) }

    val defTplForParts = builtinPixelTemplate(currentTemplateId)

    var previewWidthPx by remember { mutableStateOf(1f) }
    var previewHeightPx by remember { mutableStateOf(1f) }

    val workingSpec = remember(currentTemplateId, workingPixels.toList(), workingPalette.toList(), backgroundType, bg1, bg2, offsetX, offsetY, scale, label) {
        CoverSpec(
            currentTemplateId,
            workingPixels.toList(),
            workingPalette.toList(),
            backgroundType,
            bg1,
            bg2,
            offsetX,
            offsetY,
            scale,
            label.ifBlank { null }
        )
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val stream = context.contentResolver.openInputStream(uri)
                val bmp = BitmapFactory.decodeStream(stream)
                stream?.close()
                if (bmp != null) {
                    val tpl = templateFromBitmap("Imported", bmp)
                    TemplateStore.save(context, tpl)
                    if (allTemplates.none { it.id == tpl.id }) allTemplates.add(tpl)
                    currentTemplateId = tpl.id
                    workingPixels.clear()
                    val p = tpl.pixels.toMutableList()
                    while (p.size < 1024) p.add(0)
                    workingPixels.addAll(p)
                    workingPalette.clear()
                    val pal = tpl.palette.toMutableList()
                    while (pal.size < 16) pal.add(0xFFFFFFL)
                    workingPalette.addAll(pal)
                    pixelsEdited = false
                } else {
                    Toast.makeText(context, "Could not load image", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(context, "Could not load image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 560.dp)) {
        Text(title, color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Spacer(Modifier.height(4.dp))

        Box(
            Modifier.fillMaxWidth().aspectRatio(DsBoxArtAspectRatio)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, colors.text.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                .onSizeChanged {
                    previewWidthPx = it.width.toFloat().coerceAtLeast(1f)
                    previewHeightPx = it.height.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val minDim = minOf(previewWidthPx, previewHeightPx)
                        offsetX += (dragAmount.x / (minDim / 2f))
                        offsetY += (dragAmount.y / (minDim / 2f))
                    }
                }
                .pointerInput(activeTab, selectedSlot) {
                    if (activeTab == "Pixels") {
                        detectTapGestures { pos ->
                            val minDim = minOf(previewWidthPx, previewHeightPx)
                            val cell = (minDim / 32f) * scale
                            val originX = (previewWidthPx / 2f) - (cell * 16f) + (offsetX * previewWidthPx / 2f)
                            val originY = (previewHeightPx / 2f) - (cell * 16f) + (offsetY * previewHeightPx / 2f)
                            val x = ((pos.x - originX) / cell).toInt()
                            val y = ((pos.y - originY) / cell).toInt()
                            if (x in 0..31 && y in 0..31) {
                                workingPixels[y * 32 + x] = selectedSlot
                                pixelsEdited = true
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            CoverSpecArt(workingSpec, Modifier.fillMaxSize())
            Pressable(
                onClick = { offsetX = 0f; offsetY = 0f; scale = 1f },
                shape = RoundedCornerShape(12.dp),
                background = Color.Black.copy(alpha = 0.6f),
                border = null,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).height(30.dp).padding(horizontal = 8.dp),
            ) {
                Text("Reset View", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Templates", "Background", "Colors", "Pixels").forEach { tab ->
                val sel = tab == activeTab
                Pressable(
                    onClick = { activeTab = tab },
                    shape = RoundedCornerShape(12.dp),
                    background = if (sel) colors.surface2 else Color.Transparent,
                    border = if (sel) colors.red else colors.text.copy(alpha = 0.15f),
                    modifier = Modifier.weight(1f).height(36.dp),
                ) {
                    Text(tab, color = if (sel) colors.text else colors.text2, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        when (activeTab) {
            "Templates" -> {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    allTemplates.forEach { t ->
                        val sel = t.id == currentTemplateId
                        Pressable(
                            onClick = {
                                currentTemplateId = t.id
                                workingPixels.clear()
                                val p = t.pixels.toMutableList()
                                while (p.size < 1024) p.add(0)
                                workingPixels.addAll(p)
                                workingPalette.clear()
                                val pal = t.palette.toMutableList()
                                while (pal.size < 16) pal.add(0xFFFFFFL)
                                workingPalette.addAll(pal)
                                pixelsEdited = false
                            },
                            shape = RoundedCornerShape(18.dp),
                            background = if (sel) colors.surface2 else Color.Transparent,
                            border = if (sel) colors.red else colors.text.copy(alpha = 0.2f),
                            modifier = Modifier.height(36.dp).padding(horizontal = 8.dp),
                        ) {
                            Text(
                                t.name,
                                color = if (sel) colors.text else colors.text2,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.Center).padding(horizontal = 4.dp)
                            )
                        }
                    }
                    Pressable(
                        onClick = { launcher.launch(arrayOf("image/*")) },
                        shape = RoundedCornerShape(18.dp),
                        background = colors.surface2,
                        border = colors.text.copy(alpha = 0.2f),
                        modifier = Modifier.height(36.dp).padding(horizontal = 8.dp),
                    ) {
                        Text(
                            "+ Add Template",
                            color = colors.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.Center).padding(horizontal = 4.dp)
                        )
                    }
                }
            }
            "Background" -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("solid", "linear", "radial", "glow", "checker").forEach { bg ->
                            val sel = bg == backgroundType
                            Pressable(
                                onClick = { backgroundType = bg },
                                shape = RoundedCornerShape(8.dp),
                                background = if (sel) colors.surface2 else Color.Transparent,
                                border = if (sel) colors.red else colors.text.copy(alpha = 0.15f),
                                modifier = Modifier.weight(1f).height(32.dp),
                            ) {
                                Text(bg.uppercase(), color = colors.text, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pressable(
                            onClick = { bgTarget = 1 },
                            shape = RoundedCornerShape(8.dp),
                            background = if (bgTarget == 1) colors.surface2 else Color.Transparent,
                            border = if (bgTarget == 1) colors.red else null,
                            modifier = Modifier.weight(1f).height(32.dp),
                        ) {
                            Text("Target: BG1", color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                        }
                        if (backgroundType != "solid") {
                            Pressable(
                                onClick = { bgTarget = 2 },
                                shape = RoundedCornerShape(8.dp),
                                background = if (bgTarget == 2) colors.surface2 else Color.Transparent,
                                border = if (bgTarget == 2) colors.red else null,
                                modifier = Modifier.weight(1f).height(32.dp),
                            ) {
                                Text("Target: BG2", color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                            }
                        }
                    }
                    LazyVerticalGrid(GridCells.Fixed(6), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.height(72.dp)) {
                        items(paletteColors) { colorVal ->
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).background(Color(colorVal))
                                    .clickable {
                                        if (bgTarget == 1) bg1 = colorVal else bg2 = colorVal
                                    }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = label,
                        onValueChange = { if (it.length <= 8) label = it },
                        label = { Text("Initials / label (optional)") },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        singleLine = true,
                        colors = TextFieldDefaults.outlinedTextFieldColors(
                            textColor = colors.text,
                            cursorColor = colors.red,
                            focusedLabelColor = colors.red,
                            unfocusedLabelColor = colors.text2,
                            placeholderColor = colors.text3
                        ),
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Scale", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Slider(
                            value = scale,
                            onValueChange = { scale = it },
                            valueRange = 0.5f..2f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            "Colors" -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 1 until workingPalette.size) {
                            val sel = i == selectedSlot
                            val partLabel = defTplForParts.partNames[i] ?: "Slot $i"
                            Pressable(
                                onClick = { selectedSlot = i },
                                shape = RoundedCornerShape(8.dp),
                                background = if (sel) colors.surface2 else Color.Transparent,
                                border = if (sel) colors.red else null,
                                modifier = Modifier.height(32.dp).padding(horizontal = 6.dp),
                            ) {
                                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(workingPalette[i] or 0xFF000000L)))
                                    Text(partLabel, color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                    LazyVerticalGrid(GridCells.Fixed(6), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.height(72.dp)) {
                        items(paletteColors) { colorVal ->
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).background(Color(colorVal))
                                    .clickable {
                                        if (selectedSlot in 1 until workingPalette.size) {
                                            workingPalette[selectedSlot] = colorVal
                                        }
                                    }
                            )
                        }
                    }
                }
            }
            "Pixels" -> {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val selEraser = selectedSlot == 0
                    Pressable(
                        onClick = { selectedSlot = 0 },
                        shape = RoundedCornerShape(8.dp),
                        background = if (selEraser) colors.surface2 else Color.Transparent,
                        border = if (selEraser) colors.red else null,
                        modifier = Modifier.height(32.dp).padding(horizontal = 6.dp),
                    ) {
                        Text("Eraser", color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                    }
                    for (i in 1 until workingPalette.size) {
                        val sel = i == selectedSlot
                        val partLabel = defTplForParts.partNames[i] ?: "Slot $i"
                        Pressable(
                            onClick = { selectedSlot = i },
                            shape = RoundedCornerShape(8.dp),
                            background = if (sel) colors.surface2 else Color.Transparent,
                            border = if (sel) colors.red else null,
                            modifier = Modifier.height(32.dp).padding(horizontal = 6.dp),
                        ) {
                            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(workingPalette[i] or 0xFF000000L)))
                                Text(partLabel, color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    Text("Tap preview to paint", color = colors.text2, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pressable(
                onClick = {
                    var finalTplId = currentTemplateId
                    if (pixelsEdited && currentTemplateId.startsWith("pixel_")) {
                        val newTpl = PixelTemplate("user_" + System.currentTimeMillis(), "Custom", workingPixels.toList(), workingPalette.toList())
                        TemplateStore.save(context, newTpl)
                        if (allTemplates.none { it.id == newTpl.id }) allTemplates.add(newTpl)
                        finalTplId = newTpl.id
                    }
                    onSave(CoverSpec(
                        finalTplId,
                        workingPixels.toList(),
                        workingPalette.toList(),
                        backgroundType,
                        bg1,
                        bg2,
                        offsetX,
                        offsetY,
                        scale,
                        label.ifBlank { null }
                    ))
                },
                shape = RoundedCornerShape(24.dp),
                background = colors.green,
                border = null,
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Text(stringResource(R.string.mp_save), color = Color.White, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
            }
            Pressable(
                onClick = {
                    val defTpl = builtinPixelTemplate(currentTemplateId)
                    workingPalette.clear()
                    workingPalette.addAll(defTpl.palette)
                },
                shape = RoundedCornerShape(24.dp),
                background = colors.surface2,
                border = colors.text.copy(alpha = 0.13f),
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Text("Reset Parts", color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
            }
            if (onRevert != null && initial != null) {
                Pressable(
                    onClick = { onRevert(); onDismiss() },
                    shape = RoundedCornerShape(24.dp),
                    background = colors.surface2,
                    border = colors.text.copy(alpha = 0.13f),
                    modifier = Modifier.weight(1f).height(44.dp),
                ) {
                    Text("Revert", color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
                }
            }
            Pressable(
                onClick = onDismiss,
                shape = RoundedCornerShape(24.dp),
                background = colors.surface2,
                border = colors.text.copy(alpha = 0.13f),
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Text(stringResource(R.string.mp_cancel), color = colors.text, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}
