package com.anish.mcp;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IncidentCheckerTest {

    private static final String FIXTURE = """
            {"page":{"name":"GitHub"},"incidents":[
              {"name":"Incident with GitHub services","status":"resolved",
               "created_at":"2026-12-18T20:30:00.000Z","impact":"none"},
              {"name":"Degraded Actions","status":"monitoring",
               "created_at":"2026-12-17T10:00:00.000Z","impact":"minor"}
            ]}""";

    @Test
    void parsesIncidentsSkippingPageHeader() {
        List<IncidentChecker.Incident> incidents = IncidentChecker.parse(FIXTURE, 10);
        assertEquals(2, incidents.size());
        assertEquals("Incident with GitHub services", incidents.get(0).name());
        assertEquals("minor", incidents.get(1).impact());
    }

    @Test
    void limitIsRespected() {
        assertEquals(1, IncidentChecker.parse(FIXTURE, 1).size());
    }

    @Test
    void incidentsUrlDerivedFromStatusUrl() {
        ServiceRegistry.Service s = new ServiceRegistry.Service("github",
                "https://www.githubstatus.com/api/v2/status.json");
        assertEquals("https://www.githubstatus.com/api/v2/incidents.json", s.incidentsUrl());
    }
}
