package com.terra.vibe.arena.pojo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Generic Data Transfer Object (DTO) wrapper for all REST API responses.
 * Provides a standardized structure to communicate success/failure status and the payload.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ResponseObject<T> {
    public T data;
    public boolean success;
    public String message;

    // --- Constructors ---

    // 1. Default (No-arg) constructor - Required by Jackson for deserialization
    public ResponseObject() {
        this.success = false;
        this.message = "OK";
    }

    // 2. Success/Failure Constructor (Required for basic API status returns)
    // NOTE: This constructor is often implicitly called with (data, success, null/default message)
    public ResponseObject(T data, boolean success) {
        this.data = data;
        this.success = success;
        this.message = success ? "Operation successful." : "Operation failed.";
    }

    // 3. Full Constructor (Used for complete response packaging)
    public ResponseObject(T data, boolean success, String message) {
        this.data = data;
        this.success = success;
        this.message = message;
    }
}
