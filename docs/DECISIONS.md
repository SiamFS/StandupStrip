# Technical decisions

Significant technical decisions for StandUpStrip, newest first. Each entry records the context, the options considered, the decision and its trade-offs.

## 2026-12-18: Upgrade Lombok to 1.18.48 and declare it as an annotation processor

**Context.** VS Code showed false "cannot find symbol: log" errors wherever Lombok's `@Slf4j` is used. The Oracle Java extension (27.0.1) compiles with a bundled JDK 27 javac, and Lombok 1.18.42, the version Spring Boot 4.0.1 manages, cannot initialise inside it. Separately, `./mvnw compile` failed on JDK 23 and newer unless run with `-Dmaven.compiler.proc=full`, because javac no longer runs annotation processors that are not declared.

**Options.**

| Option | Outcome |
|---|---|
| Override `lombok.version` to 1.18.48 and list Lombok in `annotationProcessorPaths` | Chosen |
| Upgrade Spring Boot to get a newer managed Lombok | Rejected for now: moves every managed dependency, and no 4.0.x release is known to manage 1.18.48 |
| Switch or downgrade the VS Code Java extension | Rejected: fixes one editor on one machine and leaves the Maven problem |
| Keep passing `-Dmaven.compiler.proc=full` | Rejected: a hidden flag every developer must remember; Lombok's Maven guide calls the processor declaration mandatory from JDK 23 |

**Decision.** `backend/pom.xml` sets `lombok.version` to 1.18.48 (JDK 27 support was added in that release) and declares Lombok in the `maven-compiler-plugin` `annotationProcessorPaths`.

**Trade-offs.**
- The project now runs a newer Lombok than Spring Boot 4.0.1 was tested with. The risk is low: Lombok is compile-time only and is not packaged in the runtime jar.
- Once `annotationProcessorPaths` is set, only the processors listed there run. Any new processor must be added to that list.
- The override should be removed once Spring Boot manages Lombok 1.18.48 or newer, otherwise a later Spring Boot upgrade could be held back to an older Lombok.
