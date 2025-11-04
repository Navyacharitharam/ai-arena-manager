package com.terra.vibe.arena.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.InjectableValues;
import com.terra.vibe.arena.pojo.SourceProblem;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Handles file system persistence for SourceProblem metadata.
 * Stores data in: /var/www/manager/problems/{problemId}/metadata.json
 */
public class ProblemPersistence {

    private final ObjectMapper mapper;
    private final Path problemRootPath;
    private static final String METADATA_FILE = "metadata.json";

    public ProblemPersistence(String rootPath) {
        // NOTE: ObjectMapper is thread-safe and should be reused.
        this.mapper = new ObjectMapper();
        this.problemRootPath = Paths.get(rootPath);
    }

    private java.nio.file.Path getMetadataPath(String problemId) {
        return problemRootPath.resolve(problemId).resolve(METADATA_FILE);
    }

    /** Saves (writes) the SourceProblem metadata to its dedicated JSON file. */
    public void saveSourceProblem(SourceProblem problem) throws IOException {
    	java.nio.file.Path filePath = getMetadataPath(problem.problemId);
        
        // Ensure the directory exists
        Files.createDirectories(filePath.getParent());
        
        mapper.writeValue(filePath.toFile(), problem);
    }

    /** Loads (reads) the SourceProblem metadata from its JSON file. */
    public SourceProblem findSourceProblem(String problemId) throws IOException {
    	java.nio.file.Path filePath = getMetadataPath(problemId);
        
        if (!Files.exists(filePath)) {
            return null;
        }
        
        // Use readValue to deserialize the JSON file into the POJO
        return mapper.readValue(filePath.toFile(), SourceProblem.class);
    }

    /** Lists all SourceProblems by iterating through subdirectories. */
    public List<SourceProblem> listSourceProblems() throws IOException {
        List<SourceProblem> problems = new ArrayList<>();
        
        if (!Files.exists(problemRootPath) || !Files.isDirectory(problemRootPath)) {
            return problems;
        }

        try (Stream<java.nio.file.Path> stream = Files.list(problemRootPath)) {
            stream.filter(Files::isDirectory)
                  .forEach(dir -> {
                      try {
                          SourceProblem problem = findSourceProblem(dir.getFileName().toString());
                          if (problem != null) {
                              problems.add(problem);
                          }
                      } catch (IOException e) {
                          System.err.println("Skipping problem directory due to read error: " + dir.getFileName() + ". " + e.getMessage());
                      }
                  });
        }
        return problems;
    }
}
