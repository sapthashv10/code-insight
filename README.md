# CodeInsight — Java Source Code Complexity Analyzer

CodeInsight is a zero-dependency Java 21 static analysis tool and live web dashboard for measuring source code complexity and maintainability.

## Features
- **McCabe Cyclomatic Complexity (`V(G)`)** per method and per file
- **Cognitive Complexity** with nesting-depth penalties
- **Halstead Software Science Metrics** (Vocabulary, Length, Volume, Difficulty, Effort, Estimated Bugs)
- **Maintainability Index (`0–100`)** and Risk Classification (`LOW`, `MODERATE`, `HIGH`, `CRITICAL`)
- **Lines of Code Breakdown** (Total Lines, SLOC, Comment Lines, Blank Lines)
- **Live Web Dashboard** powered by JDK 21's built-in `HttpServer`
- **CLI Mode** for terminal reports on single files or entire Java projects

## Quick Start

### Compile
```bash
mkdir -p out
find src/main/java -name "*.java" > sources.txt
javac -d out @sources.txt
```

### Run Live Web Dashboard
```bash
java -cp out com.codeinsight.Main --serve --port 8080
```
Then open `http://localhost:8080` in your browser.

### Run CLI Analysis
```bash
java -cp out com.codeinsight.Main path/to/java/project
```
