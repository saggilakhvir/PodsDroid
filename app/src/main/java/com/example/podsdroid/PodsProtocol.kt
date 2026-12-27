package com.example.podsdroid

enum class AirPodsFormFactor {
    PODS,
    PRO,
    MAX,
    BEATS,
}

data class AirPodsModel(
    val code: Int,
    val displayName: String,
    val formFactor: AirPodsFormFactor,
    val supportsNoiseControl: Boolean,
    val supportsAdaptiveAudio: Boolean,
    val hasCase: Boolean = true,
) {
    companion object {
        val UNKNOWN = AirPodsModel(
            code = -1,
            displayName = "AirPods",
            formFactor = AirPodsFormFactor.PODS,
            supportsNoiseControl = false,
            supportsAdaptiveAudio = false,
            hasCase = true,
        )

        private val byCode = listOf(
            AirPodsModel(0x0220, "AirPods (1st gen)", AirPodsFormFactor.PODS, false, false),
            AirPodsModel(0x0F20, "AirPods (2nd gen)", AirPodsFormFactor.PODS, false, false),
            AirPodsModel(0x1320, "AirPods (3rd gen)", AirPodsFormFactor.PODS, false, false),
            AirPodsModel(0x1920, "AirPods 4", AirPodsFormFactor.PODS, false, false),
            AirPodsModel(0x1B20, "AirPods 4 (ANC)", AirPodsFormFactor.PRO, true, true),
            AirPodsModel(0x0E20, "AirPods Pro", AirPodsFormFactor.PRO, true, false),
            AirPodsModel(0x1420, "AirPods Pro 2 (Lightning)", AirPodsFormFactor.PRO, true, true),
            AirPodsModel(0x2420, "AirPods Pro 2 (USB-C)", AirPodsFormFactor.PRO, true, true),
            AirPodsModel(0x0A20, "AirPods Max (Lightning)", AirPodsFormFactor.MAX, true, false, hasCase = false),
            AirPodsModel(0x1F20, "AirPods Max (USB-C)", AirPodsFormFactor.MAX, true, false, hasCase = false),
            AirPodsModel(0x0320, "Powerbeats3", AirPodsFormFactor.BEATS, false, false, hasCase = false),
            AirPodsModel(0x0520, "BeatsX", AirPodsFormFactor.BEATS, false, false, hasCase = false),
            AirPodsModel(0x0620, "Beats Solo3", AirPodsFormFactor.BEATS, false, false, hasCase = false),
            AirPodsModel(0x0920, "Beats Studio3", AirPodsFormFactor.BEATS, true, false, hasCase = false),
            AirPodsModel(0x0B20, "Powerbeats Pro", AirPodsFormFactor.BEATS, false, false),
            AirPodsModel(0x0C20, "Beats Solo Pro", AirPodsFormFactor.BEATS, true, false, hasCase = false),
            AirPodsModel(0x1020, "Beats Flex", AirPodsFormFactor.BEATS, false, false, hasCase = false),
            AirPodsModel(0x1120, "Beats Studio Buds", AirPodsFormFactor.BEATS, true, false),
            AirPodsModel(0x1220, "Beats Fit Pro", AirPodsFormFactor.BEATS, true, false),
            AirPodsModel(0x1620, "Beats Studio Buds+", AirPodsFormFactor.BEATS, true, false),
            AirPodsModel(0x1720, "Beats Studio Pro", AirPodsFormFactor.BEATS, true, false, hasCase = false),
        ).associateBy { it.code }

        fun fromBytes(b3: Byte, b4: Byte): AirPodsModel {
            val code = ((b3.toInt() and 0xFF) shl 8) or (b4.toInt() and 0xFF)
            return byCode[code] ?: UNKNOWN.copy(code = code)
        }

        fun fromModelNumber(modelNumber: String): AirPodsModel? = when (modelNumber.trim().uppercase()) {
            "A1523", "A1722" -> byCode[0x0220]
            "A2031", "A2032" -> byCode[0x0F20]
            "A2564", "A2565", "A2566" -> byCode[0x1320]
            "A3050", "A3053", "A3054" -> byCode[0x1920]
            "A3055", "A3056", "A3057" -> byCode[0x1B20]
            "A2083", "A2084", "A2190" -> byCode[0x0E20]
            "A2698", "A2699", "A2931", "A2700" -> byCode[0x1420]
            "A3047", "A3048", "A3049", "A2968" -> byCode[0x2420]
            "A2096" -> byCode[0x0A20]
            "A3184" -> byCode[0x1F20]
            else -> null
        }
    }
}

enum class PodsColor(val code: Int, val label: String) {
    WHITE(0x00, "White"),
    BLACK(0x01, "Black"),
    RED(0x02, "Red"),
    BLUE(0x03, "Blue"),
    PINK(0x04, "Pink"),
    GRAY(0x05, "Gray"),
    SILVER(0x06, "Silver"),
    GOLD(0x07, "Gold"),
    ROSE_GOLD(0x08, "Rose Gold"),
    SPACE_GRAY(0x09, "Space Gray"),
    DARK_BLUE(0x0A, "Dark Blue"),
    YELLOW(0x0B, "Yellow"),
    UNKNOWN(-1, "Default");

    companion object {
        fun fromByte(b: Byte): PodsColor {
            val v = b.toInt() and 0xFF
            return entries.firstOrNull { it.code == v } ?: UNKNOWN
        }
    }
}

data class PodsStatus(
    val model: AirPodsModel = AirPodsModel.UNKNOWN,
    val color: PodsColor = PodsColor.WHITE,
    val left: Int? = null,
    val right: Int? = null,
    val case: Int? = null,
    val leftCharging: Boolean = false,
    val rightCharging: Boolean = false,
    val caseCharging: Boolean = false,
    val leftInEar: Boolean = false,
    val rightInEar: Boolean = false,
    val leftInCase: Boolean = false,
    val rightInCase: Boolean = false,
    val leftLive: Boolean = true,
    val rightLive: Boolean = true,
    val caseLive: Boolean = true,
    val flipBit: Boolean = false,
    val lidOpenCount: Int? = null,
    val rssi: Int = 0,
    val lastSeenMs: Long = 0L,
    val rawHex: String = "",
    val isExactFromAap: Boolean = false,
    val isDemo: Boolean = false,
) {
    val lowestPodBattery: Int?
        get() = listOfNotNull(left, right).minOrNull()

    val isSinglePodConnected: Boolean
        get() = (left != null) xor (right != null)
}

/**
 * Parses Apple's plaintext proximity-pairing BLE manufacturer payload
 * (company ID 0x004C, message type 0x07).
 *
 * Layout follows community reverse-engineering (OpenPods / LibrePods):
 *  - [0]   = 0x07 (type)
 *  - [1]   = payload length (typically 0x19)
 *  - [2]   = prefix
 *  - [3,4] = model identifier
 *  - [5]   = status flags (flip bit in bit 5; in-ear bits in low nibble)
 *  - [6]   = pod battery nibbles (0..10 -> 0..100%, 0xF -> unknown)
 *  - [7]   = charging flags (high nibble) + case battery (low nibble)
 *  - [8]   = lid open counter (optional)
 *  - [9]   = color byte (optional)
 */
object PodsProtocol {
    const val APPLE_COMPANY_ID = 0x004C
    const val PROXIMITY_PAIRING_TYPE: Byte = 0x07
    const val MIN_RSSI = -85
    const val RSSI_HYSTERESIS_DB = 10

    fun parseProximityPairing(
        data: ByteArray,
        rssi: Int,
        timestampMs: Long = System.currentTimeMillis(),
    ): PodsStatus? {
        if (data.size < 8 || data[0] != PROXIMITY_PAIRING_TYPE) return null

        fun hi(i: Int) = (data[i].toInt() shr 4) and 0xF
        fun lo(i: Int) = data[i].toInt() and 0xF
        fun pct(n: Int): Int? = if (n in 0..10) n * 10 else null

        val flip = (hi(5) and 0x02) == 0
        val inEar = lo(5)
        val leftLevel = pct(if (flip) hi(6) else lo(6))
        val rightLevel = pct(if (flip) lo(6) else hi(6))
        val caseLevel = pct(lo(7))
        val charging = hi(7)

        val model = AirPodsModel.fromBytes(data[3], data[4])
        val lidCount = if (data.size >= 9) data[8].toInt() and 0xFF else null
        val color = if (data.size >= 10) PodsColor.fromByte(data[9]) else PodsColor.WHITE

        return PodsStatus(
            model = model,
            color = color,
            left = if (model.formFactor == AirPodsFormFactor.MAX) {
                leftLevel ?: rightLevel
            } else leftLevel,
            right = if (model.formFactor == AirPodsFormFactor.MAX) null else rightLevel,
            case = if (model.hasCase) caseLevel else null,
            leftCharging = (charging and if (flip) 0x01 else 0x02) != 0,
            rightCharging = if (model.formFactor == AirPodsFormFactor.MAX) false
            else (charging and if (flip) 0x02 else 0x01) != 0,
            caseCharging = model.hasCase && (charging and 0x04) != 0,
            leftInEar = (inEar and if (flip) 0x08 else 0x02) != 0,
            rightInEar = if (model.formFactor == AirPodsFormFactor.MAX) false
            else (inEar and if (flip) 0x02 else 0x08) != 0,
            leftLive = leftLevel != null,
            rightLive = if (model.formFactor == AirPodsFormFactor.MAX) false else rightLevel != null,
            caseLive = model.hasCase && caseLevel != null,
            flipBit = flip,
            lidOpenCount = lidCount,
            rssi = rssi,
            lastSeenMs = timestampMs,
            rawHex = data.toHexString(),
            isExactFromAap = false,
            isDemo = false,
        )
    }
}

fun ByteArray.toHexString(): String = joinToString(" ") { "%02x".format(it) }
