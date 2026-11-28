package com.mockforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * MockForge - Local-first API Mocking & Backend Simulation Platform
 * 
 * Main application entry point for the Spring Boot backend.
 * 
 * @author Subham Raj
 * @version 0.1.0-SNAPSHOT
 */
@SpringBootApplication
@EnableCaching
public class MockForgeApplication {

    public static void main(String[] args) {
        String homeDir = System.getenv().getOrDefault("MOCKFORGE_HOME",
                System.getProperty("mockforge.home", "./data"));
        try {
            Files.createDirectories(Path.of(homeDir));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to create MockForge data directory: " + homeDir, e);
        }
        SpringApplication.run(MockForgeApplication.class, args);
    }
}
