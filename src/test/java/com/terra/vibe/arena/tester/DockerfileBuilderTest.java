package com.terra.vibe.arena.tester;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Unit test for the DockerfileBuilder utility, specifically testing the merging logic.
 */
public class DockerfileBuilderTest {

    private static final String ARENA_BASE = DockerfileBuilder.getArenaBaseDockerfile();

    private static final String PROBLEM_DOCKERFILE = 
        "FROM ubuntu:22.04\n" +
        "# Prevent interactive prompts during package installation\n" +
        "ENV DEBIAN_FRONTEND=noninteractive\n" +
        "\n" +
        "# Install system dependencies\n" +
        "RUN apt-get update && apt-get install -y \\\n" +
        "    python3.10 \\ \n" +
        "    python3-pip \\ \n" +
        "    sqlite3 \\ \n" +
        "    curl \\ \n" +
        "    && rm -rf /var/lib/apt/lists/*\n" +
        "\n" +
        "# Install Node.js 22.x LTS\n" +
        "RUN curl -fsSL https://deb.nodesource.com/setup_22.x | bash - \\\n" +
        "    && apt-get install -y nodejs\n" +
        "\n" +
        "# Set Python 3.10 as default\n" +
        "RUN update-alternatives --install /usr/bin/python python /usr/bin/python3.10 1\n" +
        "RUN update-alternatives --install /usr/bin/pip pip /usr/bin/pip3 1\n" +
        "\n" +
        "# Set working directory\n" +
        "WORKDIR /app\n" +
        "\n" +
        "# Set Python path\n" +
        "ENV PYTHONPATH=/app\n" +
        "\n" +
        "# Copy project files\n" +
        "COPY . /app\n" +
        "\n" +
        "# Install Python dependencies\n" +
        "RUN pip install --no-cache-dir -r requirements.txt\n" +
        "\n" +
        "# Install Node.js dependencies\n" +
        "RUN npm install\n" +
        "\n" +
        "# Make test script executable\n" +
        "RUN chmod +x run_tests.sh\n" +
        "\n" +
        "# Run all tests\n" +
        "CMD [\"./run_tests.sh\"]";


    @Test
    void testMergeDockerfiles_SkipsFromAndConcatenates() {
        String mergedContent = DockerfileBuilder.mergeDockerfiles(PROBLEM_DOCKERFILE);

        // 1. Verify the Arena base image content is present
        assertTrue(mergedContent.startsWith("FROM tomcat:9.0.80-jdk11-temurin"));
        assertTrue(mergedContent.contains(ARENA_BASE));

        // 2. Verify the problematic 'FROM' line from the problem file is ABSENT
        assertFalse(mergedContent.contains("FROM ubuntu:22.04"));

        // 3. Verify the rest of the problem-specific instructions ARE present (e.g., the second line of the problem file)
        assertTrue(mergedContent.contains("# Prevent interactive prompts during package installation"));
        assertTrue(mergedContent.endsWith("CMD [\"./run_tests.sh\"]"));

        // 4. Verify the header marker is included
        assertTrue(mergedContent.contains("# --- PROBLEM-SPECIFIC INSTRUCTIONS ---"));
        
        // 5. Verify the length is substantial (to catch empty output errors)
        assertTrue(mergedContent.length() > ARENA_BASE.length() + 100);
    }
    
    @Test
    void testMergeDockerfiles_HandlesEmptyProblemFile() {
        String mergedContent = DockerfileBuilder.mergeDockerfiles("");
        assertEquals(ARENA_BASE, mergedContent);
        
        mergedContent = DockerfileBuilder.mergeDockerfiles(null);
        assertEquals(ARENA_BASE, mergedContent);
    }
}
