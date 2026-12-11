package com.moyeo.service.meeting;

import com.moyeo.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

import java.net.URI;

public enum MeetingErrorCode implements ErrorCode {

    MEETING_UPDATE_FORBIDDEN(HttpStatus.FORBIDDEN, "MEETING_UPDATE_FORBIDDEN", "meeting-update-forbidden",
            "모임 수정 권한 없음", "모임 방장만 모임 정보를 수정할 수 있습니다."),
    MEETING_CAPACITY_UPDATE_LOCKED(HttpStatus.CONFLICT, "MEETING_CAPACITY_UPDATE_LOCKED", "meeting-capacity-update-locked",
            "모임 정원 변경 불가", "정원이 찼거나 최종 확정된 모임은 최대 참여 인원을 변경할 수 없습니다."),
    MEETING_CAPACITY_BELOW_PARTICIPANT_COUNT(HttpStatus.CONFLICT, "MEETING_CAPACITY_BELOW_PARTICIPANT_COUNT", "meeting-capacity-below-participant-count",
            "현재 참여 인원보다 작은 정원", "최대 참여 인원은 현재 참여 인원보다 작을 수 없습니다."),

    MEETING_CONFIRMATION_FORBIDDEN(HttpStatus.FORBIDDEN, "MEETING_CONFIRMATION_FORBIDDEN", "meeting-confirmation-forbidden", "Meeting confirmation forbidden", "Only the host can confirm the meeting."),
    MEETING_ALREADY_CONFIRMED(HttpStatus.CONFLICT, "MEETING_ALREADY_CONFIRMED", "meeting-already-confirmed", "Meeting already confirmed", "A confirmed meeting cannot be changed."),
    MEETING_CONFIRMATION_NOT_READY(HttpStatus.CONFLICT, "MEETING_CONFIRMATION_NOT_READY", "meeting-confirmation-not-ready", "Meeting confirmation not ready", "At least two active participants and valid candidates are required."),
    INVALID_MEETING_CONFIRMATION_INPUT(HttpStatus.BAD_REQUEST, "INVALID_MEETING_CONFIRMATION_INPUT", "invalid-meeting-confirmation-input", "Invalid meeting confirmation input", "The selected schedule or place is not a current candidate."),

    MEETING_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "MEETING_NOT_FOUND",
            "meeting-not-found",
            "모임 없음",
            "해당 모임을 찾을 수 없습니다."
    ),
    MEETING_INVITATION_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "MEETING_INVITATION_NOT_FOUND",
            "meeting-invitation-not-found",
            "초대 링크 없음",
            "초대 코드에 해당하는 모임을 찾을 수 없습니다."
    ),
    DUPLICATE_MEETING_PARTICIPANT_NICKNAME(
            HttpStatus.CONFLICT,
            "DUPLICATE_MEETING_PARTICIPANT_NICKNAME",
            "duplicate-meeting-participant-nickname",
            "참여자 닉네임 중복",
            "이미 해당 모임에서 사용 중인 닉네임입니다."
    ),
    DUPLICATE_MEETING_PARTICIPANT_MEMBER(
            HttpStatus.CONFLICT,
            "DUPLICATE_MEETING_PARTICIPANT_MEMBER",
            "duplicate-meeting-participant-member",
            "모임 참여 회원 중복",
            "이미 해당 모임에 참여 중인 회원입니다."
    ),
    MEETING_PARTICIPANT_LIMIT_EXCEEDED(
            HttpStatus.CONFLICT,
            "MEETING_PARTICIPANT_LIMIT_EXCEEDED",
            "meeting-participant-limit-exceeded",
            "모임 인원 초과",
            "모임 최대 참여 인원을 초과했습니다."
    ),
    MEETING_PARTICIPATION_CLOSED(
            HttpStatus.CONFLICT,
            "MEETING_PARTICIPATION_CLOSED",
            "meeting-participation-closed",
            "모임 참여 마감",
            "모임 참여 마감 시간이 지났습니다."
    ),
    MEETING_PARTICIPANT_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "MEETING_PARTICIPANT_NOT_FOUND",
            "meeting-participant-not-found",
            "모임 참여자 없음",
            "해당 모임의 참여자를 찾을 수 없습니다."
    ),
    MEETING_DELETION_FORBIDDEN(
            HttpStatus.FORBIDDEN,
            "MEETING_DELETION_FORBIDDEN",
            "meeting-deletion-forbidden",
            "모임 삭제 권한 없음",
            "모임을 생성한 방장만 삭제할 수 있습니다."
    ),
    MEETING_PARTICIPANT_LEAVE_FORBIDDEN(
            HttpStatus.FORBIDDEN,
            "MEETING_PARTICIPANT_LEAVE_FORBIDDEN",
            "meeting-participant-leave-forbidden",
            "모임 나가기 권한 없음",
            "방장은 모임을 나갈 수 없으며, 생성한 모임을 삭제해야 합니다."
    ),
    INVALID_MEETING_PARTICIPATION_INPUT(
            HttpStatus.BAD_REQUEST,
            "INVALID_MEETING_PARTICIPATION_INPUT",
            "invalid-meeting-participation-input",
            "모임 참여 입력 오류",
            "모임 참여 입력 값이 모임 설정과 맞지 않습니다."
    ),
    UNSUPPORTED_DEPARTURE_REGION(
            HttpStatus.BAD_REQUEST,
            "UNSUPPORTED_DEPARTURE_REGION",
            "unsupported-departure-region",
            "지원하지 않는 출발지 지역",
            "현재 출발지는 서울특별시 또는 경기도 내에서만 설정할 수 있습니다."
    ),
    ACTUAL_ROUTE_RECOMMENDATION_FORBIDDEN(HttpStatus.FORBIDDEN, "ACTUAL_ROUTE_RECOMMENDATION_FORBIDDEN", "actual-route-recommendation-forbidden", "실제시간 추천 권한 없음", "방장만 실제시간 장소 추천을 계산할 수 있습니다."),
    ACTUAL_ROUTE_RECOMMENDATION_NOT_READY(HttpStatus.CONFLICT, "ACTUAL_ROUTE_RECOMMENDATION_NOT_READY", "actual-route-recommendation-not-ready", "실제시간 추천 준비 안 됨", "모든 참여자의 출발지와 이동수단 입력 후 계산할 수 있습니다."),
    ACTUAL_ROUTE_RECOMMENDATION_COOLDOWN(HttpStatus.TOO_MANY_REQUESTS, "ACTUAL_ROUTE_RECOMMENDATION_COOLDOWN", "actual-route-recommendation-cooldown", "실제시간 추천 재호출 제한", "잠시 후 다시 계산할 수 있습니다."),
    ACTUAL_ROUTE_RECOMMENDATION_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "ACTUAL_ROUTE_RECOMMENDATION_UNAVAILABLE", "actual-route-recommendation-unavailable", "실제시간 추천 사용 불가", "카카오 경로 조회를 완료하지 못했습니다.");

    private static final String TYPE_PREFIX = "urn:moyeo:problem:";

    private final HttpStatus status;
    private final String code;
    private final URI type;
    private final String title;
    private final String detail;

    MeetingErrorCode(HttpStatus status, String code, String type, String title, String detail) {
        this.status = status;
        this.code = code;
        this.type = URI.create(TYPE_PREFIX + type);
        this.title = title;
        this.detail = detail;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public URI type() {
        return type;
    }

    @Override
    public String title() {
        return title;
    }

    @Override
    public String detail() {
        return detail;
    }
}
