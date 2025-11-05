package com.terra.vibe.arena.tester;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Utility class for exploding (unzipping) a ZIP file into a new folder 
 * and managing the resulting exploded directory.
 */
public class ZipExploder {

    private final Path zipFilePath;
    private final Path explodedDirectoryPath;
    private static final int BUFFER_SIZE = 4096;

    /**
     * Constructs a ZipExploder instance. It automatically determines the target
     * exploded directory based on the ZIP file's path.
     * The exploded directory will be named after the ZIP file (without the .zip extension)
     * and created in the same parent folder as the ZIP file.
     *
     * @param zipFilePath The path to the ZIP file to be processed.
     */
    public ZipExploder(String zipFilePath) {
        this.zipFilePath = Paths.get(zipFilePath);

        // Determine the target directory path
        String fileName = this.zipFilePath.getFileName().toString();
        int lastDot = fileName.lastIndexOf('.');
        String dirName = (lastDot > 0) ? fileName.substring(0, lastDot) : fileName + "_extracted";

        this.explodedDirectoryPath = this.zipFilePath.getParent().resolve(dirName);
        System.out.println("Target ZIP file: " + this.zipFilePath);
        System.out.println("Calculated output directory: " + this.explodedDirectoryPath);
    }

    /**
     * Explodes (uncompresses) the ZIP file into the determined output folder.
     *
     * @throws IOException if an I/O error occurs during file operation.
     */
    public void explodeZip() throws IOException {
        if (!Files.exists(zipFilePath) || !Files.isRegularFile(zipFilePath)) {
            throw new IOException("ZIP file not found or is not a file: " + zipFilePath);
        }

        System.out.println("\n--- Starting ZIP Explosion ---");
        
        // 1. Create the output directory if it doesn't exist
        Files.createDirectories(explodedDirectoryPath);
        System.out.println("Created output directory: " + explodedDirectoryPath);

        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFilePath.toFile()))) {
            ZipEntry zipEntry = zis.getNextEntry();
            byte[] buffer = new byte[BUFFER_SIZE];

            while (zipEntry != null) {
                Path newFilePath = explodedDirectoryPath.resolve(zipEntry.getName()).normalize();

                // Security check: ensure the file path is within the destination folder (Zip Slip vulnerability prevention)
                if (!newFilePath.startsWith(explodedDirectoryPath)) {
                    throw new IOException("ZIP entry contains an illegal path traversal: " + zipEntry.getName());
                }

                System.out.print("Extracting: " + zipEntry.getName());

                if (zipEntry.isDirectory()) {
                    // Create directories for directory entries
                    Files.createDirectories(newFilePath);
                    System.out.println(" (Directory)");
                } else {
                    // Ensure parent directory exists before writing the file
                    Files.createDirectories(newFilePath.getParent());
                    
                    // Write the file content
                    try (FileOutputStream fos = new FileOutputStream(newFilePath.toFile())) {
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            fos.write(buffer, 0, len);
                        }
                    }
                    System.out.println(" (File saved)");
                }
                zis.closeEntry();
                zipEntry = zis.getNextEntry();
            }
        }
        System.out.println("--- ZIP Explosion Complete ---");
    }

    /**
     * Deletes the entire folder and all its contents that were created by the
     * explosion process.
     *
     * @throws IOException if an I/O error occurs during deletion.
     */
    public void deleteExplodedFiles() throws IOException {
        System.out.println("\n--- Starting File Deletion ---");
        if (Files.exists(explodedDirectoryPath)) {
            // Recursively delete the directory and its contents
            //Files.walk(explodedDirectoryPath)
            //     .sorted(Comparator.reverseOrder()) // Important: delete files before directories
            //     .map(Path::toFile)
            //     .forEach(File::delete);

            if (!Files.exists(explodedDirectoryPath)) {
                 System.out.println("Successfully deleted directory and contents: " + explodedDirectoryPath);
            } else {
                 System.err.println("Failed to delete all files in: " + explodedDirectoryPath);
            }
        } else {
            System.out.println("Exploded directory does not exist. Nothing to delete: " + explodedDirectoryPath);
        }
        System.out.println("--- File Deletion Complete ---");
    }

    /**
     * Main method for demonstration and testing purposes.
     * NOTE: This requires a sample.zip file to be present in the same directory 
     * when run, or you can update the PATH_TO_ZIP constant.
     */
    public static void main(String[] args) {
        // IMPORTANT: Replace this with the actual path to a ZIP file for testing.
        // For a simple test, place a file named 'sample.zip' in the same folder 
        // as the compiled class and run it.
        final String PATH_TO_ZIP = "sample.zip"; 

        try {
            // 1. Setup the utility with the target ZIP file path
            ZipExploder exploder = new ZipExploder(PATH_TO_ZIP);

            // 2. Perform the explosion
            exploder.explodeZip();

            // 3. (Optional) Wait a bit so you can verify the folder was created
            // Thread.sleep(3000); 

            // 4. Clean up the exploded folder
            // exploder.deleteExplodedFiles(); // Uncomment this line to test deletion

        } catch (IOException e) {
            System.err.println("An I/O error occurred: " + e.getMessage());
            e.printStackTrace();
        } 
        // catch (InterruptedException e) {
        //     Thread.currentThread().interrupt();
        // }
    }
}