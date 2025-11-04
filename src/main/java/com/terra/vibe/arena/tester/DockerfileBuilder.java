package com.terra.vibe.arena.tester;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Utility class to dynamically construct the contest Dockerfile 
 * by combining a base image definition with problem-specific instructions.
 */
public class DockerfileBuilder {

    // Arena Base Dockerfile (Standardized Environment)
    private static final String ARENA_BASE_DOCKERFILE = 
        "FROM tomcat:9.0.80-jdk11-temurin\n" +
        "ENV DEBIAN_FRONTEND=noninteractive\n" +
        "RUN apt-get update && apt-get install -y --no-install-recommends " +
        "    curl gnupg build-essential maven python3 python3-pip && rm -rf /var/lib/apt/lists/*\n" +
        "RUN curl -fsSL https://deb.nodesource.com/setup_lts.x | bash - && apt-get install -y nodejs\n" +
        "RUN node -v\n" +
        "RUN npm -v\n" +
        "RUN python3 --version\n" +
        "RUN pip3 --version\n" +
        "RUN mvn --version\n" +
        "WORKDIR /app\n" +
        "RUN rm -rf /usr/local/tomcat/webapps/*\n" +
        "ADD synthetica2.war /usr/local/tomcat/webapps/synthetica2.war\n" +
        "EXPOSE 8080\n" +
        "CMD [\"catalina.sh\", \"run\"]";

    /**
     * Merges the Arena's base Dockerfile contents with the problem's Dockerfile contents.
     * It skips the first line (FROM instruction) of the problem's file.
     * * @param problemDockerfileContent The raw content of the problem's Dockerfile.
     * @return The final, merged Dockerfile content as a single string.
     */
    public static String mergeDockerfiles(String problemDockerfileContent) {
        if (problemDockerfileContent == null || problemDockerfileContent.trim().isEmpty()) {
            return ARENA_BASE_DOCKERFILE;
        }

        // Split the problem Dockerfile content into lines
        String[] problemLines = problemDockerfileContent.split("\\r?\\n");
        
        // Skip the first line (which contains the problematic 'FROM' instruction)
        List<String> validProblemLines = new ArrayList<>();
        for (int i = 1; i < problemLines.length; i++) {
            validProblemLines.add(problemLines[i]);
        }
        
        String problemInstructions = validProblemLines.stream()
            .collect(Collectors.joining("\n"));

        // Concatenate the Arena base with the validated problem instructions
        return ARENA_BASE_DOCKERFILE + "\n\n# --- PROBLEM-SPECIFIC INSTRUCTIONS ---\n" + problemInstructions;
    }
    
    /**
     * Retrieves the static Arena Base Dockerfile content.
     */
    public static String getArenaBaseDockerfile() {
        return ARENA_BASE_DOCKERFILE;
    }
}
