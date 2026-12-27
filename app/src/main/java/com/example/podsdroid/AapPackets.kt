package com.example.podsdroid

enum class NoiseMode(val code: Byte, val label: String, val shortLabel: String, val description: String) {
    OFF(0x01, "Off", "Off", "No active noise control"),
    ANC(0x02, "Noise Cancellation", "ANC", "Blocks outside noise"),
    TRANSPARENCY(0x03, "Transparency", "Aware", "Lets ambient sound in"),
    ADAPTIVE(0x04, "Adaptive", "Adaptive", "Blends ANC and Transparency");

    companion object {
        fun fromByte(b: Byte): NoiseMode? = entries.firstOrNull { it.code == b }
    }
}

enum class BatteryComponent(val code: Byte) {
    SINGLE(0x01),
    RIGHT(0x02),
    LEFT(0x04),
    CASE(0x08);

    companion object {
        fun fromByte(b: Byte): BatteryComponent? = entries.firstOrNull { it.code == b }
    }
}

data class ComponentBattery(
    val component: BatteryComponent,
    val level: Int?, // 0..100 or null if disconnected
    val charging: Boolean,
    val disconnected: Boolean,
)

enum class EarState(val code: Byte) {
    IN_EAR(0x00),
    OUT_OF_EAR(0x01),
    IN_CASE(0x02),
    DISCONNECTED(0x03);

    companion object {
        fun fromByte(b: Byte): EarState? = entries.firstOrNull { it.code == b }
    }
}

sealed interface AapEvent {
    data class NoiseModeChanged(val mode: NoiseMode) : AapEvent
    data class BatteryUpdated(val items: List<ComponentBattery>) : AapEvent
    data class EarDetectionChanged(val primary: EarState?, val secondary: EarState?) : AapEvent
    data class ConversationAwarenessChanged(val enabled: Boolean) : AapEvent
    data class ConversationAwarenessSpeaking(val stateCode: Int) : AapEvent
    data class AdaptiveNoiseLevelChanged(val level: Int) : AapEvent
    data class PersonalizedVolumeChanged(val enabled: Boolean) : AapEvent
    data class OneBudAncChanged(val enabled: Boolean) : AapEvent
    data class DeviceInfoReceived(
        val name: String?,
        val modelNumber: String?,
        val manufacturer: String?,
    ) : AapEvent
}

enum class PacketDirection(val tag: String) {
    TX("TX"),
    RX("RX"),
    INFO("INFO"),
    ERROR("ERR"),
}

data class PacketLogEntry(
    val timestampMs: Long,
    val direction: PacketDirection,
    val message: String,
    val detail: String? = null,
)

/**
 * Apple Accessory Protocol (AAP) packet builders and parsers.
 * Formats follow community reverse-engineering (OpenPods / LibrePods)
 * and should be verified against your specific AirPods firmware.
 */
object AapPackets {
    const val L2CAP_PSM = 0x1001

    private const val OPCODE_BATTERY: Byte = 0x04
    private const val OPCODE_EAR_DETECTION: Byte = 0x06
    private const val OPCODE_CONFIG: Byte = 0x09
    private const val OPCODE_METADATA: Byte = 0x1D
    private const val OPCODE_CONV_AWARENESS_STATE: Byte = 0x4B

    private const val SETTING_NOISE_MODE: Byte = 0x0D
    private const val SETTING_ONE_BUD_ANC: Byte = 0x1B
    private const val SETTING_PERSONALIZED_VOLUME: Byte = 0x26
    private const val SETTING_CONVERSATION_AWARENESS: Byte = 0x28
    private const val SETTING_ADAPTIVE_NOISE_LEVEL: Byte = 0x2E

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    fun handshake(): ByteArray = bytes(
        0x00, 0x00, 0x04, 0x00,
        0x01, 0x00, 0x02, 0x00,
        0x00, 0x00, 0x00, 0x00,
        0x00, 0x00, 0x00, 0x00,
    )

    fun enableFeatures(): ByteArray = bytes(
        0x04, 0x00, 0x04, 0x00,
        0x4D, 0x00, 0xFF, 0x00,
        0x00, 0x00, 0x00, 0x00,
        0x00, 0x00,
    )

    fun subscribeNotifications(): ByteArray = bytes(
        0x04, 0x00, 0x04, 0x00,
        0x0F, 0x00, 0xFF, 0xFF,
        0xFF, 0xFF,
    )

    fun setNoiseMode(mode: NoiseMode): ByteArray = bytes(
        0x04, 0x00, 0x04, 0x00,
        OPCODE_CONFIG.toInt(), 0x00,
        SETTING_NOISE_MODE.toInt(),
        mode.code.toInt(),
        0x00, 0x00, 0x00,
    )

    fun setConversationAwareness(enabled: Boolean): ByteArray = bytes(
        0x04, 0x00, 0x04, 0x00,
        OPCODE_CONFIG.toInt(), 0x00,
        SETTING_CONVERSATION_AWARENESS.toInt(),
        if (enabled) 0x01 else 0x02,
        0x00, 0x00, 0x00,
    )

    fun setAdaptiveNoiseLevel(level: Int): ByteArray = bytes(
        0x04, 0x00, 0x04, 0x00,
        OPCODE_CONFIG.toInt(), 0x00,
        SETTING_ADAPTIVE_NOISE_LEVEL.toInt(),
        level.coerceIn(0, 100),
        0x00, 0x00, 0x00,
    )

    fun setPersonalizedVolume(enabled: Boolean): ByteArray = bytes(
        0x04, 0x00, 0x04, 0x00,
        OPCODE_CONFIG.toInt(), 0x00,
        SETTING_PERSONALIZED_VOLUME.toInt(),
        if (enabled) 0x01 else 0x02,
        0x00, 0x00, 0x00,
    )

    fun setOneBudAnc(enabled: Boolean): ByteArray = bytes(
        0x04, 0x00, 0x04, 0x00,
        OPCODE_CONFIG.toInt(), 0x00,
        SETTING_ONE_BUD_ANC.toInt(),
        if (enabled) 0x01 else 0x02,
        0x00, 0x00, 0x00,
    )

    /**
     * Parses a single AAP frame read from the L2CAP input stream.
     * Returns null for unrecognized or malformed frames.
     */
    fun parse(packet: ByteArray): AapEvent? {
        if (packet.size < 7) return null
        if (packet[0] != 0x04.toByte() || packet[1] != 0x00.toByte() ||
            packet[2] != 0x04.toByte() || packet[3] != 0x00.toByte()
        ) return null

        val opcode = packet[4]
        return when (opcode) {
            OPCODE_CONFIG -> parseConfigEvent(packet)
            OPCODE_BATTERY -> parseBatteryEvent(packet)
            OPCODE_EAR_DETECTION -> parseEarDetectionEvent(packet)
            OPCODE_METADATA -> parseMetadataEvent(packet)
            OPCODE_CONV_AWARENESS_STATE -> parseConversationAwarenessState(packet)
            else -> null
        }
    }

    private fun parseConfigEvent(packet: ByteArray): AapEvent? {
        if (packet.size < 8) return null
        val setting = packet[6]
        val value = packet[7]
        return when (setting) {
            SETTING_NOISE_MODE -> NoiseMode.fromByte(value)?.let(AapEvent::NoiseModeChanged)
            SETTING_CONVERSATION_AWARENESS -> AapEvent.ConversationAwarenessChanged(value == 0x01.toByte())
            SETTING_ADAPTIVE_NOISE_LEVEL -> {
                val level = (value.toInt() and 0xFF).coerceIn(0, 100)
                AapEvent.AdaptiveNoiseLevelChanged(level)
            }
            SETTING_PERSONALIZED_VOLUME -> AapEvent.PersonalizedVolumeChanged(value == 0x01.toByte())
            SETTING_ONE_BUD_ANC -> AapEvent.OneBudAncChanged(value == 0x01.toByte())
            else -> null
        }
    }

    private fun parseBatteryEvent(packet: ByteArray): AapEvent? {
        val count = packet[6].toInt() and 0xFF
        if (count == 0) return null
        val items = mutableListOf<ComponentBattery>()
        var offset = 7
        repeat(count) {
            if (offset + 4 >= packet.size) return@repeat
            val comp = BatteryComponent.fromByte(packet[offset])
            val levelByte = packet[offset + 2].toInt() and 0xFF
            val statusByte = packet[offset + 3].toInt() and 0xFF
            offset += 5
            if (comp != null) {
                val disconnected = statusByte == 0x04 || levelByte > 100
                val charging = statusByte == 0x01
                items += ComponentBattery(
                    component = comp,
                    level = if (disconnected) null else levelByte.coerceIn(0, 100),
                    charging = charging,
                    disconnected = disconnected,
                )
            }
        }
        return if (items.isNotEmpty()) AapEvent.BatteryUpdated(items) else null
    }

    private fun parseEarDetectionEvent(packet: ByteArray): AapEvent? {
        if (packet.size < 8) return null
        val primary = EarState.fromByte(packet[6])
        val secondary = EarState.fromByte(packet[7])
        return AapEvent.EarDetectionChanged(primary, secondary)
    }

    private fun parseConversationAwarenessState(packet: ByteArray): AapEvent? {
        // Real AirPods Pro 2 frame: 04 00 04 00 4b 00 02 00 01 <state>
        // Observed states: 0x01/0x02 = speaking (duck volume), 0x03..0x07 = active/transition, 0x08/0x09 = ended (restore)
        if (packet.size < 10 || packet[6] != 0x02.toByte() || packet[8] != 0x01.toByte()) return null
        return AapEvent.ConversationAwarenessSpeaking(packet[9].toInt() and 0xFF)
    }

    private fun parseMetadataEvent(packet: ByteArray): AapEvent? {
        // Real AirPods Pro metadata frame: 04 00 04 00 1d 00 02 <len> 00 04 00 20 <name\0><model\0><mfg\0>...
        if (packet.size < 16) return null
        val strings = mutableListOf<String>()
        var start = 12
        var i = 12
        while (i < packet.size && strings.size < 3) {
            if (packet[i] == 0.toByte()) {
                if (i > start) {
                    val str = packet.copyOfRange(start, i).toString(Charsets.UTF_8).trim()
                    if (str.isNotEmpty() && str.all { it.code in 0x20..0x7E }) {
                        strings += str
                    }
                }
                start = i + 1
            }
            i++
        }
        if (strings.isEmpty()) return null
        return AapEvent.DeviceInfoReceived(
            name = strings.getOrNull(0),
            modelNumber = strings.getOrNull(1),
            manufacturer = strings.getOrNull(2),
        )
    }
}
