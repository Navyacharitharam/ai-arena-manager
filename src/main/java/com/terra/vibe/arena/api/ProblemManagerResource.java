package com.terra.vibe.arena.api;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.core.DockerClientBuilder;
import com.github.dockerjava.api.model.BuildResponseItem;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.core.command.WaitContainerResultCallback;
import com.terra.vibe.arena.persistence.ProblemPersistence;
import com.terra.vibe.arena.pojo.ResponseObject;
import com.terra.vibe.arena.pojo.SourceProblem;
import com.terra.vibe.arena.tester.DockerfileBuilder;
import com.terra.vibe.arena.tester.ZipExploder;
import com.github.dockerjava.core.command.BuildImageResultCallback;
import com.github.dockerjava.core.async.ResultCallbackTemplate;
import com.github.dockerjava.api.command.LogContainerCmd;

import java.util.concurrent.TimeUnit;
import java.io.File;
import java.io.IOException;

import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.HeaderParam;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Path("/problem")
public class ProblemManagerResource {

    private final String problemRootPath = "/var/www/manager/problems"; // Base directory for all problems
    private final ProblemPersistence persistence = new ProblemPersistence(problemRootPath); // Assumed persistence service

    // --- Helper Method for Command Execution ---
    private String executeShellCommand(String[] command, File workingDir) {
        StringBuilder output = new StringBuilder();
        try {
            ProcessBuilder pb = new ProcessBuilder(command);
            if (workingDir != null) {
                pb.directory(workingDir);
            }
            pb.redirectErrorStream(true);
            Process process = pb.start();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                output.append("ERROR: Command failed with exit code: ").append(exitCode).append("\n");
                // Do not throw an exception here; let the caller handle the failure based on the log.
            }

        } catch (Exception e) {
            output.append("FATAL ERROR: ").append(e.getMessage()).append("\n");
        }
        return output.toString();
    }
    // ------------------------------------------

    /**
     * Determines the effective root path of the extracted problem files, 
     * accounting for potential single-directory wrapping and ignoring common system files.
     * It iteratively drills down through single-directory wrappers until it finds a Dockerfile 
     * or a directory with multiple relevant contents.
     * @param initialExplodedDir The path to the folder where the zip was initially extracted (e.g., /problems/id/problem_name).
     * @return The effective directory containing the Dockerfile or the most likely root context.
     * @throws IOException 
     */
    private java.nio.file.Path findEffectiveDockerContext(java.nio.file.Path initialExplodedDir) throws IOException {
    	java.nio.file.Path currentPath = initialExplodedDir;
        
        System.out.println("DEBUG: Starting effective context search from: " + initialExplodedDir);

        if (!Files.exists(currentPath)) {
            System.out.println("DEBUG: Initial path does not exist, returning: " + currentPath);
            return currentPath;
        }

        // Loop to drill down as long as we keep finding a single directory wrapper
        while (Files.isDirectory(currentPath)) {
            
            // If the Dockerfile is here, this is the context we need.
            if (Files.exists(currentPath.resolve("Dockerfile"))) {
                System.out.println("DEBUG: Found Dockerfile, setting effective path: " + currentPath);
                return currentPath;
            }

            try (Stream<java.nio.file.Path> entries = Files.list(currentPath)) {
                
                // CRITICAL FIX: Filter out system/metadata files.
                List<java.nio.file.Path> content = entries
                    .filter(p -> !p.getFileName().toString().equals("."))
                    .filter(p -> !p.getFileName().toString().equals(".."))
                    .filter(p -> !p.getFileName().toString().equals(".metadata.json")) 
                    .filter(p -> !p.getFileName().toString().startsWith(".")) // Ignore .DS_Store, .git, etc.
                    .filter(p -> !p.getFileName().toString().equals("__MACOSX")) // Specifically ignore the macOS resource fork directory
                    .filter(p -> !p.getFileName().toString().equals("Thumbs.db")) // Specifically ignore Windows thumbnail cache
                    .toList();

                // If there is exactly one *relevant* entry and it is a directory, drill down.
                if (content.size() == 1 && Files.isDirectory(content.get(0))) {
                    currentPath = content.get(0);
                    System.out.println("DEBUG: Drill down to single wrapped directory: " + currentPath);
                } else {
                    // Otherwise, stop here. This directory contains multiple items or non-directory items.
                    System.out.println("DEBUG: Stopped drilling down. Relevant content size: " + content.size() + ". Path: " + currentPath);
                    break;
                }
            }
        }
        
        // If we exited the loop, currentPath is the most likely effective context.
        System.out.println("DEBUG: Final effective context determined as: " + currentPath);
        return currentPath;
    }


    /**
     * Uploads a new problem ZIP file and creates initial SourceProblem metadata.
     * @param inputStream The input stream of the uploaded ZIP file.
     * @param contentDisposition Metadata containing the original filename.
     * @return ResponseObject containing the new SourceProblem ID and status.
     */
    @POST
    @Path("/upload")
    @Consumes(MediaType.APPLICATION_OCTET_STREAM)
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<SourceProblem> uploadProblem(InputStream inputStream, 
                                                    @HeaderParam("Content-Disposition") String contentDisposition) {
        
        String originalFilename = "problem.zip";
        // Extract filename from Content-Disposition header
        String[] parts = contentDisposition.split(";");
        for (String part : parts) {
            if (part.trim().startsWith("filename")) {
                originalFilename = part.substring(part.indexOf('=') + 1).trim().replace("\"", "");
                break;
            }
        }

        String problemId = UUID.randomUUID().toString();
        java.nio.file.Path problemDir = Paths.get(problemRootPath, problemId);
        java.nio.file.Path zipFilePath = problemDir.resolve(originalFilename);

        try {
            Files.createDirectories(problemDir);
            
            // Save the ZIP file
            Files.copy(inputStream, zipFilePath);

            // Create initial metadata
            SourceProblem problem = new SourceProblem();
            problem.problemId = problemId;
            problem.problemName = originalFilename.replace(".zip", "");
            problem.zipFileName = originalFilename;
            problem.isTested = false;
            problem.isContestReady = false;
            
            // NOTE: persistence.saveMetadata should be implemented to save the JSON file in the problemDir
            persistence.saveSourceProblem(problem); 

            return new ResponseObject<>(problem, true, "Problem uploaded successfully. ID: " + problemId);

        } catch (IOException e) {
            // Clean up directory if upload failed
            try { Files.deleteIfExists(zipFilePath); Files.deleteIfExists(problemDir); } catch (IOException ignore) {}
            System.err.println("Upload failed for " + problemId + ": " + e.getMessage());
            return new ResponseObject<>(null, false, "Failed to process upload: " + e.getMessage());
        }
    }


    /**
     * Executes the Docker build and run sequence to test the problem environment.
     * Assumes the problem directory contains the problem's Dockerfile and source files.
     * @param problemId The ID of the problem to test.
     * @return ResponseObject containing the test output log.
     */
    @POST
    @Path("/test/{problemId}")
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<String> testSourceProblem(@PathParam("problemId") String problemId) {

        java.nio.file.Path problemDir = Paths.get(problemRootPath, problemId);
        ResponseObject<String> ro;
        ZipExploder ze = null; // Initialize to null for better finally block safety

        // --- Load metadata and construct correct ZIP path ---
        SourceProblem problem;
        try {
            problem = persistence.findSourceProblem(problemId);
            if (problem == null) {
                return new ResponseObject<>(null, false, "Error: Problem metadata not found for ID " + problemId);
            }
        } catch (IOException e) {
            return new ResponseObject<>(null, false, "Error reading problem metadata: " + e.getMessage());
        }
        
        // Construct the correct, full path to the ZIP file (it's inside problemDir)
        java.nio.file.Path zipFileLocation = problemDir.resolve(problem.zipFileName);
        ze = new ZipExploder(zipFileLocation.toString());
        // --- END: ZIP path setup ---
        
        try {
            // 1. Explode the ZIP file (now using the correct path)
            ze.explodeZip();
            
            // 2. Execute Docker build and run
            ro = executeDockerBuildRun(problemId);
            
        } catch (Exception e) {
        	ro = new ResponseObject<>();
        	ro.success = false;
        	ro.data = e.getLocalizedMessage();
        	ro.message = "Testing failed due to an error during explosion or Docker execution: " + e.getMessage();
        } finally {
            if (ze != null) {
                // Ensure the cleanup is always called, even if an exception occurred during explosion/docker
                try {
                    ze.deleteExplodedFiles(); // Re-enabled deletion
                } catch (IOException e) { 
                    System.err.println("Cleanup failed for problem " + problemId + ": " + e.getMessage());
                    e.printStackTrace();
                }
            }
        }
        return ro;
    }
    
    private ResponseObject<String> executeDockerBuildRun(String problemId) throws Exception {        
        java.nio.file.Path problemDir = Paths.get(problemRootPath, problemId);

        SourceProblem problem = persistence.findSourceProblem(problemId);
        String explodedDirName = problem.zipFileName.replace(".zip", "");
        java.nio.file.Path outerExplodedDir = problemDir.resolve(explodedDirName);
        
        // Find the *effective* context path (handling nested directories)
        // This will now drill down multiple levels if necessary.
        java.nio.file.Path effectiveDockerContextPath = findEffectiveDockerContext(outerExplodedDir);

        // Resolve paths relative to the effective context
        java.nio.file.Path problemDockerPath = effectiveDockerContextPath.resolve("Dockerfile");
        java.nio.file.Path mergedDockerPath = effectiveDockerContextPath.resolve("Dockerfile.arena");
        
        String imageTag = "arena-problem-" + problemId.replace("-", "");
        String fullLog = "";
        String containerId = null;
        Integer statusCode = null;

        try {
            // Check for Dockerfile in the effective context path
            if (!Files.exists(problemDockerPath)) {
                return new ResponseObject<>(null, false, 
                    "Error: Dockerfile not found in effective directory: " + effectiveDockerContextPath.toString());
            }
            
            // 1. Read problem Dockerfile content
            String problemDockerContent = Files.readString(problemDockerPath);

            // 2. Merge Dockerfiles
            String mergedContent = DockerfileBuilder.mergeDockerfiles(problemDockerContent);
            
            // 3. Save the merged Dockerfile (Dockerfile.arena)
            // Note: The merged Dockerfile is saved inside the effective context folder.
            Files.writeString(mergedDockerPath, mergedContent);

            // --- 4. Initialize Docker Client ---
            DockerClient dockerClient = DockerClientBuilder.getInstance().build();
            
            final StringBuilder buildLogBuilder = new StringBuilder();
            
            // --- 5. DOCKER BUILD ---
            System.out.println("DEBUG: Starting Docker image build: " + imageTag);

            BuildImageResultCallback buildCallback = new BuildImageResultCallback() {
                @Override
                public void onNext(BuildResponseItem item) {
                    if (item.getStream() != null) {
                        buildLogBuilder.append(item.getStream());
                    }
                    super.onNext(item);
                }
            };
            
            try {
                dockerClient.buildImageCmd()
                    .withBaseDirectory(effectiveDockerContextPath.toFile()) // Set the correct build context
                    .withDockerfile(mergedDockerPath.toFile()) // Specify the Dockerfile to use (Dockerfile.arena)
                    .withTag(imageTag)
                    .exec(buildCallback)
                    .awaitCompletion();
            } catch (Exception e) {
                 // --- ENHANCED LOGGING FOR FATAL DOCKER CLIENT EXCEPTION ---
                 buildLogBuilder.append("\n--- FATAL DOCKER CLIENT EXCEPTION ---\n");
                 buildLogBuilder.append("Error completing build command: ").append(e.getMessage());
                 System.err.println("Fatal build exception: " + e.getMessage());
                 e.printStackTrace();
            }

            fullLog += "--- BUILD OUTPUT ---\n" + buildLogBuilder.toString();
            
            // Check for explicit fatal error messages
            if (buildLogBuilder.toString().contains("FATAL BUILD ERROR") || buildLogBuilder.toString().contains("FATAL DOCKER CLIENT EXCEPTION")) {
                 return new ResponseObject<>(fullLog, false, "Docker build failed. See output.");
            }

            // --- 6. DOCKER RUN & LOG CAPTURE ---
            System.out.println("DEBUG: Punting - Creating and running container from image: " + imageTag);
            
            // Create container
            //containerId = dockerClient.createContainerCmd(imageTag)
            //    .withAttachStdout(true)
            //    .withAttachStderr(true)
            //    .exec()
            //    .getId();

            // Start container
            //dockerClient.startContainerCmd(containerId).exec();

            //final StringBuilder runLogBuilder = new StringBuilder();
            
            // Define a custom LogContainerResultCallback to capture output synchronously.
            //class LogCaptureCallback extends com.github.dockerjava.core.command.LogContainerResultCallback {
            //    @Override
            //    public void onNext(com.github.dockerjava.api.model.Frame item) {
                    // Append the log output to the builder
            //        runLogBuilder.append(new String(item.getPayload()));
            //        super.onNext(item);
            //    }
            //}
            
            // Start capturing logs asynchronously
            //LogCaptureCallback logCallback = new LogCaptureCallback();

            // Execute log capture and wait for container to finish
            //dockerClient.logContainerCmd(containerId)
            //    .withStdOut(true)
            //    .withStdErr(true)
            //    .withFollowStream(true)
            //    .withTailAll()
            //    .exec(logCallback)
            //    .awaitCompletion(); // Wait for log capture to finish

            // Capture the exit code (crucial for checking test success)
            //statusCode = dockerClient.waitContainerCmd(containerId)
            //                         .exec(new WaitContainerResultCallback())
            //                         .awaitStatusCode(60, TimeUnit.SECONDS); // Wait up to 60s

            // Finalize the output string
            //fullLog += "--- RUN OUTPUT ---\n" + runLogBuilder.toString();
            //fullLog += String.format("\n--- RUN STATUS ---\nContainer exited with status code: %d\n", statusCode);


            // --- 7. Check Run Success (Exit Code) ---
            // Success is defined by a 0 exit code (standard Linux/Docker success indicator)
            boolean testSuccessful = (statusCode != null && statusCode == 0);

            // 8. Update Metadata
            problem = persistence.findSourceProblem(problemId);
            if (problem != null && testSuccessful) {
                problem.isTested = true;
                persistence.saveSourceProblem(problem);
            }
            
            String statusMessage = testSuccessful ? "Problem tested successfully." : "Testing completed but tests failed (see output).";
            
            return new ResponseObject<>(fullLog, testSuccessful, statusMessage);

        } catch (Exception e) {
            System.err.println("FATAL RUNTIME ERROR for problem " + problemId + ": " + e.getMessage());
            e.printStackTrace();
            return new ResponseObject<>(fullLog + "\nFATAL ERROR: " + e.getMessage(), false, "Testing failed due to shell or Docker client error.");
        } finally {
            // --- 9. FINAL CLEANUP ---
            try {
                // Ensure the container and temporary Dockerfile are cleaned up
                if (containerId != null) {
                    // Try to stop and remove the container if it's still running
                    executeShellCommand(new String[]{"docker", "rm", "-f", containerId}, null);
                }
                Files.deleteIfExists(mergedDockerPath);
                
            } catch (IOException ignore) {
                // Ignore cleanup failures
            }
        }
    }

    /**
     * Gets a list of all stored SourceProblems metadata.
     */
    @GET
    @Path("/list")
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<List<SourceProblem>> listProblems() {
        try {
            // NOTE: persistence.listSourceProblems() should be implemented to load all metadata files.
            List<SourceProblem> problems = persistence.listSourceProblems();

            return new ResponseObject<>(problems, true, "Retrieved " + problems.size() + " problems.");
        } catch (IOException e) {
            System.err.println("Listing problems failed: " + e.getMessage());
            return new ResponseObject<>(new ArrayList<>(), false, "Failed to retrieve problem library.");
        }
    }
    

    /**
     * Retrieves the metadata for a single SourceProblem by ID.
     * @param problemId The ID of the problem to retrieve.
     * @return ResponseObject containing the SourceProblem metadata.
     */
    @GET
    @Path("/{problemId}")
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<SourceProblem> getProblemMetadata(@PathParam("problemId") String problemId) {
        try {
            SourceProblem problem = persistence.findSourceProblem(problemId);
            if (problem == null) {
                return new ResponseObject<>(null, false, "Error: Problem ID " + problemId + " not found.");
            }
            return new ResponseObject<>(problem, true, "Problem metadata retrieved successfully.");
        } catch (IOException e) {
            System.err.println("Failed to retrieve problem metadata for " + problemId + ": " + e.getMessage());
            return new ResponseObject<>(null, false, "Failed to retrieve problem metadata.");
        }
    }
    
    /**
     * Flags a problem as being used by a contest (contest ready).
     * @param problemId The ID of the problem to flag.
     * @param isContestReady The flag status (true/false).
     * @return ResponseObject indicating status.
     */    
    @POST
    @Path("/flag/{problemId}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<SourceProblem> setContestFlag(@PathParam("problemId") String problemId, Boolean isContestReady) {
        try {
            SourceProblem problem = persistence.findSourceProblem(problemId);
            if (problem == null) {
                return new ResponseObject<>(null, false, "Error: Problem ID not found.");
            }
            
            // Business Logic Check: Only mark as contest ready if tested
            if (isContestReady && !problem.isTested) {
                 return new ResponseObject<>(problem, false, "Problem must be tested successfully before marking as Contest Ready.");
            }
            
            problem.isContestReady = isContestReady;
            persistence.saveSourceProblem(problem);
            
            String status = isContestReady ? "marked as Contest Ready" : "unmarked from Contest Ready";

            return new ResponseObject<>(problem, true, "Problem " + problemId + " successfully " + status + ".");

        } catch (IOException e) {
            System.err.println("Flagging problem failed: " + e.getMessage());
            return new ResponseObject<>(null, false, "Failed to update problem flag.");
        }
    }
}