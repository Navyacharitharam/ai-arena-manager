package com.terra.vibe.arena.api;

import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.DELETE;
import javax.ws.rs.PUT;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.Consumes;
import javax.ws.rs.core.MediaType;

/**
 * Manages the creation, retrieval, and deletion of Tournament instances.
 * This is independent of the ProblemManagerResource, which manages the problem library.
 */
@Path("/tourney")
public class TourneyManagerResource {

    // --- Shared POJOs (These would usually be in separate files) ---

    public static class ResponseObject<T> {
        public T data;
        public boolean success;
        public String message;
        
        public ResponseObject() {}
        public ResponseObject(T data, boolean success, String message) {
            this.data = data;
            this.success = success;
            this.message = message;
        }
    }
    
    // --- Bracket Structure POJOs ---
    
    /** Represents a single match or contest within a round. */
    public static class Contest {
        public String contestId = UUID.randomUUID().toString();
        public String problemId;        // The ID of the problem selected for this contest
        public List<String> entrantIds; // IDs of contestants in this match (Max Y)
        public String winnerId;         // Null until contest is run
    }

    /** Represents one stage of the tournament (e.g., Round of 16). */
    public static class Round {
        public int roundNumber;
        public String roundName;
        public List<Contest> contests;
    }
    
    /** Contains all rounds of the tournament. */
    public static class Bracket {
        public List<Round> rounds;
    }

    // Placeholder POJO for Tournament data structure
    public static class Tournament {
        public String tourneyId;
        public String name;
        public int numRounds;               // N rounds
        public int initialEntrants;         // X entrants
        public int maxContestantsPerMatch;  // Max Y entrants per contest
        public int advancingContestants;    // Z contestants advancing from any round (should typically be 1)
        public Date startDate;
        public boolean isActive;
        public Bracket bracketStructure;
    }
    
    // --- Mock Persistence Layer (Replace with actual database logic) ---
    
    private final TourneyPersistence persistence = new TourneyPersistence(); 

    private static class TourneyPersistence {
        private final Map<String, Tournament> mockDb = new HashMap<>();

        public void saveTournament(Tournament tourney) {
            mockDb.put(tourney.tourneyId, tourney);
        }
        
        public Tournament findTournament(String id) {
            return mockDb.get(id);
        }
        
        public List<Tournament> listTournaments() {
            return new ArrayList<>(mockDb.values());
        }
        
        public void deleteTournament(String id) {
            mockDb.remove(id);
        }
    }

    /**
     * Helper method to calculate and initialize the bracket structure.
     * NOTE: This is a placeholder that creates empty contests.
     */
    private Bracket generateInitialBracket(Tournament config) {
        Bracket bracket = new Bracket();
        bracket.rounds = new ArrayList<>();
        
        int currentEntrants = config.initialEntrants;
        int currentRound = 1;
        
        System.out.println("DEBUG: Generating bracket with " + config.numRounds + " rounds.");

        while (currentRound <= config.numRounds && currentEntrants > config.advancingContestants) {
            Round round = new Round();
            round.roundNumber = currentRound;
            
            // Calculate number of matches in this round
            int matchesInRound = (int) Math.ceil((double) currentEntrants / config.maxContestantsPerMatch);
            round.roundName = "Round " + currentRound + " (" + matchesInRound + " Contests)";
            round.contests = IntStream.range(0, matchesInRound)
                                      .mapToObj(i -> new Contest())
                                      .collect(Collectors.toList());

            bracket.rounds.add(round);
            
            // Calculate entrants for the next round
            currentEntrants = matchesInRound * config.advancingContestants;
            currentRound++;
        }
        
        return bracket;
    }


    /**
     * Creates a new Tournament instance with bracket generation.
     * @param newTourneyData The data for the new tournament, including configuration parameters.
     * @return ResponseObject containing the created Tournament metadata.
     */
    @POST
    @Path("/create")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<Tournament> createTournament(Tournament newTourneyData) {
        String tourneyId = UUID.randomUUID().toString();
        
        newTourneyData.tourneyId = tourneyId;
        newTourneyData.startDate = new Date();
        newTourneyData.isActive = true;
        
        // 1. Generate the bracket structure based on input configuration
        newTourneyData.bracketStructure = generateInitialBracket(newTourneyData);
        
        persistence.saveTournament(newTourneyData);

        System.out.println("DEBUG: Created tournament ID: " + tourneyId);
        return new ResponseObject<>(newTourneyData, true, "Tournament created successfully. ID: " + tourneyId);
    }

    /**
     * Updates the problem assigned to a specific contest in a specific round.
     * @param tourneyId The ID of the tournament.
     * @param roundNumber The 1-based index of the round.
     * @param contestId The ID of the contest to update.
     * @param problemId The new problem ID to assign.
     * @return ResponseObject containing the updated Tournament metadata.
     */
    @PUT
    @Path("/{tourneyId}/round/{roundNumber}/contest/{contestId}/problem/{problemId}")
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<Tournament> updateContestProblem(
            @PathParam("tourneyId") String tourneyId,
            @PathParam("roundNumber") int roundNumber,
            @PathParam("contestId") String contestId,
            @PathParam("problemId") String problemId) {
        
        Tournament tourney = persistence.findTournament(tourneyId);
        if (tourney == null) {
            return new ResponseObject<>(null, false, "Error: Tournament ID " + tourneyId + " not found.");
        }
        
        if (tourney.bracketStructure == null || tourney.bracketStructure.rounds.size() < roundNumber) {
            return new ResponseObject<>(tourney, false, "Error: Round number " + roundNumber + " does not exist.");
        }
        
        // Adjust for 0-based list index
        Round targetRound = tourney.bracketStructure.rounds.get(roundNumber - 1);
        
        Contest targetContest = targetRound.contests.stream()
                .filter(c -> c.contestId.equals(contestId))
                .findFirst()
                .orElse(null);
        
        if (targetContest == null) {
            return new ResponseObject<>(tourney, false, "Error: Contest ID " + contestId + " not found in round " + roundNumber + ".");
        }
        
        targetContest.problemId = problemId;
        persistence.saveTournament(tourney);
        
        return new ResponseObject<>(tourney, true, "Problem " + problemId + " assigned to Contest " + contestId + " successfully.");
    }

    /**
     * Retrieves the metadata for a single Tournament by ID.
     * @param tourneyId The ID of the tournament to retrieve.
     * @return ResponseObject containing the Tournament metadata.
     */
    @GET
    @Path("/{tourneyId}")
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<Tournament> getTournament(@PathParam("tourneyId") String tourneyId) {
        Tournament tourney = persistence.findTournament(tourneyId);
        
        if (tourney == null) {
            return new ResponseObject<>(null, false, "Error: Tournament ID " + tourneyId + " not found.");
        }
        return new ResponseObject<>(tourney, true, "Tournament metadata retrieved successfully.");
    }
    
    /**
     * Gets a list of all stored Tournaments.
     * @return ResponseObject containing a list of all Tournaments.
     */
    @GET
    @Path("/list")
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<List<Tournament>> listTournaments() {
        List<Tournament> tourneys = persistence.listTournaments();

        return new ResponseObject<>(tourneys, true, "Retrieved " + tourneys.size() + " tournaments.");
    }
    
    /**
     * Deletes a Tournament by ID.
     * @param tourneyId The ID of the tournament to delete.
     * @return ResponseObject indicating the status of the deletion.
     */
    @DELETE
    @Path("/{tourneyId}")
    @Produces(MediaType.APPLICATION_JSON)
    public ResponseObject<String> deleteTournament(@PathParam("tourneyId") String tourneyId) {
        Tournament tourney = persistence.findTournament(tourneyId);
        if (tourney == null) {
            return new ResponseObject<>(null, false, "Error: Tournament ID " + tourneyId + " not found.");
        }
        
        persistence.deleteTournament(tourneyId);
        return new ResponseObject<>("Deleted " + tourneyId, true, "Tournament deleted successfully.");
    }
}