package com.moyeo.service.member;

import com.moyeo.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

import java.net.URI;

public enum MemberProfileImageErrorCode implements ErrorCode {
    MEMBER_PROFILE_IMAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "member-profile-image-not-found", "등록된 프로필 사진이 없습니다."),
    MEMBER_PROFILE_IMAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "member-profile-image-unavailable",
            "프로필 사진 저장소를 일시적으로 이용할 수 없습니다.");

    private final HttpStatus status;
    private final URI type;
    private final String message;

    MemberProfileImageErrorCode(HttpStatus status, String type, String message) {
        this.status = status;
        this.type = URI.create("urn:moyeo:problem:" + type);
        this.message = message;
    }

    @Override
    public HttpStatus status() { return status; }

    @Override
    public String code() { return name(); }

    @Override
    public URI type() { return type; }

    @Override
    public String title() { return message; }

    @Override
    public String detail() { return message; }
}
