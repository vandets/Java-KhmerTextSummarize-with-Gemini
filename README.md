# 🇰🇭 Khmer Text Summarizer ✨  
### _"Simplifying Khmer texts, one summary at a time."_

<p align="center">
  <img src="https://img.shields.io/badge/Language-Java-blue?style=flat-square">
  <img src="https://img.shields.io/badge/Algorithm-TextRank-orange?style=flat-square">
  <img src="https://img.shields.io/badge/Type-Extractive%20Summarization-success?style=flat-square">
  <img src="https://img.shields.io/badge/Status-Active-brightgreen?style=flat-square">
</p>

---

## 📖 Overview

**Khmer Text Summarizer** is a local, offline tool that **extracts key sentences** from long Khmer documents using a **graph-based TextRank algorithm** — a Khmer-language adaptation of Google’s PageRank.  

> 💡 Built for students, researchers, and developers who want to automatically summarize Khmer text without relying on cloud APIs.

---

## 🚀 Key Features

✅ **Local Processing** — Runs entirely offline, protecting your data privacy.  
🧠 **Graph-Based Ranking (TextRank)** — Sentences are ranked using cosine similarity and PageRank.  
🇰🇭 **Khmer Language Support** — Includes Khmer tokenization and stopword filtering.  
⚙️ **Customizable** — Easily plug in your own stopword lists or domain dictionaries.  
📄 **Extractive Summaries** — Selects the most important sentences from the original text.

---

## 🧩 How It Works

1. **Sentence Tokenization** → Splits Khmer text into sentences using Khmer punctuation.  
2. **Word Tokenization** → Breaks each sentence into meaningful word units.  
3. **Stopword Filtering** → Removes common Khmer words that don’t add value.  
4. **Sentence Similarity** → Measures how similar sentences are using cosine similarity.  
5. **TextRank (PageRank)** → Ranks sentences by importance.  
6. **Summarization** → Extracts the top N sentences to form the summary.

---

## 💻 Example Usage

```java
import com.khit.khmer_text_summarizer.khmer_text_summarizer.Services.LocalKhmerTextSummarizer;

public class Example {
    public static void main(String[] args) throws Exception {
        String text = "ប៉ុន្មានថ្ងៃមុននេះ ខ្ញុំបានទៅសាលា..."; // your Khmer text
        String stopwordsFile = "stopwords.txt";
        String dictionaryFile = "dictionary.txt";

        String summary = LocalKhmerTextSummarizer.summarizeTextFromString(
            text, 3, stopwordsFile, dictionaryFile
        );

        System.out.println("🔹 Summary:");
        System.out.println(summary);
    }
}
