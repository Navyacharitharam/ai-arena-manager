package com.terra.vibe.arena.pojo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.io.Serializable;
import java.util.Date;

@JsonIgnoreProperties(ignoreUnknown = true)
public class SourceProblem implements Serializable {
    public String problemId;
    public String problemName;
    public String description;
    public String srcFolder; // Path to the extracted source folder for testing
    public String testCommand; // Command to run tests (e.g., "mvn test")
    
    public Date uploadDate;
    public String status = "Pending Test"; // Status: Pending Test, Testing, Passed, Failed
    public boolean isContestReady = false; // Flag for contest use
	public String zipFileName;
	public boolean isTested;
    
    // --- Getters/Setters required by Jackson/JAX-RS ---
    
    public String getProblemId() { return problemId; }
    public void setProblemId(String problemId) { this.problemId = problemId; }
    
    public String getProblemName() { return problemName; }
    public void setProblemName(String problemName) { this.problemName = problemName; }
    
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    
    public String getSrcFolder() { return srcFolder; }
    public void setSrcFolder(String srcFolder) { this.srcFolder = srcFolder; }
    
    public String getTestCommand() { return testCommand; }
    public void setTestCommand(String testCommand) { this.testCommand = testCommand; }

    public Date getUploadDate() { return uploadDate; }
    public void setUploadDate(Date uploadDate) { this.uploadDate = uploadDate; }
    
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    
    public boolean isContestReady() { return isContestReady; }
    public void setContestReady(boolean contestReady) { isContestReady = contestReady; }

    // Placeholder method to simulate reading the Problem's JSON metadata
    public static SourceProblem load(String problemId) {
        // In a real system, this would call Persistence to read the {problemId}/metadata.json
        SourceProblem sp = new SourceProblem();
        sp.problemId = problemId;
        sp.problemName = "Problem " + problemId;
        sp.description = "Test problem loaded from stub.";
        sp.status = Math.random() > 0.5 ? "Passed" : "Failed";
        sp.isContestReady = Math.random() > 0.8;
        sp.uploadDate = new Date();
        return sp;
    }
}
