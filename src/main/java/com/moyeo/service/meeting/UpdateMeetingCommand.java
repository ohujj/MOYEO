package com.moyeo.service.meeting;

public record UpdateMeetingCommand(
        String name,
        boolean descriptionProvided,
        String description,
        Integer maxParticipants,
        CoverAction coverAction
) {
    public enum CoverAction { KEEP, REPLACE, DELETE }
}
