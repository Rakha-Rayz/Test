package com.example.model

enum class SampleCategory(val label: String) {
    DRUMS("Drums"),
    ONE_SHOTS("One-Shots"),
    LOOPS("Loops"),
    AMBIENT("Ambient"),
    CINEMATIC("Cinematic"),
    VOCAL("Vocal"),
    INSTRUMENT("Instrument"),
    MIDI_PACKS("MIDI Packs"),
}

data class SampleItem(
    val id: String,
    val name: String,
    val category: SampleCategory,
    val bpm: Int,
    val musicalKey: String,
    val durationBeats: Float,
    val licenseInfo: String = "CC0 Studio Royalty-Free",
    val instrumentHint: String = "GRAND_PIANO",
    val isImported: Boolean = false,
    val localFilePath: String? = null,
    val midiNotes: List<MidiNote> = emptyList(),
)

object BuiltInSampleLibrary {
    val samples: List<SampleItem> = listOf(
        // Drums
        SampleItem("smp_kick_808", "Obsidian 808 Sub Kick", SampleCategory.DRUMS, 120, "C", 1f),
        SampleItem("smp_snare_crisp", "Studio Crisp Snare", SampleCategory.DRUMS, 120, "N/A", 1f),
        SampleItem("smp_hat_trap", "Glass Hi-Hat Groove", SampleCategory.DRUMS, 120, "N/A", 4f),
        SampleItem("smp_break_lofi", "Warm Dusty Break", SampleCategory.DRUMS, 90, "N/A", 8f),

        // One-Shots
        SampleItem("smp_shot_gong", "Bronze Gamelan Gong", SampleCategory.ONE_SHOTS, 118, "A", 4f),
        SampleItem("smp_shot_rim", "Woodblock & Rim Tap", SampleCategory.ONE_SHOTS, 120, "N/A", 1f),
        SampleItem("smp_shot_808_bass", "Punchy Reese Hit", SampleCategory.ONE_SHOTS, 120, "A", 2f),

        // Loops
        SampleItem("smp_loop_chord_rhodes", "Neo-Soul Rhodes Chords", SampleCategory.LOOPS, 118, "A Minor", 8f),
        SampleItem("smp_loop_arp_mint", "Emerald Pluck Arp", SampleCategory.LOOPS, 118, "A Minor", 8f),
        SampleItem("smp_loop_angklung", "Sundanese Angklung Groove", SampleCategory.LOOPS, 118, "A Minor", 8f),

        // Ambient
        SampleItem("smp_amb_rain", "Obsidian Rain Pad", SampleCategory.AMBIENT, 90, "C Minor", 16f),
        SampleItem("smp_amb_shimmer", "Emerald Shimmer Drone", SampleCategory.AMBIENT, 100, "A Minor", 16f),

        // Cinematic
        SampleItem("smp_cin_impact", "Sub Braam Impact", SampleCategory.CINEMATIC, 110, "D Minor", 4f),
        SampleItem("smp_cin_strings", "Warm Viola Swell", SampleCategory.CINEMATIC, 118, "A Minor", 8f),

        // Vocal
        SampleItem("smp_vox_chop", "Ethereal Vocal Chop", SampleCategory.VOCAL, 118, "A Minor", 4f),
        SampleItem("smp_vox_harmony", "Warm Choir Ah Pad", SampleCategory.VOCAL, 118, "A Minor", 8f),

        // Instrument
        SampleItem("smp_inst_guitar", "Nylon Acoustic Arpeggio", SampleCategory.INSTRUMENT, 118, "A Minor", 8f),
        SampleItem("smp_inst_suling", "Suling Bamboo Phrase", SampleCategory.INSTRUMENT, 118, "A Minor", 8f),

        // MIDI Packs
        SampleItem(
            id = "midi_pack_cinematic_am",
            name = "Cinematic Am Progression",
            category = SampleCategory.MIDI_PACKS,
            bpm = 118,
            musicalKey = "A Minor",
            durationBeats = 16f,
            instrumentHint = "VIOLA",
            midiNotes = listOf(
                MidiNote("mp1", 57, 0f, 3.8f, 0.78f),
                MidiNote("mp2", 60, 0f, 3.8f, 0.75f),
                MidiNote("mp3", 64, 0f, 3.8f, 0.80f),
                MidiNote("mp4", 53, 4f, 3.8f, 0.76f),
                MidiNote("mp5", 57, 4f, 3.8f, 0.74f),
                MidiNote("mp6", 60, 4f, 3.8f, 0.78f),
                MidiNote("mp7", 48, 8f, 3.8f, 0.75f),
                MidiNote("mp8", 55, 8f, 3.8f, 0.74f),
                MidiNote("mp9", 60, 8f, 3.8f, 0.78f),
                MidiNote("mp10", 55, 12f, 3.8f, 0.78f),
                MidiNote("mp11", 59, 12f, 3.8f, 0.76f),
                MidiNote("mp12", 62, 12f, 3.8f, 0.82f),
            ),
        ),
        SampleItem(
            id = "midi_pack_trap_drums",
            name = "Modern Studio Drum Pattern",
            category = SampleCategory.MIDI_PACKS,
            bpm = 120,
            musicalKey = "N/A",
            durationBeats = 8f,
            instrumentHint = "ELECTRONIC_DRUM_KIT",
            midiNotes = listOf(
                MidiNote("md1", 36, 0f, 0.5f, 0.95f),
                MidiNote("md2", 36, 1.5f, 0.5f, 0.88f),
                MidiNote("md3", 38, 1f, 0.5f, 0.90f),
                MidiNote("md4", 38, 3f, 0.5f, 0.92f),
                MidiNote("md5", 36, 4f, 0.5f, 0.95f),
                MidiNote("md6", 36, 6.5f, 0.5f, 0.85f),
                MidiNote("md7", 38, 5f, 0.5f, 0.90f),
                MidiNote("md8", 38, 7f, 0.5f, 0.92f),
                MidiNote("md9", 42, 0f, 0.25f, 0.72f),
                MidiNote("md10", 42, 0.5f, 0.25f, 0.55f),
                MidiNote("md11", 42, 1f, 0.25f, 0.75f),
                MidiNote("md12", 42, 1.5f, 0.25f, 0.58f),
                MidiNote("md13", 42, 2f, 0.25f, 0.74f),
                MidiNote("md14", 42, 2.5f, 0.25f, 0.60f),
                MidiNote("md15", 42, 3f, 0.25f, 0.76f),
                MidiNote("md16", 46, 3.5f, 0.45f, 0.70f),
            ),
        ),
        SampleItem(
            id = "midi_pack_nusantara_gamelan",
            name = "Slendro Gamelan Ostinato",
            category = SampleCategory.MIDI_PACKS,
            bpm = 118,
            musicalKey = "A Minor",
            durationBeats = 8f,
            instrumentHint = "GAMELAN",
            midiNotes = listOf(
                MidiNote("mg1", 60, 0f, 0.5f, 0.84f),
                MidiNote("mg2", 62, 0.5f, 0.5f, 0.76f),
                MidiNote("mg3", 64, 1f, 0.5f, 0.86f),
                MidiNote("mg4", 67, 1.5f, 0.5f, 0.78f),
                MidiNote("mg5", 69, 2f, 0.75f, 0.90f),
                MidiNote("mg6", 67, 3f, 0.5f, 0.78f),
                MidiNote("mg7", 64, 3.5f, 0.5f, 0.82f),
                MidiNote("mg8", 60, 4f, 0.5f, 0.85f),
                MidiNote("mg9", 62, 4.5f, 0.5f, 0.76f),
                MidiNote("mg10", 67, 5f, 0.75f, 0.88f),
                MidiNote("mg11", 69, 6f, 0.75f, 0.92f),
                MidiNote("mg12", 72, 7f, 0.9f, 0.94f),
            ),
        ),
    )
}
