package com.khit.khmer_text_summarizer.khmer_text_summarizer.Controllers;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;

import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;

@RestController
@RequestMapping("/api/summarize")
@CrossOrigin(origins = "*")
public class GeminiKhmerSummarizerController {

    @Value("${gemini.api.key}")
    private String apiKey;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper mapper = new ObjectMapper();

    private static final int MAX_CHUNK = 4000;

    // ---------------- Helper: Evaluation Metrics ----------------
    private double exactMatch(String prediction, String label) {
        return prediction.trim().equals(label.trim()) ? 1.0 : 0.0;
    }

    private double cer(String prediction, String label) {
        prediction = prediction.trim();
        label = label.trim();

        int distance = levenshteinDistance(prediction, label);
        int length = prediction.length() + label.length() > 0 ? label.length() : 1;
        return (double) distance / length;
    }

    private int levenshteinDistance(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(
                        Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost
                );
            }
        }
        return dp[a.length()][b.length()];
    }

    private double wer(String prediction, String label) {
        String[] predWords = prediction.trim().split("\\s+");
        String[] labelWords = label.trim().split("\\s+");
        int distance = levenshteinDistanceWords(predWords, labelWords);
        return labelWords.length > 0 ? (double) distance / labelWords.length : 0.0;
    }

    private int levenshteinDistanceWords(String[] a, String[] b) {
        int[][] dp = new int[a.length + 1][b.length + 1];
        for (int i = 0; i <= a.length; i++) dp[i][0] = i;
        for (int j = 0; j <= b.length; j++) dp[0][j] = j;
        for (int i = 1; i <= a.length; i++) {
            for (int j = 1; j <= b.length; j++) {
                int cost = a[i - 1].equals(b[j - 1]) ? 0 : 1;
                dp[i][j] = Math.min(
                        Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost
                );
            }
        }
        return dp[a.length][b.length];
    }

    // ---------------- PDF Upload & OCR + Evaluation ----------------
    @PostMapping("/upload")
    public ResponseEntity<Map<String, Object>> processPdf(@RequestParam("file") MultipartFile file,
                                                          @RequestParam(value="mode", defaultValue="Summary") String mode,
                                                          @RequestParam(value="enhance", defaultValue="false") String enhance) {
        boolean isEnhanced = "true".equalsIgnoreCase(enhance);

        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No file uploaded."));
        }

        System.out.println("📄 Uploaded file: " + file.getOriginalFilename());
        System.out.println("📦 Type: " + file.getContentType());
        System.out.println("📏 Size: " + file.getSize());

        List<String> ocrPages = new ArrayList<>();
        StringBuilder fullText = new StringBuilder();
        String detectedTask = "Unknown";

        try (PDDocument document = PDDocument.load(file.getInputStream())) {
            if (document.isEncrypted()) throw new Exception("Encrypted PDF cannot be processed.");

            // Try extracting text directly first
            String extracted = new PDFTextStripper().getText(document).trim();

            if (!extracted.isEmpty() && extracted.length() > 200) {
                detectedTask = "Task 1: Digital Exported PDF";
                fullText.append(extracted);
            } else {
                // OCR fallback
                PDFRenderer pdfRenderer = new PDFRenderer(document);
                ITesseract tesseract = new Tesseract();
                tesseract.setDatapath("tessdata");
                tesseract.setLanguage("khm");

                File debugDir = new File("debug_pages");
                if (!debugDir.exists()) debugDir.mkdirs();

                for (int page = 0; page < document.getNumberOfPages(); page++) {
                    BufferedImage image = pdfRenderer.renderImageWithDPI(page, 400);
                    String pageText = tesseract.doOCR(image).trim();
                    ocrPages.add(pageText);
                    fullText.append(pageText).append("\n");

                    // Save debug image
                    File imgFile = new File(debugDir, "page_" + (page + 1) + ".png");
                    ImageIO.write(image, "png", imgFile);
                }

                // Task classification
                if (!ocrPages.isEmpty()) {
                    detectedTask = detectTaskQuality(ocrPages);
                }
            }

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "PDF processing failed: " + e.getMessage()));
        }

        // ---------------- Gemini Summarization ----------------
        String summary;
        try {
            if (isEnhanced) {
                summary = callGeminiApiParallelWithMode(fullText.toString(), mode);
            } else {
                summary = fullText.toString();
            }
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Gemini summarization failed: " + e.getMessage()));
        }

        Map<String, Object> response = new HashMap<>();
        response.put("taskType", detectedTask);
        response.put("ocrText", ocrPages.isEmpty() ? List.of(fullText.toString()) : ocrPages);
        response.put("summary", summary);

        return ResponseEntity.ok(response);
    }

    // ---------------- Plain Text Summarization ----------------
    @PostMapping("/text")
    public ResponseEntity<Map<String, Object>> summarizeText(@RequestBody Map<String, String> payload) {
        String text = payload.get("text");
        String mode = payload.getOrDefault("mode", "Summary");
        boolean enhance = "true".equalsIgnoreCase(payload.getOrDefault("enhance", "false"));

        if (text == null || text.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No text provided."));
        }

        String summary;
        try {
            if (enhance) {
                summary = callGeminiApiParallelWithMode(text, mode);
            } else {
                summary = text;
            }
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Summarization failed: " + e.getMessage()));
        }

        Map<String, Object> response = new HashMap<>();
        response.put("summary", summary);
        response.put("originalLength", text.length());

        return ResponseEntity.ok(response);
    }

    // ---------------- Server Health ----------------
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> serverStatus() {
        Map<String, Object> status = new HashMap<>();
        status.put("status", "UP");
        status.put("timestamp", new Date());
        status.put("version", "1.0");
        return ResponseEntity.ok(status);
    }

    // ---------------- Task Detection Logic ----------------
    private String detectTaskQuality(List<String> pages) {
        int avgLength = (int) pages.stream().mapToInt(String::length).average().orElse(0);

        if (avgLength > 2000) return "Task 2: Compressed Digital PDF";
        if (avgLength > 800) return "Task 3: Physical Scan";
        if (avgLength > 100) return "Task 4: Mobile Scan";
        return "Unknown";
    }

    // ---------------- Gemini API (Parallel Chunks + Mode) ----------------
    private String callGeminiApiParallelWithMode(String text, String mode) throws InterruptedException, ExecutionException {
        List<String> chunks = new ArrayList<>();
        for (int i = 0; i < text.length(); i += MAX_CHUNK) {
            chunks.add(text.substring(i, Math.min(i + MAX_CHUNK, text.length())));
        }

        ExecutorService executor = Executors.newFixedThreadPool(Math.min(chunks.size(), 4));

        List<Future<String>> futures = chunks.stream()
                .map(chunk -> executor.submit(() -> callGeminiApiChunkWithMode(chunk, mode)))
                .collect(Collectors.toList());

        StringBuilder combined = new StringBuilder();
        for (Future<String> future : futures) {
            combined.append(future.get()).append("\n\n");
        }

        executor.shutdown();
        return combined.toString().trim();
    }

    private String callGeminiApiChunkWithMode(String chunk, String mode) throws Exception {
        String prompt = "Mode: " + mode + "\nSummarize the following Khmer document in fluent Khmer. Text: " + chunk;

        String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + apiKey;

        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt))))
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        Map<?, ?> body = mapper.readValue(response.getBody(), Map.class);

        List<?> candidates = (List<?>) body.get("candidates");
        if (candidates != null && !candidates.isEmpty()) {
            Map<?, ?> first = (Map<?, ?>) candidates.get(0);
            Map<?, ?> content = (Map<?, ?>) first.get("content");
            List<?> parts = (List<?>) content.get("parts");
            return (String) ((Map<?, ?>) parts.get(0)).get("text");
        }
        return "";
    }
}
