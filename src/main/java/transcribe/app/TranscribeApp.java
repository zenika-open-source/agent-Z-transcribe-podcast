package transcribe.app;

import com.google.adk.events.Event;
import com.google.adk.runner.InMemoryRunner;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import io.javelit.components.layout.ColumnsComponent;
import io.javelit.core.Jt;
import io.javelit.core.JtContainer;
import io.javelit.core.JtUploadedFile;

import io.reactivex.rxjava3.core.Flowable;
import org.jetbrains.annotations.NotNull;
import java.util.ArrayList;
import java.util.List;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class TranscribeApp {

    private final InMemoryRunner runner;

    private final Session session;

    public TranscribeApp(final InMemoryRunner runner, Session session) {
        this.runner = runner;
        this.session = session;
    }

    record Message(String sender, String text) {
    }

    record TranscriptionResult(String filename, String text, String context) {
    }

    public void run() {
        Jt.markdown("# 🎙️ Agent Z Transcribe Podcast").key("title").use();
        Jt.markdown("---").key("separator-1").use();

        // Get session state for this user
        @SuppressWarnings("unchecked")
        List<Message> chatHistory = (List<Message>) Jt.sessionState()
                .computeIfAbsent("chatHistory", k -> new ArrayList<Message>());

        // Two-column layout
        var cols = Jt.columns(2).key("main-columns").use();

        // Left column - Upload and Context section
        Jt.markdown("## 🎶 Upload Audio File").key("upload-title").use(cols.col(0));
        var uploadedFiles = Jt.fileUploader("Select an audio file (mp3, wav, m4a)").key("file-uploader")
                .use(cols.col(0));

        Jt.markdown("## 📝 Context (Optional)").key("context-title").use(cols.col(0));
        String context = Jt.textArea(
                "Add any context about this podcast episode to improve transcription quality: e.g., Topic, speakers names, technical terms...")
                .key("context-input").use(cols.col(0));

        var generateCols = Jt.columns(2)
                .verticalAlignment(ColumnsComponent.VerticalAlignment.CENTER)
                .key("generate-columns")
                .use(cols.col(0));
        var buttonContainer = Jt.empty().key("generate-button-container").use(generateCols.col(0));
        var loadingContainer = Jt.empty().key("loading-container").use(generateCols.col(1));

        boolean generateClicked = Jt.button("🚀 Generate Transcription")
                .key("generate-button")
                .use(buttonContainer);

        // Right column - Options section
        Jt.markdown("## ⚙️ Options").key("options-title").use(cols.col(1));

        boolean showHistory = Jt.toggle("Show Transcription History")
                .value((Boolean) Jt.sessionState().getOrDefault("showHistory", false))
                .key("toggle-show-history")
                .use(cols.col(1));
        Jt.sessionState().put("showHistory", showHistory);

        boolean generateTranscription = Jt.toggle("Generate Transcription")
                .value((Boolean) Jt.sessionState().getOrDefault("generateTranscription", true))
                .key("toggle-generate-transcription")
                .use(cols.col(1));
        Jt.sessionState().put("generateTranscription", generateTranscription);

        boolean readingMode = Jt.toggle("Reading Mode (vs Strict Transcription)")
                .value((Boolean) Jt.sessionState().getOrDefault("readingMode", true))
                .disabled(!generateTranscription)
                .key("toggle-reading-mode")
                .use(cols.col(1));
        Jt.sessionState().put("readingMode", readingMode);

        boolean includeTimestamps = Jt.toggle("Include some Timestamps (HH:MM:SS)")
                .value((Boolean) Jt.sessionState().getOrDefault("includeTimestamps", false))
                .disabled(!generateTranscription)
                .key("toggle-timestamps")
                .use(cols.col(1));
        Jt.sessionState().put("includeTimestamps", includeTimestamps);

        boolean generateYoutubeChapters = Jt.toggle("Generate YouTube Chapters")
                .value((Boolean) Jt.sessionState().getOrDefault("generateYoutubeChapters", false))
                .key("toggle-youtube-chapters")
                .use(cols.col(1));
        Jt.sessionState().put("generateYoutubeChapters", generateYoutubeChapters);

        Jt.markdown("---").key("separator-2").use();

        // Display chat history
        if (!chatHistory.isEmpty() && showHistory) {
            Jt.markdown("## 📝 Transcription History").key("history-title").use();
            boolean resetClicked = Jt.button("🗑️ Reset History").key("reset-button").use();
            if (resetClicked) {
                chatHistory.clear();
                Jt.sessionState().put("chatHistory", new ArrayList<Message>());
            }

            int index = 0;
            for (Message msg : chatHistory) {
                if ("user".equals(msg.sender)) {
                    Jt.markdown("### " + msg.text).key("user-msg-" + index).use();
                } else {
                    // Compact transcription display with limited height
                    Jt.markdown("**Transcription:**").key("transcription-label-" + index).use();
                    Jt.markdown(msg.text).key("transcription-" + index).use();
                    Jt.markdown(createActionButtonsHtml(msg.text, "transcription"))
                            .key("actions-" + index).use();
                }
                index++;
            }
            Jt.markdown("---").key("separator-history").use();
        }

        // Process transcription when Generate button is clicked
        if (generateClicked && !generateTranscription && !generateYoutubeChapters) {
            Jt.markdown("⚠️ **Please select at least one option (`Generate Transcription` or `Generate YouTube Chapters`).**")
                    .key("error-no-option").use();
        } else if (generateClicked && uploadedFiles != null && !uploadedFiles.isEmpty()) {
            transcribe(uploadedFiles, chatHistory, context, buttonContainer, loadingContainer);
        } else if (generateClicked) {
            Jt.markdown("⚠️ **Please upload an audio file first.**").key("error-no-file").use();
        }

        // Display the persisted result if available and file hasn't changed
        TranscriptionResult storedResult = (TranscriptionResult) Jt.sessionState().get("savedTranscription");
        if (storedResult != null) {
            if (uploadedFiles == null || uploadedFiles.isEmpty()
                    || !uploadedFiles.getFirst().filename().equalsIgnoreCase(storedResult.filename())) {
                Jt.sessionState().remove("savedTranscription");
            } else {
                displayResult(storedResult);
            }
        }
    }

    private void displayResult(TranscriptionResult result) {
        Jt.markdown("---").key("separator-result").use();
        Jt.markdown("### ✅ Transcription Complete!").key("completed-title").use();
        Jt.markdown("**File:** " + result.filename()).key("completed-filename").use();
        if (result.context() != null && !result.context().trim().isEmpty()) {
            Jt.markdown("**Context:** " + result.context().trim()).key("completed-context").use();
        }
        Jt.markdown("**Transcription:**").key("completed-label").use();
        Jt.markdown(result.text()).key("completed-transcription").use();

        Jt.markdown(createActionButtonsHtml(result.text(), result.filename()))
                .key("actions-completed").use();
        Jt.markdown("---").key("separator-result-").use();
    }

    private void transcribe(final List<JtUploadedFile> uploadedFiles, final List<Message> chatHistory,
            final String context, final JtContainer buttonContainer, final JtContainer loadingContainer) {
        var uploadedFile = uploadedFiles.getFirst();
        String fileName = uploadedFile.filename().toLowerCase();

        if (!isFileExtensionValid(fileName)) {
            Jt.markdown("❌ **Invalid file type.** Please upload an MP3, WAV, or M4A file.")
                    .key("error-invalid-type").use();
            return;
        }

        Jt.button("🚀 Generate Transcription")
                .disabled(true)
                .key("generate-button-disabled")
                .use(buttonContainer);
        Jt.markdown("⏳ **Generating transcription...**")
                .key("loading-message")
                .use(loadingContainer);

        var mimeType = getMimeType(fileName);

        // Build prompt based on mode and context
        boolean currentGenerateTranscription = (Boolean) Jt.sessionState().getOrDefault("generateTranscription", true);
        boolean currentReadingMode = (Boolean) Jt.sessionState().getOrDefault("readingMode", true);
        boolean currentIncludeTimestamps = (Boolean) Jt.sessionState().getOrDefault("includeTimestamps", false);
        boolean currentGenerateYoutubeChapters = (Boolean) Jt.sessionState().getOrDefault("generateYoutubeChapters", false);
        String prompt = buildPrompt(
                currentGenerateTranscription,
                currentReadingMode,
                currentIncludeTimestamps,
                currentGenerateYoutubeChapters,
                context);

        // Process the audio file
        byte[] audioBytes = uploadedFile.content();
        Content audioMsg = Content.fromParts(
                Part.fromBytes(audioBytes, mimeType),
                Part.fromText(prompt));

        // Process transcription
        try {
            Flowable<Event> events = runner.runAsync(session.userId(), session.id(), audioMsg);

            StringBuilder transcription = new StringBuilder();
            events.blockingForEach(event -> {
                if (event.errorMessage().isPresent()) {
                    System.err.println("❌ Gemini Event Error: " + event.errorMessage().get());
                }
                String responseText = event.stringifyContent();
                if (responseText != null) {
                    transcription.append(responseText);
                }
            });

            if (transcription.length() == 0) {
                Jt.markdown("⚠️ **No transcription returned by Gemini.**").key("error-empty-response").use();
                return;
            }

            // Add to history
            String userMessage = "🎙️ " + uploadedFile.filename();
            if (context != null && !context.trim().isEmpty()) {
                userMessage += " (Context: " + context.trim() + ")";
            }
            chatHistory.add(new Message("user", userMessage));
            chatHistory.add(new Message("agent", transcription.toString()));

            // Save result to session state to persist across reruns
            TranscriptionResult result = new TranscriptionResult(uploadedFile.filename(), transcription.toString(),
                    context);
            Jt.sessionState().put("savedTranscription", result);
        } catch (Exception e) {
            System.err.println("❌ Error calling Gemini: " + e.getMessage());
            e.printStackTrace();
            Jt.markdown("❌ **Error during transcription with Gemini:** " + e.getMessage())
                    .key("error-transcription-exception").use();
        } finally {
            Jt.button("🚀 Generate Transcription")
                    .key("generate-button")
                    .use(buttonContainer);
            Jt.empty()
                    .key("loading-clear")
                    .use(loadingContainer);
        }

    }

    static String buildPrompt(
            boolean generateTranscription,
            boolean readingMode,
            boolean includeTimestamps,
            boolean generateYoutubeChapters,
            String context) {
        String prompt = "";

        if (generateTranscription) {
            if (readingMode) {
                prompt += "The transcription is arranged to be readable like a book.";
            } else {
                prompt += "The transcription must be equivalent to the audio.";
            }

            if (includeTimestamps) {
                prompt += " Add timestamps in [HH:MM:SS] format at the beginning of each section or topic change " +
                        "to easily locate passages in the audio.";
            }
        } else {
            prompt += "Do NOT transcribe the full audio.";
        }

        if (generateYoutubeChapters) {
            prompt += " Generate YouTube chapters in French for this episode. " +
                    "Format each chapter strictly as `MM:SS - Chapter Title` (or `HH:MM:SS - Chapter Title` if the audio is over an hour). " +
                    "The first chapter MUST start at `00:00` (e.g., `00:00 - Introduction`), there must be at least 3 chapters in chronological order, " +
                    "and each chapter must be at least 10 seconds long.";
            if (generateTranscription) {
                prompt += " Present the YouTube chapters in a dedicated section before the full transcription.";
            }
        }

        if (context != null && !context.trim().isEmpty()) {
            prompt += " Context: " + context.trim();
        }

        return prompt;
    }

    static @NotNull String getMimeType(String fileName) {
        String mimeType;
        if (fileName.endsWith(".mp3")) {
            mimeType = "audio/mpeg";
        } else if (fileName.endsWith(".wav")) {
            mimeType = "audio/wav";
        } else {
            mimeType = "audio/mp4"; // m4a
        }
        return mimeType;
    }

    static boolean isFileExtensionValid(final String filename) {
        return filename.endsWith(".mp3") || filename.endsWith(".wav") || filename.endsWith(".m4a");
    }

    static String createActionButtonsHtml(String text, String filename) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String encodedText = URLEncoder.encode(text, StandardCharsets.UTF_8)
                .replace("+", "%20");
        // Ensure filename ends with .txt and doesn't have double extension if passed
        // with one
        String safeFilename = filename.replaceAll("[^a-zA-Z0-9.-]", "_");
        if (!safeFilename.toLowerCase().endsWith(".txt")) {
            safeFilename += ".txt";
        }

        return """
                <div style="display: flex; gap: 10px; align-items: center; margin-top: 10px;">
                    <a href="data:text/plain;charset=utf-8,%s" download="%s"
                       style="text-decoration: none; color: #333; background-color: #f0f0f0; padding: 5px 10px; border-radius: 5px; border: 1px solid #ccc; font-size: 0.9em;">
                       📥 Download
                    </a>
                    <button onclick="navigator.clipboard.writeText(decodeURIComponent('%s')); this.innerText = '✅ Copied!'; setTimeout(() => this.innerText = '📋 Copy to Clipboard', 2000);"
                            style="cursor: pointer; color: #333; background-color: #f0f0f0; padding: 5px 10px; border-radius: 5px; border: 1px solid #ccc; font-size: 0.9em;">
                        📋 Copy to Clipboard
                    </button>
                </div>
                """
                .formatted(encodedText, safeFilename, encodedText);
    }
}
