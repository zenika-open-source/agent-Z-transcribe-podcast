package transcribe.app;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TranscribeAppTest {

    @Test
    void isFileExtensionValidAcceptsSupportedAudioFormats() {
        assertTrue(TranscribeApp.isFileExtensionValid("episode.mp3"));
        assertTrue(TranscribeApp.isFileExtensionValid("episode.wav"));
        assertTrue(TranscribeApp.isFileExtensionValid("episode.m4a"));
    }

    @Test
    void isFileExtensionValidRejectsUnsupportedFormats() {
        assertFalse(TranscribeApp.isFileExtensionValid("episode.ogg"));
        assertFalse(TranscribeApp.isFileExtensionValid("episode.txt"));
        assertFalse(TranscribeApp.isFileExtensionValid("episode"));
    }

    @Test
    void getMimeTypeReturnsExpectedMimeType() {
        assertEquals("audio/mpeg", TranscribeApp.getMimeType("episode.mp3"));
        assertEquals("audio/wav", TranscribeApp.getMimeType("episode.wav"));
        assertEquals("audio/mp4", TranscribeApp.getMimeType("episode.m4a"));
    }

    @Test
    void buildPromptCoversReadingAndStrictModes() {
        String readingPrompt = TranscribeApp.buildPrompt(true, true, false, false, null);
        assertTrue(readingPrompt.contains("readable like a book"));
        assertFalse(readingPrompt.contains("[HH:MM:SS]"));

        String strictWithTimestamps = TranscribeApp.buildPrompt(true, false, true, false, "  Java & Cloud  ");
        assertTrue(strictWithTimestamps.contains("equivalent to the audio"));
        assertTrue(strictWithTimestamps.contains("[HH:MM:SS]"));
        assertTrue(strictWithTimestamps.endsWith("Context: Java & Cloud"));
    }

    @Test
    void buildPromptCoversYoutubeChaptersOnlyAndCombined() {
        String chaptersOnly = TranscribeApp.buildPrompt(false, true, false, true, "");
        assertTrue(chaptersOnly.contains("Do NOT transcribe the full audio."));
        assertTrue(chaptersOnly.contains("Generate YouTube chapters in French"));
        assertFalse(chaptersOnly.contains("before the full transcription"));

        String combined = TranscribeApp.buildPrompt(true, true, false, true, null);
        assertTrue(combined.contains("readable like a book"));
        assertTrue(combined.contains("before the full transcription"));
    }

    @Test
    void createActionButtonsHtmlHandlesEmptyAndValidInput() {
        assertEquals("", TranscribeApp.createActionButtonsHtml(null, "episode.mp3"));
        assertEquals("", TranscribeApp.createActionButtonsHtml("", "episode.mp3"));

        String html = TranscribeApp.createActionButtonsHtml("Bonjour le monde", "mon épisode!.mp3");
        assertTrue(html.contains("download=\"mon__pisode_.mp3.txt\""));
        assertTrue(html.contains("Bonjour%20le%20monde"));
    }
}
