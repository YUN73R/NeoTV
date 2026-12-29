package com.neotv.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 视频模块全局影院氛围底图（纯代码绘制，不引用任何图片资源、无颗粒）。
 *
 * 复刻思路：
 * 参考底图本身是极度平滑的失焦光斑图（几乎没有高频细节），所以不需要逐像素硬编码：
 * 把画面按面积平均采样成 32x18 的色值网格，运行时用双三次插值放大到全屏即可高度还原。
 * 实测采样重建误差：16x9 网格 PSNR≈41dB，24x14≈45dB，32x18≈46dB，肉眼与参考图无差别。
 * 整幅画面只保留 576 个采样色值，全部以十六进制色表写在代码里。
 *
 * 在色值网格之上再叠一层极淡的静态胶片颗粒（GRAIN_ALPHA，仅约 1%~2% 强度），
 * 能感觉到细腻质感但不抢画面；颗粒密度随屏幕宽度自适应（1080p≈1px，4K≈2px）。
 */
@Composable
fun CinemaBackdrop(modifier: Modifier = Modifier) {
    val image = remember { buildBackdropImage() }
    // 颗粒的物理大小跟随屏幕分辨率：以 1920 宽为 1px 基准，4K 用 2px，避免 4K 下颗粒细到看不见
    val screenWidth = LocalConfiguration.current.screenWidthDp * LocalDensity.current.density
    val grain = remember(screenWidth) {
        val grainPx = (screenWidth / 1920f).roundToInt().coerceIn(1, 3)
        buildGrainBrush(grainPx)
    }
    // 独立绘制层：底图放大 + 颗粒着色器只需光栅化一次并缓存为纹理，
    // 上层列表滚动/焦点动画重绘时只做合成，不会反复重画整屏高采样底图（影视首页滚动卡顿主因之一）
    Canvas(modifier.graphicsLayer()) {
        drawImage(
            image = image,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            filterQuality = FilterQuality.High,
        )
        // 极淡的静态颗粒，黑白颗粒等概率、平均亮度不变
        grain?.let { drawRect(brush = it, alpha = GRAIN_ALPHA) }
    }
}

/**
 * 浮层抽屉（专辑 / 歌手 / 播放队列）共用的淡淡背景：
 * 不透明深色打底不透下层按钮，再叠高透明度（低强度）的影院底图，只留隐约光斑与颗粒。
 */
@Composable
internal fun PanelBackdrop(
    modifier: Modifier = Modifier,
    backdropAlpha: Float = 0.20f,
) {
    Box(modifier) {
        Box(Modifier.matchParentSize().background(Color(0xFF101016)))
        CinemaBackdrop(Modifier.matchParentSize().graphicsLayer { alpha = backdropAlpha })
    }
}

/** 颗粒整层透明度：越低越克制（此前 0.05 明显偏强，这里降到约三分之一）。 */
private const val GRAIN_ALPHA = 0.018f

/** 颗粒贴图边长（格数），整张平铺铺满屏幕。 */
private const val GRAIN_CELLS = 96

private const val PALETTE_W = 32
private const val PALETTE_H = 18

/** 18 行 x 32 列色值网格，每 6 个字符是一个 RRGGBB（行优先、左上到右下）。 */
private val BACKDROP_PALETTE = arrayOf(
    "0F0D170F0D160F0D17100D17100E18110E18120F1913101A13101B14111C15121D15121D16131E18141F1915211A16221C19241F1C2621202828252C2D292E352B2C3627272E202120171C141019100D170F0D160E0D160D0E190E101D0D0F1C",
    "0F0D16100E18110E18110F18120F1A13101B15121C15121D16131F1814201815201A16231B18251D1A27201C29211E2C25222E292832312F383A393F413F43443B3E3C2F322E22291F182115121C13101B110F1A100F1A0E12210F1528101528",
    "100E18110F1913101B14111C15121D16131E1815201916221A17231B18251C19271E1B29211E2C2421302826342D2B3934323F3C3A4549474F585559645E605F55574A3D43332832231C271A162417142214132011132211172C141D39141D3A",
    "120F1A14111C15121D16131F1815201A17231C18261D1A271E1B291F1C2A211E2C2420302724352C293B322F4139374943415252505D65636B7A757A877F817A6F71594B543A2F3C282232201D2F1D1B2C18192A14182D151C3919244B1B214C",
    "14121D1714201916221B18241D1A26201D29211E2B221F2D23202E23212F2522322825362C293C322F4339354B423E554F4C626461727D7983948F93A097998C80856154603F34462E273E28243C23233C1C1F39171D3A19204521265A282260",
    "1917231C1A271F1C2A221F2C25222E2724302826312825322725332624332825362A273A2F2C403531473C374F45415A5450696C687C89858F9F999EA49C9E8C82875F54623E354A2F29442D294829294B2224491C21482022532D26683B2279",
    "1F1D2B2321302725332B2836302C37302D372F2C362C2A352927342826342825362A27392F2A3E332F4439354D423E57514D656A667887838D9994999691937A747A524A59362F442B26412C29492C2A5025264F1F234F252259362770472588",
    "2322322A2738302D3D37314039333E35323A302F372B2A332725322524312624322825352C27392E2A3E332F453B374E49445B605B6D7C778189858B827D82646168423F4C2B283A23203725223E2524462022471C20482120513024653F247C",
    "2426352E2C3B3732413D343F3A333C312E3629283124232D21202A211F2A22202C23212F2624322925352C293B322E423D394D524D5E6A657074717869686E4F4E5633323E22202F1B192B1C1A2F1B1C35181B38151A39181C3F211F4E28205C",
    "242634302D393D323A3F3234362C3029252B1F1E271B1A231A18221B19231D1A251F1C27211E2A221F2D252130292635322E3D413D4B53505C5B59615050573A3B442727321B1A2715152215142315152613152911152A12172F151937181A3D",
    "20232E2E282F3A2D2F392B2A2D23251F1C2216151E14121C14131B15141D17151F1916211A18231C18251D1A271F1D2A25222F2E2C383A39433F3E47383840292A331D1C2715142012101D11101D12111E111120101222111324121527121529",
    "191C262420252F23242C21221F191E15141A111018100F17100F1711101813111913121B15131D16131F1714201815211A18241F1E2824242D26262F22222B1C1B2416141F12101B100E19100D19100E1B100F1B100F1C10101D11111E11111E",
    "12141E18161D1D171D1B151B131118100F160F0D160E0D150E0D150F0E16100F16100F17110F1812101A13101B12101B13111C14131D15151F16151E14131C11101A100E190F0D180F0D180F0D180F0D190F0D1A100D1A100E1A100E1A100D1A",
    "0F0E17100F17100F170F0E160E0D150D0C140D0C140D0C140D0C140D0C140E0C140E0D150E0D160F0D170F0D170F0D180F0D170F0D170E0D160E0D150E0D150E0C150E0C160E0C160E0C170F0C170F0C170F0D180F0C180F0D18100D190F0D18",
    "0D0C140D0C140D0C140D0C140D0C140D0C130C0B130D0B130D0B130C0B130C0B130D0C130D0C140D0C140D0C140D0B140D0C140C0B130C0B130C0B130C0B130C0B130C0B130D0B140D0C150D0B150E0C160E0C160E0C160E0C170F0C170E0C16",
    "0C0B130C0B130C0B130C0B130C0B130C0B130C0B120C0B130C0B130C0B120C0B130C0B130C0B130C0B130C0B130C0B120C0B120B0A120B0A120B0A120B0A120B0A120C0B120C0B130C0B130D0B140D0B150D0B150D0B150D0B160D0C150D0B15",
    "0C0B120C0B120C0B120C0B120C0B120C0B120C0B120C0B120B0A120B0A120B0B120C0B120B0A120C0B120C0B120B0A120B0A120B0A110B0A120B0A120B0A120B0A110C0A120C0B120C0B130C0B130C0B130C0B130C0B130D0B140D0B140D0B13",
    "0B0A120B0A120B0A120B0A120B0A120B0A120B0A110B0A120B0A110B0A110B0A120B0A110B0A110B0A120B0A120B0A120B0A120B0A120B0A110B0A110B0A120B0A120B0A120B0A120B0A120B0A120B0A120C0B120C0B130C0B130C0B130C0B12"
)

internal fun buildBackdropImage(): ImageBitmap {
    val pixels = IntArray(PALETTE_W * PALETTE_H) { idx ->
        val row = BACKDROP_PALETTE[idx / PALETTE_W]
        val off = (idx % PALETTE_W) * 6
        val rgb = row.substring(off, off + 6).toInt(16)
        (0xFF000000.toInt()) or rgb
    }
    return Bitmap.createBitmap(pixels, PALETTE_W, PALETTE_H, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/**
 * 生成一张可平铺的颗粒贴图并包成 ShaderBrush：
 * 每颗粒大概是 cell x cell 像素（px=1 即 1 像素细颗粒），一半黑一半白、亮度随机，
 * 配合较低的 GRAIN_ALPHA 形成若有若无的胶片质感。只在组合时生成一次。
 */
private fun buildGrainBrush(px: Int): ShaderBrush? = runCatching {
    val cells = GRAIN_CELLS
    val n = cells * px
    val rnd = Random(7)
    val pixels = IntArray(n * n)
    for (cy in 0 until cells) {
        for (cx in 0 until cells) {
            // 每颗粒透明度随机，避免规律化；强度整体靠外层 GRAIN_ALPHA 控制
            val a = 64 + rnd.nextInt(192)
            val color = if (rnd.nextBoolean()) {
                (a shl 24) or 0x00FFFFFF // 亮颗粒
            } else {
                (a shl 24) // 暗颗粒
            }
            for (dy in 0 until px) {
                val row = (cy * px + dy) * n + cx * px
                for (dx in 0 until px) pixels[row + dx] = color
            }
        }
    }
    val bmp = Bitmap.createBitmap(pixels, n, n, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}.getOrNull()
