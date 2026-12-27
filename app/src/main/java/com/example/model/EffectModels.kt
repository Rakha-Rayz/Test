package com.example.model

enum class EffectTier(val label: String) {
    ESSENTIAL("Essential"),
    PRO("Pro Processing"),
}

data class EffectParamSpec(
    val key: String,
    val label: String,
    val min: Float = 0f,
    val max: Float = 1f,
    val defaultValue: Float = 0.5f,
    val unit: String = "%",
)

data class EffectBuiltInPreset(
    val name: String,
    val wetDry: Float,
    val params: Map<String, Float>,
)

enum class EffectType(
    val displayName: String,
    val tier: EffectTier,
    val shortDesc: String,
    val defaultWetDry: Float,
    val params: List<EffectParamSpec>,
    val presets: List<EffectBuiltInPreset>,
) {
    REVERB(
        displayName = "Reverb",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Stereo algorithmic room & hall ambience",
        defaultWetDry = 0.32f,
        params = listOf(
            EffectParamSpec("roomSize", "Room Size", 0.1f, 1f, 0.62f, "%"),
            EffectParamSpec("damping", "Damping", 0f, 1f, 0.38f, "%"),
            EffectParamSpec("preDelay", "Pre-Delay", 0f, 1f, 0.18f, "ms"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Warm Studio Room", 0.28f, mapOf("roomSize" to 0.45f, "damping" to 0.48f, "preDelay" to 0.12f)),
            EffectBuiltInPreset("Cathedral Hall", 0.48f, mapOf("roomSize" to 0.90f, "damping" to 0.26f, "preDelay" to 0.32f)),
        ),
    ),
    DELAY(
        displayName = "Delay",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Clean stereo rhythmic delay line",
        defaultWetDry = 0.28f,
        params = listOf(
            EffectParamSpec("time", "Delay Time", 0.05f, 1f, 0.38f, "s"),
            EffectParamSpec("feedback", "Feedback", 0f, 0.88f, 0.42f, "%"),
            EffectParamSpec("tone", "Tone", 0.1f, 1f, 0.68f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Slapback", 0.26f, mapOf("time" to 0.14f, "feedback" to 0.20f, "tone" to 0.72f)),
            EffectBuiltInPreset("Quarter Pulse", 0.34f, mapOf("time" to 0.50f, "feedback" to 0.52f, "tone" to 0.58f)),
        ),
    ),
    ECHO(
        displayName = "Echo",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Warm tape-style dark feedback echo",
        defaultWetDry = 0.30f,
        params = listOf(
            EffectParamSpec("time", "Tape Speed", 0.08f, 1f, 0.46f, "s"),
            EffectParamSpec("feedback", "Repeats", 0f, 0.9f, 0.54f, "%"),
            EffectParamSpec("warmth", "Tape Warmth", 0f, 1f, 0.68f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Dub Space", 0.40f, mapOf("time" to 0.55f, "feedback" to 0.68f, "warmth" to 0.80f)),
        ),
    ),
    CHORUS(
        displayName = "Chorus",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Lush dual-voice stereo pitch modulation",
        defaultWetDry = 0.42f,
        params = listOf(
            EffectParamSpec("rate", "Rate", 0.05f, 1f, 0.28f, "Hz"),
            EffectParamSpec("depth", "Depth", 0f, 1f, 0.56f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("80s Juno Lush", 0.48f, mapOf("rate" to 0.24f, "depth" to 0.68f)),
        ),
    ),
    FLANGER(
        displayName = "Flanger",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Sweeping jet comb-filter modulation",
        defaultWetDry = 0.45f,
        params = listOf(
            EffectParamSpec("rate", "Sweep Rate", 0.05f, 1f, 0.22f, "Hz"),
            EffectParamSpec("depth", "Depth", 0f, 1f, 0.64f, "%"),
            EffectParamSpec("feedback", "Resonance", 0f, 0.85f, 0.48f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Liquid Jet", 0.50f, mapOf("rate" to 0.18f, "depth" to 0.72f, "feedback" to 0.55f)),
        ),
    ),
    PHASER(
        displayName = "Phaser",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "All-pass notch phase shifter",
        defaultWetDry = 0.45f,
        params = listOf(
            EffectParamSpec("rate", "Rate", 0.05f, 1f, 0.30f, "Hz"),
            EffectParamSpec("depth", "Depth", 0f, 1f, 0.62f, "%"),
            EffectParamSpec("feedback", "Feedback", 0f, 0.85f, 0.40f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Rhodes Swirl", 0.46f, mapOf("rate" to 0.22f, "depth" to 0.66f, "feedback" to 0.45f)),
        ),
    ),
    DISTORTION(
        displayName = "Distortion",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Aggressive asymmetric waveshaper drive",
        defaultWetDry = 0.60f,
        params = listOf(
            EffectParamSpec("drive", "Drive", 0.05f, 1f, 0.55f, "%"),
            EffectParamSpec("tone", "Tone", 0.1f, 1f, 0.62f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Crunch Lead", 0.65f, mapOf("drive" to 0.58f, "tone" to 0.65f)),
            EffectBuiltInPreset("Fuzz Wall", 0.82f, mapOf("drive" to 0.90f, "tone" to 0.50f)),
        ),
    ),
    SATURATION(
        displayName = "Saturation",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Warm analog console harmonic tape drive",
        defaultWetDry = 0.45f,
        params = listOf(
            EffectParamSpec("drive", "Analog Drive", 0.05f, 1f, 0.38f, "%"),
            EffectParamSpec("warmth", "Even Harmonics", 0f, 1f, 0.64f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Console Tape", 0.40f, mapOf("drive" to 0.34f, "warmth" to 0.72f)),
        ),
    ),
    COMPRESSOR(
        displayName = "Compressor",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Dynamic peak control & sustain glue",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("threshold", "Threshold", 0.1f, 0.95f, 0.48f, "dB"),
            EffectParamSpec("ratio", "Ratio", 0.1f, 1f, 0.45f, ":1"),
            EffectParamSpec("makeup", "Makeup Gain", 0f, 1f, 0.35f, "dB"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Vocal Glue", 1.0f, mapOf("threshold" to 0.44f, "ratio" to 0.42f, "makeup" to 0.36f)),
            EffectBuiltInPreset("Drum Punch", 1.0f, mapOf("threshold" to 0.38f, "ratio" to 0.64f, "makeup" to 0.48f)),
        ),
    ),
    LIMITER(
        displayName = "Limiter",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Zero-overshoot peak ceiling maximizer",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("ceiling", "Ceiling", 0.2f, 0.99f, 0.92f, "dB"),
            EffectParamSpec("gain", "Input Boost", 0f, 1f, 0.30f, "dB"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Clean Brickwall", 1.0f, mapOf("ceiling" to 0.94f, "gain" to 0.28f)),
        ),
    ),
    NOISE_GATE(
        displayName = "Noise Gate",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Silences background room hiss below threshold",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("threshold", "Gate Thresh", 0.01f, 0.6f, 0.12f, "dB"),
            EffectParamSpec("release", "Release", 0.05f, 1f, 0.35f, "ms"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Mic Clean", 1.0f, mapOf("threshold" to 0.10f, "release" to 0.30f)),
        ),
    ),
    EQUALIZER(
        displayName = "Equalizer",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "3-Band musical Low / Mid / High tone shaper",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("low", "Low Shelf", 0f, 1f, 0.52f, "dB"),
            EffectParamSpec("mid", "Mid Bell", 0f, 1f, 0.50f, "dB"),
            EffectParamSpec("high", "High Air", 0f, 1f, 0.55f, "dB"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Warm Clarity", 1.0f, mapOf("low" to 0.58f, "mid" to 0.44f, "high" to 0.64f)),
        ),
    ),
    PITCH_SHIFTER(
        displayName = "Pitch Shifter",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Real-time semitone harmonic transposition",
        defaultWetDry = 0.65f,
        params = listOf(
            EffectParamSpec("semitones", "Shift", 0f, 1f, 0.50f, "st"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Octave Up", 0.50f, mapOf("semitones" to 1.0f)),
            EffectBuiltInPreset("Octave Sub", 0.45f, mapOf("semitones" to 0.0f)),
        ),
    ),
    AUTO_TUNE(
        displayName = "Auto-Tune",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Scale-locked vocal & lead pitch stabilization",
        defaultWetDry = 0.85f,
        params = listOf(
            EffectParamSpec("retuneSpeed", "Retune Speed", 0.05f, 1f, 0.72f, "%"),
            EffectParamSpec("humanize", "Humanize", 0f, 1f, 0.25f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Modern Pop Tight", 0.90f, mapOf("retuneSpeed" to 0.92f, "humanize" to 0.12f)),
            EffectBuiltInPreset("Natural Polish", 0.70f, mapOf("retuneSpeed" to 0.48f, "humanize" to 0.52f)),
        ),
    ),
    STEREO_WIDTH(
        displayName = "Stereo Width",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Mid-Side spatial stereo field imager",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("width", "Width", 0f, 1f, 0.68f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Wide Horizon", 1.0f, mapOf("width" to 0.82f)),
            EffectBuiltInPreset("Mono Focus", 1.0f, mapOf("width" to 0.12f)),
        ),
    ),
    TREMOLO(
        displayName = "Tremolo",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Rhythmic amplitude pulse modulation",
        defaultWetDry = 0.65f,
        params = listOf(
            EffectParamSpec("rate", "Speed", 0.05f, 1f, 0.40f, "Hz"),
            EffectParamSpec("depth", "Depth", 0f, 1f, 0.62f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Vintage Amp", 0.70f, mapOf("rate" to 0.35f, "depth" to 0.58f)),
        ),
    ),
    VIBRATO(
        displayName = "Vibrato",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Expressive analog pitch wobble",
        defaultWetDry = 0.75f,
        params = listOf(
            EffectParamSpec("rate", "Rate", 0.05f, 1f, 0.42f, "Hz"),
            EffectParamSpec("depth", "Depth", 0f, 1f, 0.36f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Lo-Fi Tape Drift", 0.80f, mapOf("rate" to 0.28f, "depth" to 0.42f)),
        ),
    ),
    FILTER(
        displayName = "Filter",
        tier = EffectTier.ESSENTIAL,
        shortDesc = "Resonant sweeping low-pass / high-pass filter",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("cutoff", "Cutoff", 0.05f, 1f, 0.66f, "Hz"),
            EffectParamSpec("resonance", "Resonance", 0f, 0.9f, 0.32f, "Q"),
            EffectParamSpec("mode", "LP / HP", 0f, 1f, 0.0f, ""),
        ),
        presets = listOf(
            EffectBuiltInPreset("Warm Low-Pass", 1.0f, mapOf("cutoff" to 0.48f, "resonance" to 0.35f, "mode" to 0f)),
        ),
    ),

    // Professional Processing (8)
    PARAMETRIC_EQ(
        displayName = "Parametric EQ",
        tier = EffectTier.PRO,
        shortDesc = "4-Band surgical frequency sculpt & mud cut",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("sub", "60Hz Sub", 0f, 1f, 0.50f, "dB"),
            EffectParamSpec("lowMid", "250Hz Mud", 0f, 1f, 0.42f, "dB"),
            EffectParamSpec("presence", "3kHz Pres", 0f, 1f, 0.58f, "dB"),
            EffectParamSpec("air", "10kHz Air", 0f, 1f, 0.60f, "dB"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Mix Clarity", 1.0f, mapOf("sub" to 0.52f, "lowMid" to 0.38f, "presence" to 0.62f, "air" to 0.64f)),
        ),
    ),
    MULTIBAND_COMP(
        displayName = "Multiband Comp",
        tier = EffectTier.PRO,
        shortDesc = "3-Band crossover dynamic leveling",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("lowComp", "Low Comp", 0f, 1f, 0.45f, "%"),
            EffectParamSpec("midComp", "Mid Comp", 0f, 1f, 0.42f, "%"),
            EffectParamSpec("highComp", "High Comp", 0f, 1f, 0.48f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Balanced Master", 1.0f, mapOf("lowComp" to 0.50f, "midComp" to 0.44f, "highComp" to 0.52f)),
        ),
    ),
    DE_ESSER(
        displayName = "De-Esser",
        tier = EffectTier.PRO,
        shortDesc = "Tames harsh 6–9kHz vocal sibilance",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("sensitivity", "Sensitivity", 0f, 1f, 0.52f, "%"),
            EffectParamSpec("reduction", "Reduction", 0f, 1f, 0.45f, "dB"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Smooth Vocal", 1.0f, mapOf("sensitivity" to 0.55f, "reduction" to 0.48f)),
        ),
    ),
    TRANSIENT_SHAPER(
        displayName = "Transient Shaper",
        tier = EffectTier.PRO,
        shortDesc = "Sculpt drum attack punch & sustain tail",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("attack", "Attack Punch", 0f, 1f, 0.64f, "%"),
            EffectParamSpec("sustain", "Sustain Tail", 0f, 1f, 0.44f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Snappy Percs", 1.0f, mapOf("attack" to 0.72f, "sustain" to 0.36f)),
        ),
    ),
    EXCITER(
        displayName = "Exciter",
        tier = EffectTier.PRO,
        shortDesc = "High-frequency harmonic shimmer & presence",
        defaultWetDry = 0.38f,
        params = listOf(
            EffectParamSpec("harmonics", "Harmonics", 0f, 1f, 0.56f, "%"),
            EffectParamSpec("air", "Brightness", 0f, 1f, 0.64f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Silk Sparkle", 0.36f, mapOf("harmonics" to 0.58f, "air" to 0.70f)),
        ),
    ),
    SIDECHAIN_COMP(
        displayName = "Sidechain Comp",
        tier = EffectTier.PRO,
        shortDesc = "Beat-synced rhythmic pumping ducking envelope",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("depth", "Duck Depth", 0f, 1f, 0.62f, "%"),
            EffectParamSpec("release", "Recovery", 0.1f, 1f, 0.45f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("EDM Pump", 1.0f, mapOf("depth" to 0.76f, "release" to 0.42f)),
            EffectBuiltInPreset("Subtle Pocket", 1.0f, mapOf("depth" to 0.38f, "release" to 0.55f)),
        ),
    ),
    CONVOLUTION_REVERB(
        displayName = "Convolution Reverb",
        tier = EffectTier.PRO,
        shortDesc = "Acoustic space impulse reflections + lush tail",
        defaultWetDry = 0.34f,
        params = listOf(
            EffectParamSpec("space", "Space Size", 0.1f, 1f, 0.70f, "%"),
            EffectParamSpec("earlyRef", "Early Reflections", 0f, 1f, 0.58f, "%"),
            EffectParamSpec("damping", "HF Damping", 0f, 1f, 0.35f, "%"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Scoring Stage", 0.38f, mapOf("space" to 0.78f, "earlyRef" to 0.62f, "damping" to 0.30f)),
        ),
    ),
    MASTERING_CHAIN(
        displayName = "Mastering Chain",
        tier = EffectTier.PRO,
        shortDesc = "All-in-one EQ, Glue Comp, Width & Ceiling",
        defaultWetDry = 1.0f,
        params = listOf(
            EffectParamSpec("warmth", "Warmth", 0f, 1f, 0.54f, "%"),
            EffectParamSpec("clarity", "Clarity", 0f, 1f, 0.58f, "%"),
            EffectParamSpec("glue", "Glue Comp", 0f, 1f, 0.46f, "%"),
            EffectParamSpec("loudness", "Loudness", 0f, 1f, 0.52f, "LUFS"),
        ),
        presets = listOf(
            EffectBuiltInPreset("Streaming Ready", 1.0f, mapOf("warmth" to 0.56f, "clarity" to 0.62f, "glue" to 0.48f, "loudness" to 0.58f)),
            EffectBuiltInPreset("Warm Analog Master", 1.0f, mapOf("warmth" to 0.70f, "clarity" to 0.52f, "glue" to 0.54f, "loudness" to 0.48f)),
        ),
    ),
    ;

    companion object {
        fun byName(raw: String): EffectType {
            val norm = raw.trim().uppercase().replace(" ", "_").replace("-", "_")
            return entries.firstOrNull { it.name == norm }
                ?: entries.firstOrNull { it.displayName.equals(raw.trim(), ignoreCase = true) }
                ?: REVERB
        }
    }
}

data class EffectInstance(
    val id: String,
    val type: EffectType,
    val bypassed: Boolean = false,
    val wetDry: Float = type.defaultWetDry,
    val params: Map<String, Float> = type.params.associate { it.key to it.defaultValue },
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id,
        "effectType" to type.name,
        "bypassed" to bypassed,
        "wetDry" to wetDry.toDouble(),
        "params" to params.mapValues { it.value.toDouble() },
    )

    companion object {
        fun fromFirestoreMap(map: Map<String, Any?>): EffectInstance {
            val type = EffectType.byName(map["effectType"] as? String ?: "REVERB")
            val rawParams = map["params"] as? Map<*, *>
            val parsedParams = type.params.associate { spec ->
                val v = (rawParams?.get(spec.key) as? Number)?.toFloat() ?: spec.defaultValue
                spec.key to v.coerceIn(spec.min, spec.max)
            }
            return EffectInstance(
                id = map["id"] as? String ?: "fx_${System.nanoTime()}",
                type = type,
                bypassed = map["bypassed"] as? Boolean ?: false,
                wetDry = ((map["wetDry"] as? Number)?.toFloat() ?: type.defaultWetDry).coerceIn(0f, 1f),
                params = parsedParams,
            )
        }
    }
}
