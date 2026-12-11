package com.moyeo.controller.meeting;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.moyeo.service.meeting.UpdateMeetingCommand;
import com.moyeo.service.meeting.UpdateMeetingCommand.CoverAction;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public final class UpdateMeetingRequest {

    @JsonProperty
    @Size(min = 1, max = 15)
    @Schema(description = "모임 이름입니다. 공백만 입력할 수 없으며 생략하면 유지합니다.", example = "주말 모임")
    private final String name;

    @JsonProperty
    @Size(max = 100)
    @Schema(description = "생략하면 유지하고, null 또는 빈 설명을 보내면 삭제합니다.", nullable = true, types = {"string", "null"})
    private final String description;

    private final boolean descriptionProvided;

    @JsonProperty
    @Min(2)
    @Max(20)
    @Schema(description = "방장을 포함한 최대 참여 인원입니다. 변경할 때만 보냅니다.", example = "5")
    private final Integer maxParticipants;

    @JsonProperty
    @Schema(description = "KEEP은 유지, REPLACE는 교체, DELETE는 삭제입니다. 생략하면 유지합니다.", defaultValue = "KEEP")
    private final CoverAction coverAction;

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public UpdateMeetingRequest(JsonNode request) {
        if (!request.isObject()) {
            throw new IllegalArgumentException("Meeting update request must be a JSON object.");
        }
        name = optionalString(request.get("name"));
        descriptionProvided = request.has("description");
        description = request.hasNonNull("description") ? optionalString(request.get("description")) : null;
        JsonNode capacity = request.get("maxParticipants");
        if (capacity != null && (!capacity.isIntegralNumber() || !capacity.canConvertToInt())) {
            throw new IllegalArgumentException("maxParticipants must be an integer.");
        }
        maxParticipants = capacity == null ? null : capacity.intValue();
        String action = optionalString(request.get("coverAction"));
        coverAction = action == null ? CoverAction.KEEP : CoverAction.valueOf(action);
    }

    private static String optionalString(JsonNode value) {
        if (value == null) {
            return null;
        }
        if (!value.isTextual()) {
            throw new IllegalArgumentException("Expected a JSON string.");
        }
        return value.textValue();
    }

    @AssertTrue(message = "모임 이름은 공백만 입력할 수 없습니다.")
    @Schema(hidden = true)
    public boolean isNameValid() {
        return name == null || !name.isBlank();
    }

    UpdateMeetingCommand toCommand() {
        return new UpdateMeetingCommand(name, descriptionProvided, description, maxParticipants, coverAction);
    }
}
