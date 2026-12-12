package com.example.ui.tools.radix

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.datamatrix.encoder.SymbolShapeHint
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

enum class CodeFormatOption(
    val shortLabel: String,
    val fullLabel: String,
    val zxingFormat: BarcodeFormat,
    val isTwoDimensional: Boolean
) {
    QR_CODE("QR Code", "QR Code 二维码", BarcodeFormat.QR_CODE, true),
    DATA_MATRIX("DataMatrix", "Data Matrix 矩阵码", BarcodeFormat.DATA_MATRIX, true),
    CODE_128("Code 128", "Code 128 一维条码", BarcodeFormat.CODE_128, false),
    EAN_13("EAN-13", "EAN-13 商品条码", BarcodeFormat.EAN_13, false);

    companion object {
        fun fromNameOrDefault(name: String): CodeFormatOption =
            entries.firstOrNull { it.name == name } ?: QR_CODE
    }
}

sealed interface BarcodeRenderResult {
    data class Success(
        val bitmap: ImageBitmap,
        val encodedText: String,
        val format: CodeFormatOption,
        val infoNote: String? = null
    ) : BarcodeRenderResult

    data class FormatHint(
        val title: String,
        val message: String,
        val suggestedFixContent: String? = null,
        val suggestedFixLabel: String? = null
    ) : BarcodeRenderResult
}

object BarcodeGenerator {

    const val SAMPLE_EAN13 = "6901234567892"

    fun computeEan13CheckDigit(twelveDigits: String): Int {
        var sum = 0
        for (i in 0 until 12) {
            val digit = twelveDigits[i] - '0'
            sum += if (i % 2 == 0) digit else digit * 3
        }
        return (10 - (sum % 10)) % 10
    }

    fun generate(rawContent: String, format: CodeFormatOption): BarcodeRenderResult {
        val content = rawContent.trim()
        if (content.isEmpty()) {
            return BarcodeRenderResult.FormatHint(
                title = "内容为空",
                message = "点击下方「编辑内容」输入文本、网址或编号即可离线生成码图。"
            )
        }

        return when (format) {
            CodeFormatOption.QR_CODE -> encodeQrCode(content)
            CodeFormatOption.DATA_MATRIX -> encodeDataMatrix(content)
            CodeFormatOption.CODE_128 -> encodeCode128(content)
            CodeFormatOption.EAN_13 -> encodeEan13(content)
        }
    }

    private fun encodeQrCode(content: String): BarcodeRenderResult {
        if (content.length > 1200) {
            return BarcodeRenderResult.FormatHint(
                title = "内容过长",
                message = "为确保屏幕扫码识别率，建议将 QR Code 内容控制在 1200 字符以内。"
            )
        }
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 0
            )
            val matrix = MultiFormatWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                512,
                512,
                hints
            )
            BarcodeRenderResult.Success(
                bitmap = bitMatrixToImageBitmap(matrix),
                encodedText = content,
                format = CodeFormatOption.QR_CODE
            )
        }.getOrElse {
            BarcodeRenderResult.FormatHint(
                title = "无法生成 QR Code",
                message = "当前输入内容超出编码范围，请精简文本后重试。"
            )
        }
    }

    private fun encodeDataMatrix(content: String): BarcodeRenderResult {
        if (content.any { it.code > 255 }) {
            return BarcodeRenderResult.FormatHint(
                title = "包含不支持的字符",
                message = "Data Matrix 工业矩阵码仅支持 ASCII 及拉丁字符，不支持中文。请切换 QR Code 或修改为英文/数字。"
            )
        }
        if (content.length > 500) {
            return BarcodeRenderResult.FormatHint(
                title = "内容过长",
                message = "建议将 Data Matrix 内容控制在 500 字符以内，以保证扫码枪清晰识别。"
            )
        }
        return runCatching {
            val hints = mapOf(
                EncodeHintType.DATA_MATRIX_SHAPE to SymbolShapeHint.FORCE_SQUARE,
                EncodeHintType.MARGIN to 0
            )
            val matrix = MultiFormatWriter().encode(
                content,
                BarcodeFormat.DATA_MATRIX,
                0,
                0,
                hints
            )
            BarcodeRenderResult.Success(
                bitmap = bitMatrixToImageBitmap(matrix),
                encodedText = content,
                format = CodeFormatOption.DATA_MATRIX
            )
        }.getOrElse {
            BarcodeRenderResult.FormatHint(
                title = "无法生成 Data Matrix",
                message = "当前内容不符合 Data Matrix 编码规范，请仅使用标准 ASCII 字符。"
            )
        }
    }

    private fun encodeCode128(content: String): BarcodeRenderResult {
        if (content.any { it.code !in 32..126 }) {
            return BarcodeRenderResult.FormatHint(
                title = "仅支持标准 ASCII 字符",
                message = "Code 128 通用一维条码仅支持英文、数字与常见半角符号，暂不支持中文或换行符。"
            )
        }
        if (content.length > 80) {
            return BarcodeRenderResult.FormatHint(
                title = "条码字符超限",
                message = "Code 128 最多支持 80 个字符，当前已输入 ${content.length} 位，请适当缩短内容。"
            )
        }
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 0
            )
            val matrix = MultiFormatWriter().encode(
                content,
                BarcodeFormat.CODE_128,
                720,
                220,
                hints
            )
            BarcodeRenderResult.Success(
                bitmap = bitMatrixToImageBitmap(matrix),
                encodedText = content,
                format = CodeFormatOption.CODE_128
            )
        }.getOrElse {
            BarcodeRenderResult.FormatHint(
                title = "无法生成 Code 128",
                message = "请检查内容是否包含非法控制字符后重试。"
            )
        }
    }

    private fun encodeEan13(content: String): BarcodeRenderResult {
        if (!content.all { it in '0'..'9' }) {
            return BarcodeRenderResult.FormatHint(
                title = "EAN-13 格式提示",
                message = "商品条码仅允许 12 或 13 位纯数字，当前内容包含非数字字符。",
                suggestedFixContent = SAMPLE_EAN13,
                suggestedFixLabel = "填入示例商品码"
            )
        }
        if (content.length < 12) {
            return BarcodeRenderResult.FormatHint(
                title = "位数不足（已输入 ${content.length} 位）",
                message = "EAN-13 需要 12 位数字（自动计算校验位）或完整 13 位商品条码数字。",
                suggestedFixContent = SAMPLE_EAN13,
                suggestedFixLabel = "填入示例商品码"
            )
        }
        if (content.length > 13) {
            return BarcodeRenderResult.FormatHint(
                title = "位数超出（已输入 ${content.length} 位）",
                message = "EAN-13 固定为 12 或 13 位纯数字，请删减多余位数。",
                suggestedFixContent = content.take(12) + computeEan13CheckDigit(content.take(12)),
                suggestedFixLabel = "截取前 12 位并生成"
            )
        }

        val final13: String
        val infoNote: String?
        if (content.length == 12) {
            val check = computeEan13CheckDigit(content)
            final13 = "$content$check"
            infoNote = "已自动计算第 13 位校验码：$check"
        } else {
            val expectedCheck = computeEan13CheckDigit(content.substring(0, 12))
            val actualCheck = content[12] - '0'
            if (actualCheck != expectedCheck) {
                val fixed = content.substring(0, 12) + expectedCheck
                return BarcodeRenderResult.FormatHint(
                    title = "EAN-13 校验位不匹配",
                    message = "第 13 位校验码应为 $expectedCheck（当前为 $actualCheck），按标准无法被扫码枪识别。",
                    suggestedFixContent = fixed,
                    suggestedFixLabel = "一键修正为 $fixed"
                )
            }
            final13 = content
            infoNote = "EAN-13 校验通过"
        }

        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 0
            )
            val matrix = MultiFormatWriter().encode(
                final13,
                BarcodeFormat.EAN_13,
                720,
                220,
                hints
            )
            BarcodeRenderResult.Success(
                bitmap = bitMatrixToImageBitmap(matrix),
                encodedText = final13,
                format = CodeFormatOption.EAN_13,
                infoNote = infoNote
            )
        }.getOrElse {
            BarcodeRenderResult.FormatHint(
                title = "无法生成 EAN-13",
                message = "请确认输入为标准 12 或 13 位数字商品条码。",
                suggestedFixContent = SAMPLE_EAN13,
                suggestedFixLabel = "填入示例商品码"
            )
        }
    }

    private fun bitMatrixToImageBitmap(matrix: BitMatrix): ImageBitmap {
        val width = matrix.width.coerceAtLeast(1)
        val height = matrix.height.coerceAtLeast(1)
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap.asImageBitmap()
    }
}
