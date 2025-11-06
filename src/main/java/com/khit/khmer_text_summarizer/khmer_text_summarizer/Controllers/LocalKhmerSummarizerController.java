package com.khit.khmer_text_summarizer.khmer_text_summarizer.Controllers;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.khit.khmer_text_summarizer.khmer_text_summarizer.Services.LocalKhmerTextSummarizer;

import java.util.Map;

@CrossOrigin(origins = "*")
@RestController
@RequestMapping("/api/local-summarize")
public class LocalKhmerSummarizerController {

    private final String stopWordsFile = "src/main/resources/stopwords.txt";
    private final String dictionaryFile = "src/main/resources/khmer_dictionary.txt";

    @PostMapping("/text")
    public ResponseEntity<Map<String, String>> summarizeText(@RequestBody Map<String, String> request) {
        String text = request.get("text");
        try {
            String summary = LocalKhmerTextSummarizer.summarizeTextFromString(text, 5, stopWordsFile, dictionaryFile);
            return ResponseEntity.ok(Map.of("summary", summary));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/upload")
    public ResponseEntity<Map<String, String>> summarizeFile(@RequestParam("file") MultipartFile file) {
        try {
            String text = new String(file.getBytes(), "UTF-8");
            String summary = LocalKhmerTextSummarizer.summarizeTextFromString(text, 5, stopWordsFile, dictionaryFile);
            return ResponseEntity.ok(Map.of("summary", summary));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/ping")
    public ResponseEntity<String> ping() {
        return ResponseEntity.ok("pong");
    }
}

