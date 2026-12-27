package com.example.podsdroid

enum class CapabilitySource(val label: String) {
    AAP_LIVE("AAP Live"),
    MODEL_SPEC("Model spec"),
    STANDARD_BT("Standard BT"),
    UNAVAILABLE("Unsupported"),
}

data class FeatureEntry(
    val title: String,
    val description: String,
    val supported: Boolean,
    val source: CapabilitySource,
)

data class DeviceCapabilities(
    val protocolLabel: String,
    val isAppleProtocol: Boolean,
    val supportsNoiseControl: Boolean,
    val supportsAdaptiveAudio: Boolean,
    val supportsConversationAwareness: Boolean,
    val supportsPersonalizedVolume: Boolean,
    val supportsOneBudAnc: Boolean,
    val supportsEarDetection: Boolean,
    val supportsExactBattery: Boolean,
    val supportsCaseBattery: Boolean,
    val entries: List<FeatureEntry>,
) {
    companion object {
        const val SETTING_NOISE_MODE: Byte = 0x0D
        const val SETTING_ONE_BUD_ANC: Byte = 0x1B
        const val SETTING_PERSONALIZED_VOLUME: Byte = 0x26
        const val SETTING_CONVERSATION_AWARENESS: Byte = 0x28
        const val SETTING_ADAPTIVE_NOISE_LEVEL: Byte = 0x2E

        fun resolve(
            model: AirPodsModel,
            isAppleDevice: Boolean,
            aapConnected: Boolean,
            reportedSettings: Set<Byte>,
            isDemo: Boolean = false,
        ): DeviceCapabilities {
            if (isDemo) {
                return buildApple(
                    model = AirPodsModel.fromBytes(0x24, 0x20),
                    aapConnected = true,
                    reportedSettings = setOf(
                        SETTING_NOISE_MODE,
                        SETTING_ONE_BUD_ANC,
                        SETTING_PERSONALIZED_VOLUME,
                        SETTING_CONVERSATION_AWARENESS,
                        SETTING_ADAPTIVE_NOISE_LEVEL,
                    ),
                )
            }
            if (!isAppleDevice && !aapConnected && model.code < 0) {
                return DeviceCapabilities(
                    protocolLabel = "Standard Bluetooth",
                    isAppleProtocol = false,
                    supportsNoiseControl = false,
                    supportsAdaptiveAudio = false,
                    supportsConversationAwareness = false,
                    supportsPersonalizedVolume = false,
                    supportsOneBudAnc = false,
                    supportsEarDetection = false,
                    supportsExactBattery = false,
                    supportsCaseBattery = false,
                    entries = listOf(
                        FeatureEntry(
                            title = "Headset battery",
                            description = "Reported over standard Bluetooth HFP",
                            supported = true,
                            source = CapabilitySource.STANDARD_BT,
                        ),
                    ),
                )
            }
            return buildApple(model, aapConnected, reportedSettings)
        }

        private fun buildApple(
            model: AirPodsModel,
            aapConnected: Boolean,
            reportedSettings: Set<Byte>,
        ): DeviceCapabilities {
            val liveDiscovery = aapConnected && reportedSettings.isNotEmpty()
            val isPro2Or4Anc = model.supportsAdaptiveAudio
            val hasNoiseFromAap = SETTING_NOISE_MODE in reportedSettings
            val hasAdaptiveFromAap = SETTING_ADAPTIVE_NOISE_LEVEL in reportedSettings
            val hasConvFromAap = SETTING_CONVERSATION_AWARENESS in reportedSettings
            val hasVolFromAap = SETTING_PERSONALIZED_VOLUME in reportedSettings
            val hasOneBudFromAap = SETTING_ONE_BUD_ANC in reportedSettings

            // When connected over AAP and firmware has reported its config IDs, show strictly
            // what this specific device actually supports — otherwise fall back to model specs.
            val noiseControl = if (liveDiscovery) hasNoiseFromAap else model.supportsNoiseControl
            val adaptiveAudio = if (liveDiscovery) hasAdaptiveFromAap else isPro2Or4Anc
            val conversationAwareness = if (liveDiscovery) hasConvFromAap else isPro2Or4Anc
            val personalizedVolume = if (liveDiscovery) hasVolFromAap else isPro2Or4Anc
            val oneBudAnc = if (liveDiscovery) hasOneBudFromAap else (model.supportsNoiseControl && model.formFactor == AirPodsFormFactor.PRO)
            val earDetection = aapConnected || model.formFactor != AirPodsFormFactor.BEATS
            val caseBattery = model.hasCase

            fun src(aapHit: Boolean, specHit: Boolean): CapabilitySource = when {
                aapHit -> CapabilitySource.AAP_LIVE
                specHit -> CapabilitySource.MODEL_SPEC
                else -> CapabilitySource.UNAVAILABLE
            }

            val entries = listOf(
                FeatureEntry(
                    title = "Left / Right battery",
                    description = if (aapConnected) "Exact 1% steps over AAP" else "10% steps over BLE proximity",
                    supported = true,
                    source = if (aapConnected) CapabilitySource.AAP_LIVE else CapabilitySource.MODEL_SPEC,
                ),
                FeatureEntry(
                    title = "Charging case battery",
                    description = "Updates when lid is open or pod is inside",
                    supported = caseBattery,
                    source = if (caseBattery) {
                        if (aapConnected) CapabilitySource.AAP_LIVE else CapabilitySource.MODEL_SPEC
                    } else CapabilitySource.UNAVAILABLE,
                ),
                FeatureEntry(
                    title = "Noise Control (Off / ANC / Transparency)",
                    description = "Switch listening modes directly from the app",
                    supported = noiseControl,
                    source = src(hasNoiseFromAap, !liveDiscovery && model.supportsNoiseControl),
                ),
                FeatureEntry(
                    title = "Adaptive Audio",
                    description = "Blends ANC and Transparency with level tuning",
                    supported = adaptiveAudio,
                    source = src(hasAdaptiveFromAap, !liveDiscovery && isPro2Or4Anc),
                ),
                FeatureEntry(
                    title = "Conversation Awareness",
                    description = "Lowers volume and enables Transparency when speaking",
                    supported = conversationAwareness,
                    source = src(hasConvFromAap, !liveDiscovery && isPro2Or4Anc),
                ),
                FeatureEntry(
                    title = "Personalized Volume",
                    description = "Adapts volume to your surrounding environment",
                    supported = personalizedVolume,
                    source = src(hasVolFromAap, !liveDiscovery && isPro2Or4Anc),
                ),
                FeatureEntry(
                    title = "One-Bud ANC",
                    description = "Allows Noise Cancellation with a single earbud",
                    supported = oneBudAnc,
                    source = src(hasOneBudFromAap, !liveDiscovery && model.supportsNoiseControl && model.formFactor == AirPodsFormFactor.PRO),
                ),
                FeatureEntry(
                    title = "Ear detection",
                    description = "Detects In ear / In case state for each bud",
                    supported = earDetection,
                    source = src(aapConnected, earDetection),
                ),
            ).filter { it.supported }

            return DeviceCapabilities(
                protocolLabel = if (aapConnected) "Apple AAP (Live)" else "Apple AAP / BLE",
                isAppleProtocol = true,
                supportsNoiseControl = noiseControl,
                supportsAdaptiveAudio = adaptiveAudio,
                supportsConversationAwareness = conversationAwareness,
                supportsPersonalizedVolume = personalizedVolume,
                supportsOneBudAnc = oneBudAnc,
                supportsEarDetection = earDetection,
                supportsExactBattery = aapConnected,
                supportsCaseBattery = caseBattery,
                entries = entries,
            )
        }
    }
}
