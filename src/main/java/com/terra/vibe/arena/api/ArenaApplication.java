package com.terra.vibe.arena.api;

import org.glassfish.jersey.server.ResourceConfig;
import javax.ws.rs.ApplicationPath; // Changed from jakarta.ws.rs

/**
 * Jersey Application configuration class.
 * This class registers all REST resources and features programmatically.
 */
@ApplicationPath("/api") // This defines the base path for all resources registered in this application
public class ArenaApplication extends ResourceConfig {

    public ArenaApplication() {
        // Register your REST resource classes
        packages("com.terra.vibe.arena.api"); // Scans the specified package for @Path annotated classes
        // Or you can register them individually:
        // register(AdminResource.class);
        // register(ContestantResource.class);

        // Register Jackson feature for JSON (if not already done via web.xml or auto-discovery)
        // You might need to add specific Jackson providers depending on your setup.
        // For jersey-media-json-jackson, it usually auto-registers the necessary features.
        // If not, you might explicitly register:
        // register(org.glassfish.jersey.jackson.JacksonFeature.class);
    }
}
