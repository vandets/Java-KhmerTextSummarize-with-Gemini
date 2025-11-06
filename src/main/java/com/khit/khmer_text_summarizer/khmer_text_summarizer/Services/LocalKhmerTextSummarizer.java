package com.khit.khmer_text_summarizer.khmer_text_summarizer.Services;
import java.io.*;
import java.text.Normalizer;
import java.util.*;
import java.util.stream.Collectors;

public class LocalKhmerTextSummarizer {

    // --- Cosine distance ---
    public static double cosineDistance(List<Integer> u, List<Integer> v) {
        int dotProduct = 0, normU = 0, normV = 0;
        for (int i = 0; i < u.size(); i++) {
            dotProduct += u.get(i) * v.get(i);
            normU += u.get(i) * u.get(i);
            normV += v.get(i) * v.get(i);
        }
        if (normU == 0 || normV == 0) return 1.0;
        return 1.0 - (dotProduct / (Math.sqrt(normU) * Math.sqrt(normV)));
    }

    // --- Read stopwords from file ---
    public static Set<String> readStopWords(String stopWordsFile) throws IOException {
        Set<String> stopwords = new HashSet<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(stopWordsFile), "UTF-8"));
        String line;
        while ((line = reader.readLine()) != null) {
            stopwords.add(Normalizer.normalize(line.trim(), Normalizer.Form.NFC));
        }
        reader.close();
        return stopwords;
    }

    // --- Read dictionary from file ---
    public static Map<String, String> readDictionary(String dictionaryFile) throws IOException {
        Map<String, String> dictionary = new HashMap<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(dictionaryFile), "UTF-8"));
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (!line.isEmpty() && line.contains("=")) {
                String[] parts = line.split("=", 2);
                dictionary.put(parts[0].trim(), parts[1].trim());
            }
        }
        reader.close();
        return dictionary;
    }

    // --- Sentence similarity ---
    public static double sentenceSimilarity(List<String> sent1, List<String> sent2, Set<String> stopwords) {
        if (stopwords == null) stopwords = new HashSet<>();
        List<String> sent1Lower = sent1.stream().map(String::toLowerCase).collect(Collectors.toList());
        List<String> sent2Lower = sent2.stream().map(String::toLowerCase).collect(Collectors.toList());

        Set<String> allWordsSet = new LinkedHashSet<>();
        allWordsSet.addAll(sent1Lower);
        allWordsSet.addAll(sent2Lower);
        List<String> allWords = new ArrayList<>(allWordsSet);

        Map<String, Integer> wordIndex = new HashMap<>();
        for (int i = 0; i < allWords.size(); i++) wordIndex.put(allWords.get(i), i);

        List<Integer> vector1 = new ArrayList<>(Collections.nCopies(allWords.size(), 0));
        List<Integer> vector2 = new ArrayList<>(Collections.nCopies(allWords.size(), 0));

        for (String w : sent1Lower) {
            if (stopwords.contains(w)) continue;
            vector1.set(wordIndex.get(w), vector1.get(wordIndex.get(w)) + 1);
        }
        for (String w : sent2Lower) {
            if (stopwords.contains(w)) continue;
            vector2.set(wordIndex.get(w), vector2.get(wordIndex.get(w)) + 1);
        }

        return 1.0 - cosineDistance(vector1, vector2);
    }

    // --- Similarity matrix ---
    public static double[][] buildSimilarityMatrix(List<List<String>> sentences, Set<String> stopWords) {
        int n = sentences.size();
        double[][] similarityMatrix = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (i == j) continue;
                similarityMatrix[i][j] = sentenceSimilarity(sentences.get(i), sentences.get(j), stopWords);
            }
        }
        return similarityMatrix;
    }

    // --- PageRank algorithm ---
    public static Map<Integer, Double> pageRank(double[][] matrix) {
        int n = matrix.length;
        double d = 0.85, minDiff = 0.0001;
        int maxIter = 100;
        double[] ranks = new double[n];
        Arrays.fill(ranks, 1.0 / n);
        double[] prevRanks = new double[n];

        for (int iter = 0; iter < maxIter; iter++) {
            System.arraycopy(ranks, 0, prevRanks, 0, n);
            for (int i = 0; i < n; i++) {
                double sum = 0.0;
                for (int j = 0; j < n; j++) {
                    double outSum = 0.0;
                    for (int k = 0; k < n; k++) outSum += matrix[j][k];
                    if (outSum == 0) continue;
                    sum += (matrix[j][i] / outSum) * prevRanks[j];
                }
                ranks[i] = (1 - d) / n + d * sum;
            }
            double diff = 0.0;
            for (int i = 0; i < n; i++) diff += Math.abs(ranks[i] - prevRanks[i]);
            if (diff < minDiff) break;
        }

        Map<Integer, Double> scoreMap = new HashMap<>();
        for (int i = 0; i < n; i++) scoreMap.put(i, ranks[i]);
        return scoreMap;
    }

    // --- Tokenizers ---
    public static List<String> sentenceTokenize(String text) {
        return Arrays.stream(text.split("(?<=[។៕?])\\s*"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }

    public static List<String> wordTokenize(String sentence) {
        return Arrays.stream(sentence.split("\\s+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }

    // --- New method: summarize text directly from string ---
    public static String summarizeTextFromString(String text, int topN, String stopWordsFile, String dictionaryFile) throws IOException {
        Set<String> stopWords = readStopWords(stopWordsFile);
        //Map<String, String> dictionary = readDictionary(dictionaryFile);

        List<List<String>> sentences = new ArrayList<>();
        for (String sentence : sentenceTokenize(text)) {
            sentences.add(wordTokenize(sentence));
        }

        double[][] similarityMatrix = buildSimilarityMatrix(sentences, stopWords);
        Map<Integer, Double> scores = pageRank(similarityMatrix);

        List<Map.Entry<Integer, Double>> rankedSentences = new ArrayList<>(scores.entrySet());
        rankedSentences.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

        List<String> summarizeText = new ArrayList<>();
        for (int i = 0; i < Math.min(topN, rankedSentences.size()); i++) {
            int idx = rankedSentences.get(i).getKey();
            summarizeText.add(String.join("", sentences.get(idx)));
        }

        String summary = String.join("។ ", summarizeText);
        summary = summary.replaceAll("\\s+", " ").replace("។។", "។").replace(" ។", "។");

        return summary;
    }
}