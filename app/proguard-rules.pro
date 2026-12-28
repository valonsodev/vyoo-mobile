# Libraries bring their own rules; these are for what they don't cover.

# libass calls back into its Kotlin bindings, and AssMatroskaExtractor reads these fields by reflection.
-keep class io.github.peerless2012.ass.** { *; }
-keepclassmembers class androidx.media3.extractor.mkv.MatroskaExtractor {
    androidx.media3.extractor.ExtractorOutput extractorOutput;
    androidx.media3.common.util.ParsableByteArray subtitleSample;
}

# DefaultRenderersFactory loads the FFmpeg renderer by name.
-keep class androidx.media3.decoder.ffmpeg.** { *; }
