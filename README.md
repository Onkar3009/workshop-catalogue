# Workshop Catalogue · First executable

Two campus clubs can each offer LAB-01. Eventually the coordinator needs to distinguish the two workshops and spot repeat submissions. This first checkpoint proves that the application launches and gives useful feedback before any files are involved.

## Reproduce in Windows PowerShell

Use JDK 21 with java and javac on PATH. No service or input file is needed. The first build needs internet access.

```powershell
Set-Location 'D:\PROJECTS\PROJECT RELATED TO BACKEND JAVA\workshop-catalogue'
```

```powershell
.\mvnw.cmd clean verify
```

```powershell
java -jar .\target\workshop-catalogue.jar --help
$LASTEXITCODE
```

Expected output

```text
Workshop Catalogue
Usage: java -jar workshop-catalogue.jar [--help]
0
```

```powershell
java -jar .\target\workshop-catalogue.jar unknown
$LASTEXITCODE
```

Expect an error on stderr and code 2. Running without arguments prints help. Open [demo.html](demo.html) locally for an interactive preview.

## Follow the files in order

1. `mvnw.cmd` (Windows) or `mvnw` (Unix) reads `.mvn/wrapper/maven-wrapper.properties`. These Apache scripts fetch Maven 3.9.9 on first use. Maven then caches build plugins and JUnit. A DNS error during download means the Java test has yet to run. Restore connectivity and repeat verify.
2. `pom.xml` chooses Java 21 and gives JUnit test scope. Maven compiles `src/main/java/catalogue/Main.java` into bytecode. Surefire finds `src/test/java/catalogue/MainTest.java` by the Test suffix. JUnit runs the method marked @Test. It captures output in memory so we can check it without closing the test process.
3. The JAR plugin writes Main-Class into the manifest. When you run java -jar, the JVM uses that name to find main. Main passes the arguments to run, which writes to either normal output or the error stream. Only main exits the JVM. If the JAR is missing, check that verify completed and you are in the project directory.
4. `.github/workflows/verify.yml` repeats the build and launch on GitHub. `.gitignore` excludes generated target files, IDE metadata and local .env. `demo.html` simulates the two terminal outcomes for rehearsal. This README is the build walkthrough.

## Panel checkpoint

Run --help and then unknown. Explain why the test calls run instead of main. The next milestone introduces workshop identity and merge rules. Import, persistence and export belong to later checkpoints.
