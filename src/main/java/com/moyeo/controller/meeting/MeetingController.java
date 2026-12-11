package com.moyeo.controller.meeting;

import com.moyeo.global.security.CurrentMember;
import com.moyeo.service.member.AuthenticatedMember;
import com.moyeo.service.meeting.MeetingService;
import com.moyeo.service.meeting.MeetingCoverApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Encoding;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/meetings")
@Tag(name = "Meeting", description = "모임 생성, 초대 코드 조회, 회원·게스트 참여 API")
public class MeetingController {

    private final MeetingService meetingService;

    private final MeetingCoverApplicationService coverApplicationService;

    public MeetingController(MeetingService meetingService, MeetingCoverApplicationService coverApplicationService) {
        this.meetingService = meetingService;
        this.coverApplicationService = coverApplicationService;
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "내 모임 홈 목록", description = "로그인 회원이 방장 또는 회원 참여자로 속한 진행 중 및 확정 모임을 반환합니다.")
    public MyMeetingListResponse getMyMeetings(@Parameter(hidden = true) @CurrentMember AuthenticatedMember member) {
        return MyMeetingListResponse.from(meetingService.getMyMeetings(member));
    }

    @GetMapping("/{meetingId}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "내 모임 상세 조회",
            description = "로그인 회원이 방장 또는 회원 참여자로 속한 모임의 상세 정보를 반환합니다. 최대 참여 인원과 현재 참여 인원은 방장을 포함하며, 참여자 목록의 isMe로 현재 사용자를 표시합니다."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "내 모임 상세 조회 성공", content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = MyMeetingDetailResponse.class),
                    examples = @ExampleObject(name = "모임 상세", value = """
                            {
                              "meetingId": 17,
                              "name": "주말 저녁 모임",
                              "description": null,
                              "coverImageUrl": null,
                              "hostNickname": "moyeo1",
                              "maxParticipants": 5,
                              "participantCount": 2,
                              "confirmedScheduleDate": null,
                              "confirmedStartTime": null,
                              "confirmedEndTime": null,
                              "confirmedPlaceName": null,
                              "participants": [
                                { "participantId": 31, "userId": 42, "nickname": "moyeo1", "participantType": "HOST", "isMe": true },
                                { "participantId": 32, "userId": null, "nickname": "게스트", "participantType": "GUEST", "isMe": false }
                              ]
                            }
                            """))),
            @ApiResponse(responseCode = "400", description = "모임 ID 타입 불일치", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(name = "COMMON_TYPE_MISMATCH", value = """
                            { "type": "urn:moyeo:problem:type-mismatch", "title": "요청값 타입 불일치", "status": 400, "detail": "요청값의 타입이 올바르지 않습니다.", "instance": "/api/meetings/abc", "code": "COMMON_TYPE_MISMATCH" }
                            """))),
            @ApiResponse(responseCode = "401", description = "인증 필요", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(name = "AUTHENTICATION_REQUIRED", value = """
                            { "type": "urn:moyeo:problem:authentication-required", "title": "Authentication required", "status": 401, "detail": "Authentication is required.", "instance": "/api/meetings/17", "code": "AUTHENTICATION_REQUIRED" }
                            """))),
            @ApiResponse(responseCode = "403", description = "닉네임 온보딩 필요", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                            { "type": "urn:moyeo:problem:onboarding-required", "title": "Onboarding required", "status": 403, "detail": "Nickname onboarding must be completed first.", "instance": "/api/meetings/17", "code": "ONBOARDING_REQUIRED" }
                            """))),
            @ApiResponse(responseCode = "404", description = "참여 중인 모임을 찾을 수 없음", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(name = "MEETING_NOT_FOUND", value = """
                            { "type": "urn:moyeo:problem:meeting-not-found", "title": "모임 없음", "status": 404, "detail": "해당 모임을 찾을 수 없습니다.", "instance": "/api/meetings/17", "code": "MEETING_NOT_FOUND" }
                            """)))
    })
    public MyMeetingDetailResponse getMyMeetingDetail(
            @Parameter(description = "조회할 모임 ID. 64비트 정수입니다.", example = "17") @PathVariable Long meetingId,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member
    ) {
        return MyMeetingDetailResponse.from(meetingService.getMyMeetingDetail(meetingId, member));
    }

    @PatchMapping(value = "/{meetingId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "방장 모임 정보 수정", description = """
            닉네임 온보딩을 완료한 방장이 모임 이름·설명·최대 참여 인원·커버 사진을 함께 수정합니다.
            `request`는 필수 application/json 파트입니다. 이름, 설명, 정원은 생략하면 유지하고,
            설명은 null이나 공백을 보내면 지웁니다. 이름과 정원은 null을 허용하지 않습니다.
            정원은 방장 포함 2~20명이며, 현재 참여 인원보다 작을 수 없습니다. 이미 정원이 찼거나
            모임이 최종 확정되면 정원 변경만 막습니다. 기존 정원을 유지하려면 해당 필드를 생략합니다.
            마감 또는 일부 확정 상태만으로는 수정이 제한되지 않습니다.

            커버 동작은 KEEP(기본값), REPLACE, DELETE 중 하나입니다. REPLACE에만 coverImage 파일을
            함께 보냅니다. 파일의 디코딩, 업로드 또는 모임 정보 저장에 실패하면 변경 전체가 적용되지
            않습니다. 수정 성공 응답은 본문 없는 204이며, 최신 값은 GET /api/meetings/{meetingId}로 조회합니다.

            **브라우저 FormData 예시**

            사진이 없어도 multipart/form-data를 사용합니다. request는 application/json 타입의
            Blob으로 추가합니다. 요청 전체의 Content-Type 헤더는 브라우저가 boundary까지 설정합니다.
            apiBaseUrl에는 백엔드 주소를, selectedFile에는 파일 입력에서 선택한 JPEG 또는 PNG 파일을 사용합니다.

            ```javascript
            function updateMeeting(apiBaseUrl, meetingId, accessToken, changes, coverImage) {
              const formData = new FormData();
              formData.append("request", new Blob([JSON.stringify(changes)], {
                type: "application/json"
              }), "request.json");

              if (changes.coverAction === "REPLACE") {
                formData.append("coverImage", coverImage);
              }

              return fetch(new URL("/api/meetings/" + meetingId, apiBaseUrl), {
                method: "PATCH",
                headers: { Authorization: "Bearer " + accessToken },
                body: formData
              });
            }

            // 이름을 바꾸고 사진을 유지합니다.
            await updateMeeting(apiBaseUrl, meetingId, accessToken, { name: "주말 모임", coverAction: "KEEP" });
            // 사진을 교체하거나 삭제할 때는 아래 호출 중 하나를 사용합니다.
            // await updateMeeting(apiBaseUrl, meetingId, accessToken, { coverAction: "REPLACE" }, selectedFile);
            // await updateMeeting(apiBaseUrl, meetingId, accessToken, { coverAction: "DELETE" });
            ```
            """, requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true,
            content = @Content(mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                    encoding = @Encoding(name = "request", contentType = MediaType.APPLICATION_JSON_VALUE),
                    examples = {
                            @ExampleObject(name = "KEEP", description = "커버는 유지하고 이름을 변경하며 설명을 삭제합니다.", value = """
                                    {"request":{"name":"주말 모임","description":null,"coverAction":"KEEP"}}
                                    """),
                            @ExampleObject(name = "REPLACE", description = "coverImage 파일 파트를 함께 보냅니다.", value = """
                                    {"request":{"maxParticipants":5,"coverAction":"REPLACE"}}
                                    """),
                            @ExampleObject(name = "DELETE", description = "파일 없이 기존 커버를 삭제합니다.", value = """
                                    {"request":{"coverAction":"DELETE"}}
                                    """)
                    })))
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "모임 수정 성공 (응답 본문 없음)", content = @Content),
            @ApiResponse(responseCode = "400", description = "요청 파트, 필드 또는 파일 조합 오류", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = {
                            @ExampleObject(name = "COMMON_INVALID_REQUEST", value = """
                                    {"type":"urn:moyeo:problem:invalid-request","title":"잘못된 요청","status":400,"detail":"요청을 처리할 수 없습니다.","instance":"/api/meetings/17","code":"COMMON_INVALID_REQUEST"}
                                    """),
                            @ExampleObject(name = "COMMON_MALFORMED_REQUEST", value = """
                                    {"type":"urn:moyeo:problem:malformed-request","title":"잘못된 요청 본문","status":400,"detail":"요청 본문을 읽을 수 없습니다.","instance":"/api/meetings/17","code":"COMMON_MALFORMED_REQUEST"}
                                    """),
                            @ExampleObject(name = "COMMON_MISSING_REQUIRED_VALUE", value = """
                                    {"type":"urn:moyeo:problem:missing-required-value","title":"필수 요청값 누락","status":400,"detail":"필수 요청값이 누락되었습니다.","instance":"/api/meetings/17","code":"COMMON_MISSING_REQUIRED_VALUE"}
                                    """),
                            @ExampleObject(name = "COMMON_TYPE_MISMATCH", value = """
                                    {"type":"urn:moyeo:problem:type-mismatch","title":"요청값 타입 불일치","status":400,"detail":"요청값의 타입이 올바르지 않습니다.","instance":"/api/meetings/abc","code":"COMMON_TYPE_MISMATCH"}
                                    """),
                            @ExampleObject(name = "COMMON_VALIDATION_FAILED", value = """
                                    {"type":"urn:moyeo:problem:validation-failed","title":"요청 검증 실패","status":400,"detail":"요청 값이 올바르지 않습니다.","instance":"/api/meetings/17","code":"COMMON_VALIDATION_FAILED","errors":[{"field":"maxParticipants","reason":"must be greater than or equal to 2"}]}
                                    """)
                    })),
            @ApiResponse(responseCode = "401", description = "인증 필요", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = {
                            @ExampleObject(name = "AUTHENTICATION_REQUIRED", value = """
                                    {"type":"urn:moyeo:problem:authentication-required","title":"Authentication required","status":401,"detail":"Authentication is required.","instance":"/api/meetings/17","code":"AUTHENTICATION_REQUIRED"}
                                    """)
                    })),
            @ApiResponse(responseCode = "403", description = "방장 권한 또는 닉네임 온보딩 필요", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = {
                            @ExampleObject(name = "MEETING_UPDATE_FORBIDDEN", value = """
                                    {"type":"urn:moyeo:problem:meeting-update-forbidden","title":"모임 수정 권한 없음","status":403,"detail":"모임 방장만 모임 정보를 수정할 수 있습니다.","instance":"/api/meetings/17","code":"MEETING_UPDATE_FORBIDDEN"}
                                    """),
                            @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                                    {"type":"urn:moyeo:problem:onboarding-required","title":"Onboarding required","status":403,"detail":"Nickname onboarding must be completed first.","instance":"/api/meetings/17","code":"ONBOARDING_REQUIRED"}
                                    """)
                    })),
            @ApiResponse(responseCode = "404", description = "모임 없음", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = {
                            @ExampleObject(name = "MEETING_NOT_FOUND", value = """
                                    {"type":"urn:moyeo:problem:meeting-not-found","title":"모임 없음","status":404,"detail":"해당 모임을 찾을 수 없습니다.","instance":"/api/meetings/17","code":"MEETING_NOT_FOUND"}
                                    """)
                    })),
            @ApiResponse(responseCode = "409", description = "정원 변경 충돌", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = {
                            @ExampleObject(name = "MEETING_CAPACITY_UPDATE_LOCKED", value = """
                                    {"type":"urn:moyeo:problem:meeting-capacity-update-locked","title":"모임 정원 변경 불가","status":409,"detail":"정원이 찼거나 최종 확정된 모임은 최대 참여 인원을 변경할 수 없습니다.","instance":"/api/meetings/17","code":"MEETING_CAPACITY_UPDATE_LOCKED"}
                                    """),
                            @ExampleObject(name = "MEETING_CAPACITY_BELOW_PARTICIPANT_COUNT", value = """
                                    {"type":"urn:moyeo:problem:meeting-capacity-below-participant-count","title":"현재 참여 인원보다 작은 정원","status":409,"detail":"최대 참여 인원은 현재 참여 인원보다 작을 수 없습니다.","instance":"/api/meetings/17","code":"MEETING_CAPACITY_BELOW_PARTICIPANT_COUNT"}
                                    """)
                    })),
            @ApiResponse(responseCode = "413", description = "업로드 제한 초과", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = {
                            @ExampleObject(name = "COMMON_PAYLOAD_TOO_LARGE", value = """
                                    {"type":"urn:moyeo:problem:payload-too-large","title":"요청 크기 초과","status":413,"detail":"요청 데이터의 크기가 허용 범위를 초과했습니다.","instance":"/api/meetings/17","code":"COMMON_PAYLOAD_TOO_LARGE"}
                                    """)
                    })),
            @ApiResponse(responseCode = "415", description = "지원하지 않는 요청 또는 사진 형식", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = {
                            @ExampleObject(name = "COMMON_UNSUPPORTED_MEDIA_TYPE", value = """
                                    {"type":"urn:moyeo:problem:unsupported-media-type","title":"지원하지 않는 미디어 타입","status":415,"detail":"해당 Content-Type은 지원하지 않습니다.","instance":"/api/meetings/17","code":"COMMON_UNSUPPORTED_MEDIA_TYPE"}
                                    """)
                    })),
            @ApiResponse(responseCode = "500", description = "멀티파트 읽기 또는 서버 내부 오류", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = {
                            @ExampleObject(name = "COMMON_INTERNAL_SERVER_ERROR", value = """
                                    {"type":"urn:moyeo:problem:internal-server-error","title":"서버 오류","status":500,"detail":"서버 내부 오류가 발생했습니다.","instance":"/api/meetings/17","code":"COMMON_INTERNAL_SERVER_ERROR"}
                                    """)
                    })),
            @ApiResponse(responseCode = "503", description = "커버 업로드 저장소 이용 불가", content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = {
                            @ExampleObject(name = "MEETING_COVER_IMAGE_UNAVAILABLE", value = """
                                    {"type":"urn:moyeo:problem:meeting-cover-image-unavailable","title":"모임 커버 이미지 서비스 이용 불가","status":503,"detail":"모임 커버 이미지 서비스를 일시적으로 이용할 수 없습니다.","instance":"/api/meetings/17","code":"MEETING_COVER_IMAGE_UNAVAILABLE"}
                                    """)
                    }))
    })
    public void updateMeeting(
            @Parameter(description = "수정할 모임 ID. 64비트 정수입니다.", example = "17") @PathVariable Long meetingId,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @Valid @RequestPart("request") UpdateMeetingRequest request,
            @Parameter(description = "REPLACE에만 사용하는 JPEG 또는 PNG 파일입니다. 최대 10MB, 13MP, 각 변 8,000px 이하입니다.")
            @RequestPart(value = "coverImage", required = false) MultipartFile coverImage
    ) {
        coverApplicationService.updateMeeting(meetingId, member, request.toCommand(), coverImage);
    }

    @GetMapping("/invitations/{inviteCode}/members/me/participation")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "내 모임 참여 응답 조회",
            description = "로그인한 방장 또는 회원이 수정 화면에 표시할 본인의 일정 가능 응답과 출발지 응답을 조회합니다. 게스트 참여자는 지원하지 않습니다."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "내 참여 응답 조회 성공"),
            @ApiResponse(responseCode = "401", description = "인증 필요"),
            @ApiResponse(responseCode = "403", description = "닉네임 온보딩 필요", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                    { "code": "ONBOARDING_REQUIRED", "status": 403 }
                    """))),
            @ApiResponse(responseCode = "404", description = "초대 코드 또는 본인 참여 정보 없음")
    })
    public MyParticipationResponse getMyParticipation(
            @PathVariable String inviteCode,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member
    ) {
        return MyParticipationResponse.from(meetingService.getMyParticipation(inviteCode, member));
    }

    @GetMapping("/invitations/{inviteCode}/guests/{nickname}/participation")
    @Operation(
            summary = "게스트 모임 참여 응답 조회",
            description = "초대 코드와 게스트 닉네임으로 식별한 게스트의 일정 가능 응답과 출발지 응답을 조회합니다. 현재 게스트 참여 응답 수정 API와 동일하게 비밀번호나 토큰을 다시 확인하지 않습니다."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "게스트 참여 응답 조회 성공"),
            @ApiResponse(responseCode = "404", description = "초대 코드 또는 게스트 참여 정보 없음")
    })
    public MyParticipationResponse getGuestParticipation(
            @PathVariable String inviteCode,
            @PathVariable String nickname
    ) {
        return MyParticipationResponse.from(meetingService.getGuestParticipation(inviteCode, nickname));
    }

    @PatchMapping("/invitations/{inviteCode}/members/me/participation/schedule-response")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "내 일정 참여 응답 수정",
            description = "로그인한 방장 또는 회원의 일정 가능 응답 전체를 교체합니다. DATE_ONLY는 availableDates만, DATE_AND_TIME은 availableTimeRanges만 보냅니다. 일정 조율이 없는 모임에서는 수정할 수 없습니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = {
                            @ExampleObject(
                                    name = "DATE_ONLY",
                                    description = "기존 후보 날짜 중 가능한 날짜만 다시 선택합니다.",
                                    value = """
                                            {
                                              "availableDates": ["2026-07-10", "2026-07-12"]
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "DATE_AND_TIME",
                                    description = "초대 조회로 받은 모임장 선택 시간대 안에서 가능한 시간대를 다시 선택합니다.",
                                    value = """
                                            {
                                              "availableTimeRanges": [
                                                {
                                                  "candidateDate": "2026-07-10",
                                                  "startTime": "18:00",
                                                  "endTime": "20:00"
                                                }
                                              ]
                                            }
                                            """
                            )
                    })
            )
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "내 일정 참여 응답 수정 성공"),
            @ApiResponse(responseCode = "400", description = "모임 유형과 맞지 않거나 유효하지 않은 일정 응답"),
            @ApiResponse(responseCode = "401", description = "인증 필요"),
            @ApiResponse(responseCode = "403", description = "닉네임 온보딩 필요", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                    { "code": "ONBOARDING_REQUIRED", "status": 403 }
                    """))),
            @ApiResponse(responseCode = "404", description = "초대 코드 또는 본인 참여 정보 없음"),
            @ApiResponse(responseCode = "409", description = "마감 또는 확정된 모임")
    })
    public MyParticipationResponse updateMyScheduleResponse(
            @PathVariable String inviteCode,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @NotNull @Valid @RequestBody SaveParticipationRequest.ScheduleResponseRequest request
    ) {
        return MyParticipationResponse.from(meetingService.updateMyScheduleResponse(
                inviteCode,
                member,
                SaveParticipationRequest.toCommand(request, null)
        ));
    }

    @PatchMapping("/invitations/{inviteCode}/members/me/participation/departure")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "내 출발지 참여 응답 수정",
            description = "로그인한 방장 또는 회원의 출발지와 교통수단 응답 전체를 교체합니다. 장소 조율이 없는 모임에서는 수정할 수 없습니다. 성공 시 저장된 실제 이동시간 추천을 삭제하며, 다음 장소 현황 조회에서 최신 입력으로 다시 계산합니다. 확정된 장소는 유지합니다."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "내 출발지 참여 응답 수정 성공"),
            @ApiResponse(responseCode = "400", description = "모임 유형과 맞지 않거나 유효하지 않은 출발지 응답", content = @Content(examples = @ExampleObject(name = "지원하지 않는 출발지 지역", value = """
                    {
                      "code": "UNSUPPORTED_DEPARTURE_REGION",
                      "status": 400
                    }
                    """))),
            @ApiResponse(responseCode = "401", description = "인증 필요"),
            @ApiResponse(responseCode = "403", description = "닉네임 온보딩 필요", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                    { "code": "ONBOARDING_REQUIRED", "status": 403 }
                    """))),
            @ApiResponse(responseCode = "404", description = "초대 코드 또는 본인 참여 정보 없음"),
            @ApiResponse(responseCode = "409", description = "마감 또는 확정된 모임")
    })
    public MyParticipationResponse updateMyDeparture(
            @PathVariable String inviteCode,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @NotNull @Valid @RequestBody SaveParticipationRequest.DepartureRequest request
    ) {
        return MyParticipationResponse.from(meetingService.updateMyDeparture(
                inviteCode,
                member,
                SaveParticipationRequest.toCommand(null, request).departure()
        ));
    }

    @PatchMapping("/invitations/{inviteCode}/guests/{nickname}/participation/schedule-response")
    @Operation(
            summary = "게스트 일정 참여 응답 수정",
            description = "초대 코드와 게스트 닉네임으로 대상을 식별한 뒤, 일정 응답 전체를 교체합니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = {
                            @ExampleObject(name = "DATE_ONLY", value = """
                                    {
                                      "availableDates": ["2026-07-10", "2026-07-12"]
                                    }
                                    """),
                            @ExampleObject(name = "DATE_AND_TIME", value = """
                                    {
                                      "availableTimeRanges": [
                                        {
                                          "candidateDate": "2026-07-10",
                                          "startTime": "18:00",
                                          "endTime": "20:00"
                                        }
                                      ]
                                    }
                                    """)
                    })
            )
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "게스트 일정 참여 응답 수정 성공"),
            @ApiResponse(responseCode = "400", description = "유효하지 않은 일정 응답"),
            @ApiResponse(responseCode = "404", description = "초대 코드 또는 게스트 참여 정보 없음"),
            @ApiResponse(responseCode = "409", description = "마감 또는 확정된 모임")
    })
    public MyParticipationResponse updateGuestScheduleResponse(
            @PathVariable String inviteCode,
            @PathVariable String nickname,
            @NotNull @Valid @RequestBody SaveParticipationRequest.ScheduleResponseRequest request
    ) {
        return MyParticipationResponse.from(meetingService.updateGuestScheduleResponse(
                inviteCode,
                nickname,
                SaveParticipationRequest.toCommand(request, null)
        ));
    }

    @PatchMapping("/invitations/{inviteCode}/guests/{nickname}/participation/departure")
    @Operation(
            summary = "게스트 출발지 참여 응답 수정",
            description = "초대 코드와 게스트 닉네임으로 대상을 식별한 뒤, 출발지와 교통수단 응답을 교체합니다. 성공 시 저장된 실제 이동시간 추천을 삭제하며, 다음 장소 현황 조회에서 최신 입력으로 다시 계산합니다. 확정된 장소는 유지합니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = @ExampleObject(value = """
                            {
                              "name": "회사",
                              "address": "서울 마포구 월드컵북로 120",
                              "latitude": 37.5665,
                              "longitude": 126.9780,
                              "transportationMode": "PUBLIC_TRANSIT"
                            }
                            """))
            )
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "게스트 출발지 참여 응답 수정 성공"),
            @ApiResponse(responseCode = "400", description = "유효하지 않은 출발지 응답", content = @Content(examples = @ExampleObject(name = "지원하지 않는 출발지 지역", value = """
                    {
                      "code": "UNSUPPORTED_DEPARTURE_REGION",
                      "status": 400
                    }
                    """))),
            @ApiResponse(responseCode = "404", description = "초대 코드 또는 게스트 참여 정보 없음"),
            @ApiResponse(responseCode = "409", description = "마감 또는 확정된 모임")
    })
    public MyParticipationResponse updateGuestDeparture(
            @PathVariable String inviteCode,
            @PathVariable String nickname,
            @NotNull @Valid @RequestBody SaveParticipationRequest.DepartureRequest request
    ) {
        return MyParticipationResponse.from(meetingService.updateGuestDeparture(
                inviteCode,
                nickname,
                SaveParticipationRequest.toCommand(null, request).departure()
        ));
    }

    @DeleteMapping("/{meetingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "방장 모임 삭제", description = "방장은 진행 중·확정 모임을 포함해 자신이 생성한 모임을 삭제할 수 있습니다. 참여자, 일정 응답·후보, 모임 출발지 검색 이력과 커버 이미지도 함께 삭제합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "모임 삭제 성공"),
            @ApiResponse(responseCode = "401", description = "인증 필요", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(value = """
                    { "code": "AUTHENTICATION_REQUIRED", "status": 401 }
                    """))),
            @ApiResponse(responseCode = "403", description = "닉네임 온보딩 미완료 또는 방장이 아님", content = @Content(mediaType = "application/problem+json", examples = {
                    @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                            { "code": "ONBOARDING_REQUIRED", "status": 403 }
                            """),
                    @ExampleObject(name = "MEETING_DELETION_FORBIDDEN", value = """
                            { "code": "MEETING_DELETION_FORBIDDEN", "status": 403 }
                            """)
            })),
            @ApiResponse(responseCode = "404", description = "모임 없음", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(value = """
                    { "code": "MEETING_NOT_FOUND", "status": 404 }
                    """)))
    })
    public void deleteMeeting(
            @PathVariable Long meetingId,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member
    ) {
        coverApplicationService.deleteMeeting(meetingId, member);
    }

    @DeleteMapping("/{meetingId}/participation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "회원 모임 나가기", description = "로그인 회원 참여자(MEMBER)는 상태와 무관하게 본인 참여를 취소할 수 있습니다. 참여자 행과 일정 응답·출발지 정보는 hard delete됩니다. 방장은 이 API 대신 모임 삭제를 사용합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "모임 나가기 성공"),
            @ApiResponse(responseCode = "401", description = "인증 필요", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(value = """
                    { "code": "AUTHENTICATION_REQUIRED", "status": 401 }
                    """))),
            @ApiResponse(responseCode = "403", description = "닉네임 온보딩 미완료 또는 방장 참여자", content = @Content(mediaType = "application/problem+json", examples = {
                    @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                            { "code": "ONBOARDING_REQUIRED", "status": 403 }
                            """),
                    @ExampleObject(name = "MEETING_PARTICIPANT_LEAVE_FORBIDDEN", value = """
                            { "code": "MEETING_PARTICIPANT_LEAVE_FORBIDDEN", "status": 403 }
                            """)
            })),
            @ApiResponse(responseCode = "404", description = "모임 또는 본인 참여 정보 없음", content = @Content(mediaType = "application/problem+json", examples = {
                    @ExampleObject(name = "MEETING_NOT_FOUND", value = """
                            { "code": "MEETING_NOT_FOUND", "status": 404 }
                            """),
                    @ExampleObject(name = "MEETING_PARTICIPANT_NOT_FOUND", value = """
                            { "code": "MEETING_PARTICIPANT_NOT_FOUND", "status": 404 }
                            """)
            }))
    })
    public void leaveMeeting(
            @PathVariable Long meetingId,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member
    ) {
        meetingService.leaveMeeting(meetingId, member);
    }

    @PatchMapping("/{meetingId}/participants/me/nickname")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "모임 내 본인 닉네임 수정", description = "방장 또는 로그인 회원이 해당 모임에서 표시되는 본인 닉네임만 수정합니다. 기본 프로필 닉네임은 변경하지 않으며, 회원·방장 닉네임 중복은 허용됩니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "모임 내 닉네임 수정 성공"),
            @ApiResponse(responseCode = "400", description = "닉네임 검증 실패", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(value = """
                    { "code": "COMMON_VALIDATION_FAILED", "status": 400 }
                    """))),
            @ApiResponse(responseCode = "401", description = "인증 필요", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(value = """
                    { "code": "AUTHENTICATION_REQUIRED", "status": 401 }
                    """))),
            @ApiResponse(responseCode = "403", description = "닉네임 온보딩 미완료", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(value = """
                    { "code": "ONBOARDING_REQUIRED", "status": 403 }
                    """))),
            @ApiResponse(responseCode = "404", description = "모임 또는 본인 참여 정보 없음", content = @Content(mediaType = "application/problem+json", examples = {
                    @ExampleObject(name = "MEETING_NOT_FOUND", value = """
                            { "code": "MEETING_NOT_FOUND", "status": 404 }
                            """),
                    @ExampleObject(name = "MEETING_PARTICIPANT_NOT_FOUND", value = """
                            { "code": "MEETING_PARTICIPANT_NOT_FOUND", "status": 404 }
                            """)
            }))
    })
    public MeetingParticipantNicknameResponse updateMeetingParticipantNickname(
            @PathVariable Long meetingId,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @Valid @RequestBody UpdateMeetingParticipantNicknameRequest request
    ) {
        return MeetingParticipantNicknameResponse.from(
                meetingService.updateMeetingParticipantNickname(meetingId, member, request.nickname())
        );
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Hidden
    @Operation(
            summary = "모임 생성",
            description = """
                    로그인한 사용자가 방장이 되어 모임 설정과 자신의 참여 정보를 한 요청으로 저장합니다.<br>
                    생성 응답은 meetingId와 inviteCode를 반환합니다.
                    <ul>
                      <li>SCHEDULE_ONLY: SCR-06 기본 정보 -> SCR-07 일정 정하기 -> SCR-09 마감 시간 -> SCR-10 완료. 일정 조율(VOTE)만 사용합니다.</li>
                      <li>PLACE_ONLY: SCR-06 기본 정보 -> SCR-08 장소 정하기 -> SCR-09 마감 시간 -> SCR-10 완료. 서버가 중간지점 장소 추천(RECOMMEND)으로 생성합니다.</li>
                      <li>SCHEDULE_AND_PLACE: SCR-06 기본 정보 -> SCR-07 일정 정하기 -> SCR-08 장소 정하기 -> SCR-09 마감 시간 -> SCR-10 완료. 일정 조율(VOTE)과 중간지점 장소 추천(RECOMMEND)으로 생성합니다.</li>
                    </ul>
                    장소 추천 전략은 생성 요청에서 받지 않으며, 서버가 결정합니다.
                    확정 일정/확정 장소 직접 입력 플로우는 이번 MVP 생성 범위에서 제외하며, 추후 회의에서 재검토합니다.
                    """,
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(
                            mediaType = "application/json",
                            examples = {
                                    @ExampleObject(
                                            name = "SCHEDULE_AND_PLACE",
                                            description = "일정 조율과 장소 조율에 필요한 후보 날짜, 방장 가능 시간, 출발지를 한 번에 저장합니다.",
                                            value = """
                                                    {
                                                      "name": "토요일 저녁 모임",
                                                      "description": "오랜만에 같이 저녁 먹어요.",
                                                      "maxParticipants": 6,
                                                      "planningType": "SCHEDULE_AND_PLACE",
                                                      "scheduleInputType": "DATE_AND_TIME",
                                                      "availableStartTime": "17:00",
                                                      "availableEndTime": "23:00",
                                                      "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                      "scheduleResponse": {
                                                        "availableTimeRanges": [
                                                          {"candidateDate": "2026-07-10", "startTime": "18:00", "endTime": "20:00"}
                                                        ]
                                                      },
                                                      "departure": {
                                                        "name": "회사", "address": "서울 강남구 테헤란로 123",
                                                        "latitude": 37.498095, "longitude": 127.027610,
                                                        "transportationMode": "PUBLIC_TRANSIT"
                                                      },
                                                      "deadlineMinutes": 1440
                                                    }
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_ONLY_DATE_ONLY",
                                            description = "날짜만 정하는 일정 모임입니다. 후보 날짜가 방장의 가능 날짜이며 시간대와 scheduleResponse는 보내지 않습니다.",
                                            value = """
                                                    {
                                                      "name": "저녁 일정 정하기",
                                                      "description": "먼저 가능한 날짜를 정해요.",
                                                      "maxParticipants": 4,
                                                      "planningType": "SCHEDULE_ONLY",
                                                      "scheduleInputType": "DATE_ONLY",
                                                      "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                      "deadlineMinutes": 180
                                                    }
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "PLACE_ONLY",
                                            description = "장소만 정하는 생성 요청입니다. 방장 출발지를 함께 보내며 일정 관련 필드는 보내지 않습니다.",
                                            value = """
                                                    {
                                                      "name": "카페 장소 정하기",
                                                      "description": "먼저 갈 장소를 정해요.",
                                                      "maxParticipants": 8,
                                                      "planningType": "PLACE_ONLY",
                                                      "departure": {
                                                        "name": "회사", "address": "서울 강남구 테헤란로 123",
                                                        "latitude": 37.498095, "longitude": 127.027610,
                                                        "transportationMode": "PUBLIC_TRANSIT"
                                                      },
                                                      "deadlineMinutes": 720
                                                    }
                                                    """
                                    )
                            }
                    )
            )
    )
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "모임 생성 성공"),
            @ApiResponse(
                    responseCode = "400",
                    description = "요청 형식 검증 실패 또는 선택한 모임 플로우와 참여 입력의 불일치",
                    content = @Content(examples = {
                            @ExampleObject(
                                    name = "요청 형식 검증 실패",
                                    value = """
                                            {
                                              "code": "COMMON_VALIDATION_FAILED",
                                              "status": 400
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "모임 플로우와 참여 입력 불일치",
                                    value = """
                                            {
                                              "code": "INVALID_MEETING_PARTICIPATION_INPUT",
                                              "status": 400
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "지원하지 않는 출발지 지역",
                                    value = """
                                            {
                                              "code": "UNSUPPORTED_DEPARTURE_REGION",
                                              "status": 400
                                            }
                                            """
                            )
                    })
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Access Token 없음, 만료 또는 유효하지 않음",
                    content = @Content(examples = @ExampleObject(value = """
                            {
                              "code": "AUTHENTICATION_REQUIRED",
                              "status": 401
                            }
                            """))
            )
    })
    public CreateMeetingResponse createMeeting(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @Valid @RequestBody CreateMeetingRequest request
    ) {
        return CreateMeetingResponse.from(meetingService.createMeeting(
                member, request.toCommand(), request.scheduleCandidateDates(), request.toParticipationCommand()
        ));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "커버 사진을 포함한 모임 생성",
            description = """
                    **출발지 이름 공통 안내**
                    장소 조율이 포함된 `SCHEDULE_AND_PLACE` 또는 `PLACE_ONLY` 모임에서는 `departure`를 입력합니다.
                    이때 `departure.name`은 선택 입력(nullable)이며, 생략하면 장소 현황 응답에서 `departure.address`를 표시합니다.

                    커버 사진은 선택 사항입니다. 사진이 없어도 이 multipart API로 모임을 생성할 수 있습니다.
                    이때 `coverImage` 파트만 생략합니다. `request`는 문자열이 아니라
                    `application/json` 타입의 Blob 파트여야 합니다.

                    `request`에는 모임 설정과 방장의 후보 날짜·가능 일정·출발지를 선택한 플로우에 맞게
                    모두 담습니다. 성공 시 `meetingId`, `inviteCode`를 반환합니다.

                    `FormData` 요청에서 `Content-Type` 헤더는 직접 설정하지 마세요. 브라우저 또는 curl이
                    multipart boundary를 자동으로 추가합니다.

                    ```javascript
                    const formData = new FormData();
                    formData.append(
                      "request",
                      new Blob([JSON.stringify(requestBody)], { type: "application/json" })
                    );
                    if (coverImageFile) {
                      formData.append("coverImage", coverImageFile);
                    }

                    await fetch("/api/meetings", {
                      method: "POST",
                      headers: { Authorization: "Bearer {accessToken}" },
                      body: formData
                    });
                    ```
                    """
            , requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = {
                            @Content(
                                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    examples = {
                                            @ExampleObject(
                                                    name = "SCHEDULE_ONLY_DATE_ONLY_NO_DEADLINE",
                                                    description = """
                                                            마감 기한 없이 답변을 받는 날짜 선택 모임입니다.

                                                            - `noDeadline`을 `true`로 보냅니다.
                                                            - `deadlineMinutes`는 보내지 않거나 `null`로 보냅니다.
                                                            - `DATE_ONLY`이므로 `availableStartTime`, `availableEndTime`, `scheduleResponse`는 보내지 않습니다.
                                                            """,
                                                    value = """
                                                    {
                                                      "name": "여유롭게 날짜 정하기",
                                                      "description": "마감 없이 가능한 날짜를 받아요.",
                                                      "maxParticipants": 4,
                                                      "planningType": "SCHEDULE_ONLY",
                                                      "scheduleInputType": "DATE_ONLY",
                                                      "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                      "noDeadline": true
                                                    }
                                                    """
                                            ),
                                            @ExampleObject(
                                                    name = "SCHEDULE_AND_PLACE_DATE_AND_TIME",
                                                    description = """
                                                            **허용 `planningType`**
                                                            - `SCHEDULE_ONLY`
                                                            - `PLACE_ONLY`
                                                            - `SCHEDULE_AND_PLACE` ← 이 예시

                                                            **허용 `scheduleInputType`**
                                                            - `DATE_ONLY`
                                                            - `DATE_AND_TIME` ← 이 예시

                                                            **조건부 입력**
                                                            - `scheduleInputType=DATE_AND_TIME`: `availableStartTime`, `availableEndTime` 필수
                                                            - `scheduleInputType=DATE_ONLY`: 시간 필드 미전송

                                                            """,
                                                    value = """
                                                    {
                                                      "name": "토요일 저녁 모임",
                                                      "description": "오랜만에 같이 저녁 먹어요.",
                                                      "maxParticipants": 6,
                                                      "planningType": "SCHEDULE_AND_PLACE",
                                                      "scheduleInputType": "DATE_AND_TIME",
                                                      "availableStartTime": "17:00",
                                                      "availableEndTime": "23:00",
                                                      "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                      "scheduleResponse": {
                                                        "availableTimeRanges": [
                                                          {"candidateDate": "2026-07-10", "startTime": "18:00", "endTime": "20:00"}
                                                        ]
                                                      },
                                                      "departure": {
                                                        "name": "회사", "address": "서울 강남구 테헤란로 123",
                                                        "latitude": 37.498095, "longitude": 127.027610,
                                                        "transportationMode": "PUBLIC_TRANSIT"
                                                      },
                                                      "deadlineMinutes": 1440
                                                    }
                                                    """
                                            ),
                                            @ExampleObject(
                                                    name = "SCHEDULE_AND_PLACE_DATE_ONLY",
                                                    description = """
                                                            **허용 `planningType`**
                                                            - `SCHEDULE_ONLY`
                                                            - `PLACE_ONLY`
                                                            - `SCHEDULE_AND_PLACE` ← 이 예시

                                                            **허용 `scheduleInputType`**
                                                            - `DATE_ONLY` ← 이 예시
                                                            - `DATE_AND_TIME`

                                                            공통 시간대는 보내지 않습니다.
                                                            """,
                                                    value = """
                                                    {
                                                      "name": "주말 모임 정하기",
                                                      "description": "가능한 날짜와 장소를 정해요.",
                                                      "maxParticipants": 6,
                                                      "planningType": "SCHEDULE_AND_PLACE",
                                                      "scheduleInputType": "DATE_ONLY",
                                                      "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                      "departure": {"address": "서울 강남구 테헤란로 123", "latitude": 37.498095, "longitude": 127.027610, "transportationMode": "PUBLIC_TRANSIT"},
                                                      "deadlineMinutes": 1440
                                                    }
                                                    """
                                            ),
                                            @ExampleObject(
                                                    name = "SCHEDULE_ONLY_DATE_AND_TIME",
                                                    description = """
                                                            **허용 `planningType`**
                                                            - `SCHEDULE_ONLY` ← 이 예시
                                                            - `PLACE_ONLY`
                                                            - `SCHEDULE_AND_PLACE`

                                                            **허용 `scheduleInputType`**
                                                            - `DATE_ONLY`
                                                            - `DATE_AND_TIME` ← 이 예시

                                                            장소 관련 필드는 보내지 않습니다.
                                                            """,
                                                    value = """
                                                    {
                                                      "name": "저녁 일정 정하기",
                                                      "description": "가능한 날짜와 시간을 정해요.",
                                                      "maxParticipants": 4,
                                                      "planningType": "SCHEDULE_ONLY",
                                                      "scheduleInputType": "DATE_AND_TIME",
                                                      "availableStartTime": "17:00",
                                                      "availableEndTime": "23:00",
                                                      "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                      "scheduleResponse": {"availableTimeRanges": [{"candidateDate": "2026-07-10", "startTime": "18:00", "endTime": "20:00"}]},
                                                      "deadlineMinutes": 180
                                                    }
                                                    """
                                            ),
                                            @ExampleObject(
                                                    name = "SCHEDULE_ONLY_DATE_ONLY",
                                                    description = """
                                                            **허용 `planningType`**
                                                            - `SCHEDULE_ONLY` ← 이 예시
                                                            - `PLACE_ONLY`
                                                            - `SCHEDULE_AND_PLACE`

                                                            **허용 `scheduleInputType`**
                                                            - `DATE_ONLY` ← 이 예시
                                                            - `DATE_AND_TIME`

                                                            장소 추천 전략과 출발지 필드는 보내지 않습니다.
                                                            """,
                                                    value = """
                                                    {
                                                      "name": "주말 일정 정하기",
                                                      "description": "가능한 날짜를 정해요.",
                                                      "maxParticipants": 4,
                                                      "planningType": "SCHEDULE_ONLY",
                                                      "scheduleInputType": "DATE_ONLY",
                                                      "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                      "deadlineMinutes": 180
                                                    }
                                                    """
                                            ),
                                            @ExampleObject(
                                                    name = "PLACE_ONLY",
                                                    description = """
                                                            **허용 `planningType`**
                                                            - `SCHEDULE_ONLY`
                                                            - `PLACE_ONLY` ← 이 예시
                                                            - `SCHEDULE_AND_PLACE`

                                                            **`scheduleInputType`**
                                                            - `PLACE_ONLY`에서는 보내지 않습니다.

                                                            **출발지 표시 이름**
                                                            - `departure.name`은 선택 입력입니다. 생략하면 장소 현황 응답에서 `departure.address`를 표시합니다.

                                                            """,
                                                    value = """
                                                    {
                                                      "name": "카페 장소 정하기",
                                                      "description": "만날 장소를 정해요.",
                                                      "maxParticipants": 8,
                                                      "planningType": "PLACE_ONLY",
                                                      "departure": {"address": "서울 강남구 테헤란로 123", "latitude": 37.498095, "longitude": 127.027610, "transportationMode": "PUBLIC_TRANSIT"},
                                                      "deadlineMinutes": 720
                                                    }
                                                    """
                                            )
                                    }
                            ),
                            @Content(
                            mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                            encoding = @Encoding(name = "request", contentType = MediaType.APPLICATION_JSON_VALUE),
                            examples = {
                                    @ExampleObject(
                                            name = "SCHEDULE_ONLY_DATE_ONLY_NO_DEADLINE",
                                            description = """
                                                    마감 기한 없이 답변을 받는 날짜 선택 모임입니다.

                                                    - `request.noDeadline`를 `true`로 보냅니다.
                                                    - `request.deadlineMinutes`는 보내지 않거나 `null`로 보냅니다.
                                                    - `coverImage`는 선택 파일 파트이므로 필요할 때만 추가합니다.
                                                    """,
                                            value = """
                                                    {
                                                      "request": {
                                                        "name": "여유롭게 날짜 정하기",
                                                        "description": "마감 없이 가능한 날짜를 받아요.",
                                                        "maxParticipants": 4,
                                                        "planningType": "SCHEDULE_ONLY",
                                                        "scheduleInputType": "DATE_ONLY",
                                                        "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                        "noDeadline": true
                                                      }
                                                    }
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_AND_PLACE_DATE_AND_TIME",
                                            description = """
                                                    **허용 `planningType`**
                                                    - `SCHEDULE_ONLY`
                                                    - `PLACE_ONLY`
                                                    - `SCHEDULE_AND_PLACE` ← 이 예시

                                                    **허용 `scheduleInputType`**
                                                    - `DATE_ONLY`
                                                    - `DATE_AND_TIME` ← 이 예시

                                                    **조건부 `request` JSON 입력**
                                                    - `scheduleInputType=DATE_AND_TIME`: `availableStartTime`, `availableEndTime` 필수
                                                    - `scheduleInputType=DATE_ONLY`: 시간 필드 미전송

                                                    `coverImage`는 선택 파일 파트이며, 사진이 없으면 생략합니다.
                                                    """,
                                            value = """
                                                    {
                                                      "request": {
                                                        "name": "토요일 저녁 모임",
                                                        "description": "오랜만에 같이 저녁 먹어요.",
                                                        "maxParticipants": 6,
                                                        "planningType": "SCHEDULE_AND_PLACE",
                                                        "scheduleInputType": "DATE_AND_TIME",
                                                        "availableStartTime": "17:00",
                                                        "availableEndTime": "23:00",
                                                        "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                        "scheduleResponse": {
                                                          "availableTimeRanges": [
                                                            {"candidateDate": "2026-07-10", "startTime": "18:00", "endTime": "20:00"}
                                                          ]
                                                        },
                                                        "departure": {
                                                          "name": "회사", "address": "서울 강남구 테헤란로 123",
                                                          "latitude": 37.498095, "longitude": 127.027610,
                                                          "transportationMode": "PUBLIC_TRANSIT"
                                                        },
                                                        "deadlineMinutes": 1440
                                                      }
                                                    }
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_AND_PLACE_DATE_ONLY",
                                            description = """
                                                    **허용 `planningType`**
                                                    - `SCHEDULE_ONLY`
                                                    - `PLACE_ONLY`
                                                    - `SCHEDULE_AND_PLACE` ← 이 예시

                                                    **허용 `scheduleInputType`**
                                                    - `DATE_ONLY` ← 이 예시
                                                    - `DATE_AND_TIME`

                                                    공통 시간대는 보내지 않고 `coverImage`는 선택 사항입니다.
                                                    """,
                                            value = """
                                                    {
                                                      "request": {
                                                        "name": "주말 모임 정하기",
                                                        "description": "가능한 날짜와 장소를 정해요.",
                                                        "maxParticipants": 6,
                                                        "planningType": "SCHEDULE_AND_PLACE",
                                                        "scheduleInputType": "DATE_ONLY",
                                                        "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                        "departure": {"name": "회사", "address": "서울 강남구 테헤란로 123", "latitude": 37.498095, "longitude": 127.027610, "transportationMode": "PUBLIC_TRANSIT"},
                                                        "deadlineMinutes": 1440
                                                      }
                                                    }
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_ONLY_DATE_AND_TIME",
                                            description = """
                                                    **허용 `planningType`**
                                                    - `SCHEDULE_ONLY` ← 이 예시
                                                    - `PLACE_ONLY`
                                                    - `SCHEDULE_AND_PLACE`

                                                    **허용 `scheduleInputType`**
                                                    - `DATE_ONLY`
                                                    - `DATE_AND_TIME` ← 이 예시

                                                    장소 관련 필드는 보내지 않고 `coverImage`는 선택 사항입니다.
                                                    """,
                                            value = """
                                                    {
                                                      "request": {
                                                        "name": "저녁 일정 정하기",
                                                        "description": "가능한 날짜와 시간을 정해요.",
                                                        "maxParticipants": 4,
                                                        "planningType": "SCHEDULE_ONLY",
                                                        "scheduleInputType": "DATE_AND_TIME",
                                                        "availableStartTime": "17:00",
                                                        "availableEndTime": "23:00",
                                                        "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                        "scheduleResponse": {"availableTimeRanges": [{"candidateDate": "2026-07-10", "startTime": "18:00", "endTime": "20:00"}]},
                                                        "deadlineMinutes": 180
                                                      }
                                                    }
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_ONLY_DATE_ONLY",
                                            description = """
                                                    **허용 `planningType`**
                                                    - `SCHEDULE_ONLY` ← 이 예시
                                                    - `PLACE_ONLY`
                                                    - `SCHEDULE_AND_PLACE`

                                                    **허용 `scheduleInputType`**
                                                    - `DATE_ONLY` ← 이 예시
                                                    - `DATE_AND_TIME`

                                                    장소 추천 전략과 출발지 필드는 보내지 않습니다.
                                                    `coverImage`는 선택 파일 파트이며, 사진이 없으면 생략합니다.
                                                    """,
                                            value = """
                                                    {
                                                      "request": {
                                                        "name": "주말 일정 정하기",
                                                        "description": "가능한 날짜를 정해요.",
                                                        "maxParticipants": 4,
                                                        "planningType": "SCHEDULE_ONLY",
                                                        "scheduleInputType": "DATE_ONLY",
                                                        "scheduleCandidateDates": ["2026-07-10", "2026-07-11"],
                                                        "deadlineMinutes": 180
                                                      }
                                                    }
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "PLACE_ONLY",
                                            description = """
                                                    **허용 `planningType`**
                                                    - `SCHEDULE_ONLY`
                                                    - `PLACE_ONLY` ← 이 예시
                                                    - `SCHEDULE_AND_PLACE`

                                                    **`scheduleInputType`**
                                                    - `PLACE_ONLY`에서는 보내지 않습니다.

                                                    **출발지 표시 이름**
                                                    - `departure.name`은 선택 입력입니다. 생략하면 장소 현황 응답에서 `departure.address`를 표시합니다.

                                                    `coverImage`는 선택 파일 파트이며, 사진이 없으면 생략합니다.
                                                    """,
                                            value = """
                                                    {
                                                      "request": {
                                                        "name": "카페 장소 정하기",
                                                        "description": "만날 장소를 정해요.",
                                                        "maxParticipants": 8,
                                                        "planningType": "PLACE_ONLY",
                                                        "departure": {"address": "서울 강남구 테헤란로 123", "latitude": 37.498095, "longitude": 127.027610, "transportationMode": "PUBLIC_TRANSIT"},
                                                        "deadlineMinutes": 720
                                                      }
                                                    }
                                                    """
                                    )
                            }
                    )
                    }
            )
    )
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "모임 생성 성공. 수신한 커버 사진 처리에 실패해도 모임은 유지하며 사진 없이 사용합니다."),
            @ApiResponse(
                    responseCode = "400",
                    description = "잘못된 멀티파트 본문, 필수 request 파트 누락, 요청 검증 실패 또는 모임 참여 입력 오류",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(type = "object"), examples = {
                            @ExampleObject(name = "잘못된 멀티파트 본문", value = """
                                    {
                                      "type": "urn:moyeo:problem:malformed-request",
                                      "title": "잘못된 요청 본문",
                                      "status": 400,
                                      "detail": "요청 본문을 읽을 수 없습니다.",
                                      "instance": "/api/meetings",
                                      "code": "COMMON_MALFORMED_REQUEST"
                                    }
                                    """),
                            @ExampleObject(name = "필수 request 파트 누락", value = """
                                    {
                                      "type": "urn:moyeo:problem:missing-required-value",
                                      "title": "필수 요청값 누락",
                                      "status": 400,
                                      "detail": "필수 요청값이 누락되었습니다.",
                                      "instance": "/api/meetings",
                                      "code": "COMMON_MISSING_REQUIRED_VALUE"
                                    }
                                    """),
                            @ExampleObject(name = "요청 형식 검증 실패", value = """
                                    {
                                      "type": "urn:moyeo:problem:validation-failed",
                                      "title": "요청 검증 실패",
                                      "status": 400,
                                      "detail": "요청 값이 올바르지 않습니다.",
                                      "instance": "/api/meetings",
                                      "code": "COMMON_VALIDATION_FAILED",
                                      "errors": [
                                        {"field": "name", "reason": "must not be blank"}
                                      ]
                                    }
                                    """),
                            @ExampleObject(name = "모임 플로우와 방장 참여 입력 불일치", value = """
                                    {
                                      "type": "urn:moyeo:problem:invalid-meeting-participation-input",
                                      "title": "모임 참여 입력 오류",
                                      "status": 400,
                                      "detail": "모임 참여 입력 값이 모임 설정과 맞지 않습니다.",
                                      "instance": "/api/meetings",
                                      "code": "INVALID_MEETING_PARTICIPATION_INPUT"
                                    }
                                    """),
                            @ExampleObject(name = "지원하지 않는 출발지 지역", value = """
                                    {
                                      "type": "urn:moyeo:problem:unsupported-departure-region",
                                      "title": "지원하지 않는 출발지 지역",
                                      "status": 400,
                                      "detail": "현재 출발지는 서울특별시 또는 경기도 내에서만 설정할 수 있습니다.",
                                      "instance": "/api/meetings",
                                      "code": "UNSUPPORTED_DEPARTURE_REGION"
                                    }
                                    """)
                    })
            ),
            @ApiResponse(responseCode = "413", description = "컨트롤러 진입 전 multipart 파일 10MB 또는 전체 요청 12MB 제한 초과"),
    })
    public CreateMeetingResponse createMeetingWithCover(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @Parameter(
                    description = "필수 JSON 파트. FormData 문자열이 아닌 application/json Blob으로 전송합니다.",
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = CreateMeetingRequest.class))
            )
            @Valid @RequestPart("request") CreateMeetingRequest request,
            @Parameter(description = "선택 JPEG 또는 PNG 파일. 최대 10MB, 13MP이고 한 변은 8,000px 이하여야 합니다. 사진이 없으면 생략합니다. 수신 후 사진 가공·저장에 실패해도 모임 생성은 201로 완료합니다. 연결된 커버가 없으면 기본 이미지를 사용합니다.")
            @RequestPart(value = "coverImage", required = false) MultipartFile coverImage
    ) {
        return CreateMeetingResponse.from(coverApplicationService.createMeeting(
                member, request.toCommand(), request.scheduleCandidateDates(), request.toParticipationCommand(), coverImage
        ));
    }

    @PutMapping(value = "/{meetingId}/cover-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "모임 커버 사진 교체", description = "임시 MVP 정책상 방장만 최대 10MB, 13MP이고 한 변이 8,000px 이하인 JPEG/PNG 커버 사진을 교체할 수 있습니다. 성공 응답의 coverImageUrl은 새로 저장된 이미지의 상대 조회 경로입니다. 프론트는 기존 <img src>를 이 값에 API 서버 주소를 붙인 URL로 교체합니다.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "커버 사진 교체 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 멀티파트 본문 또는 커버 사진 누락",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(type = "object"), examples = {
                            @ExampleObject(name = "잘못된 멀티파트 본문", value = """
                                    {
                                      "type": "urn:moyeo:problem:malformed-request",
                                      "title": "잘못된 요청 본문",
                                      "status": 400,
                                      "detail": "요청 본문을 읽을 수 없습니다.",
                                      "instance": "/api/meetings/42/cover-image",
                                      "code": "COMMON_MALFORMED_REQUEST"
                                    }
                                    """),
                            @ExampleObject(name = "커버 사진 파일 누락", value = """
                                    {
                                      "type": "urn:moyeo:problem:missing-required-value",
                                      "title": "필수 요청값 누락",
                                      "status": 400,
                                      "detail": "필수 요청값이 누락되었습니다.",
                                      "instance": "/api/meetings/42/cover-image",
                                      "code": "COMMON_MISSING_REQUIRED_VALUE"
                                    }
                                    """)
                    })),
            @ApiResponse(responseCode = "413", description = "커버 파일 10MB, 원본 이미지 13MP 또는 한 변 8,000px 제한 초과"),
            @ApiResponse(responseCode = "415", description = "지원하지 않는 형식 또는 손상된 커버 파일"),
            @ApiResponse(responseCode = "403", description = "방장 권한 없음"),
            @ApiResponse(responseCode = "500", description = "서버의 커버 파일 읽기·변환 또는 저장 실패"),
            @ApiResponse(responseCode = "503", description = "커버 이미지 저장소 일시 이용 불가")
    })
    public MeetingCoverResponse replaceCoverImage(
            @PathVariable Long meetingId,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @RequestPart("coverImage") MultipartFile coverImage
    ) {
        return MeetingCoverResponse.from(coverApplicationService.replaceCoverImage(meetingId, member, coverImage));
    }

    @DeleteMapping("/{meetingId}/cover-image")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "모임 커버 사진 삭제", description = "임시 MVP 정책상 방장만 모임 커버 사진을 삭제할 수 있습니다.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "커버 사진 삭제 성공"),
            @ApiResponse(responseCode = "403", description = "방장 권한 없음"),
            @ApiResponse(responseCode = "404", description = "삭제할 커버 사진 없음")
    })
    public void deleteCoverImage(
            @PathVariable Long meetingId,
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member
    ) {
        coverApplicationService.deleteCoverImage(meetingId, member);
    }

    @GetMapping("/invitations/{inviteCode}/cover-image")
    @Operation(summary = "초대 링크 모임 커버 사진 조회", description = "초대 조회·모임 조회 응답의 coverImageUrl을 그대로 사용해 <img src>에 넣는 이미지 바이너리 API입니다. 상대 경로이므로 프론트 API 서버 주소를 앞에 붙입니다. v 쿼리는 브라우저 캐시 갱신 전용이며 변경하거나 제거하지 않습니다. 응답은 1년 immutable 캐시 정책을 사용합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "커버 사진 조회 성공"),
            @ApiResponse(responseCode = "404", description = "모임 또는 커버 사진 없음"),
            @ApiResponse(responseCode = "503", description = "커버 이미지 저장소 일시 이용 불가")
    })
    public ResponseEntity<byte[]> getCoverImage(
            @PathVariable String inviteCode,
            @Parameter(description = "브라우저 캐시를 구분하는 응답 전용 버전값", example = "15v9zq") @RequestParam(required = false) String v
    ) {
        var cover = coverApplicationService.getCoverImage(inviteCode);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(cover.contentType()))
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePublic().immutable())
                .body(cover.content());
    }

    @GetMapping("/invitations/{inviteCode}")
    @Operation(
            summary = "초대 코드로 모임 조회",
            description = """
                    초대 링크 진입 화면에서 사용할 모임 정보를 조회합니다.<br>
                    참여 가능 여부와 마감/정원 초과 안내 문구를 함께 반환합니다.
                    로그인한 사용자는 선택적으로 `Authorization: Bearer {accessToken}` 헤더를 보내면
                    이미 참여한 모임인지도 확인할 수 있습니다. 닉네임 온보딩 전 사용자도 조회할 수 있으며,
                    헤더 없이 호출하면 기존 공개 조회와 동일하게 동작합니다.
                    회원 프로필 사진은 본인 전용 조회 API에서 제공합니다.
                    진행상황 확인 버튼은 추후 VIEW-01 모임 현황 API와 연결됩니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "초대 코드 모임 조회 성공",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = MeetingInvitationResponse.class),
                            examples = @ExampleObject(
                                    name = "DATE_AND_TIME",
                                    description = "참여자가 날짜별 모임장 선택 시간대 안에서 가능한 시간을 선택하는 모임입니다.",
                                    value = """
                                            {
                                              "meetingId": 152,
                                              "name": "일정 조율",
                                              "description": "일정을 조율합니다.",
                                              "coverImageUrl": null,
                                              "maxParticipants": 6,
                                              "planningType": "SCHEDULE_ONLY",
                                              "status": "PLANNING",
                                              "scheduleMode": "VOTE",
                                              "scheduleInputType": "DATE_AND_TIME",
                                              "scheduleCandidateDates": [
                                                {
                                                  "candidateDate": "2026-08-02",
                                                  "availableTimeRanges": [
                                                    {
                                                      "startTime": "06:00:00",
                                                      "endTime": "12:00:00"
                                                    }
                                                  ]
                                                }
                                              ],
                                              "placeMode": "NONE",
                                              "placeRecommendationStrategy": null,
                                              "deadlineAt": "2026-08-03T07:42:11",
                                              "participantCount": 1,
                                              "hostNickname": "모모링",
                                              "participationStatus": {
                                                "canJoin": true,
                                                "reason": "AVAILABLE",
                                                "message": null
                                              }
                                            }
                                            """
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "초대 코드에 해당하는 모임 없음",
                    content = @Content(examples = @ExampleObject(value = """
                            {
                              "code": "MEETING_INVITATION_NOT_FOUND",
                              "status": 404
                            }
                            """))
            )
    })
    public MeetingInvitationResponse getInvitation(
            @PathVariable String inviteCode,
            @Parameter(hidden = true) @CurrentMember(required = false, onboardingRequired = false) AuthenticatedMember member
    ) {
        return MeetingInvitationResponse.from(meetingService.getInvitation(inviteCode, member));
    }

    @GetMapping("/invitations/{inviteCode}/view")
    @Operation(
            summary = "모임 현황 조회",
            description = """
                    확정 전 모임 상세 화면에서 표시할 기본 현황을 조회합니다.<br>
                    로그인 없이 열람할 수 있으며, 참여 인원과 마감까지 남은 시간, 참여자 목록을 반환합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "모임 현황 조회 성공"),
            @ApiResponse(
                    responseCode = "404",
                    description = "초대 코드에 해당하는 모임 없음",
                    content = @Content(examples = @ExampleObject(value = """
                            {
                              "code": "MEETING_INVITATION_NOT_FOUND",
                              "status": 404
                            }
                            """))
            )
    })
    public MeetingViewResponse getMeetingView(@PathVariable String inviteCode) {
        return MeetingViewResponse.from(meetingService.getMeetingView(inviteCode));
    }

    @DeleteMapping("/invitations/{inviteCode}/guests/{nickname}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            summary = "게스트 모임 나가기",
            description = """
                    게스트 닉네임으로 해당 모임의 GUEST 참여를 취소합니다. 비밀번호나 Access JWT는 다시 입력하지 않습니다.<br>
                    현재 MVP 임시 정책으로, 초대 코드를 아는 사람은 해당 모임의 게스트 닉네임을 지정해 나가기 요청을 할 수 있습니다.
                    참여자 행과 일정 응답·출발지 정보는 hard delete되며, 최대 참여 인원도 함께 하나 감소합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "게스트 모임 나가기 성공"),
            @ApiResponse(responseCode = "404", description = "초대 코드 또는 게스트 참여 정보 없음", content = @Content(mediaType = "application/problem+json", examples = {
                    @ExampleObject(name = "MEETING_INVITATION_NOT_FOUND", value = """
                            { "code": "MEETING_INVITATION_NOT_FOUND", "status": 404 }
                            """),
                    @ExampleObject(name = "MEETING_PARTICIPANT_NOT_FOUND", value = """
                            { "code": "MEETING_PARTICIPANT_NOT_FOUND", "status": 404 }
                            """)
            }))
    })
    public void leaveGuest(
            @PathVariable String inviteCode,
            @PathVariable String nickname
    ) {
        meetingService.leaveGuest(inviteCode, nickname);
    }

    @GetMapping("/invitations/{inviteCode}/view/schedules")
    @Operation(
            summary = "일정 조율 현황 조회",
            description = """
                    확정 전 모임 상세 화면의 일정 조율 현황을 조회합니다.<br>
                    저장된 참여자 가능 시간 슬롯을 집계해 1명 이상 참여 가능한 후보를 가능 인원순으로 최대 5개 반환합니다.
                    sort는 LONGEST_MEETING 또는 EARLIEST_DATE를 사용할 수 있으며, 생략하면 EARLIEST_DATE로 정렬합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "일정 조율 현황 조회 성공"),
            @ApiResponse(
                    responseCode = "400",
                    description = "지원하지 않는 정렬 방식",
                    content = @Content(examples = @ExampleObject(value = """
                            {
                              "code": "COMMON_INVALID_REQUEST",
                              "status": 400
                            }
                            """))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "초대 코드에 해당하는 모임 없음",
                    content = @Content(examples = @ExampleObject(value = """
                            {
                              "code": "MEETING_INVITATION_NOT_FOUND",
                              "status": 404
                            }
                            """))
            )
    })
    public ScheduleViewResponse getScheduleView(
            @PathVariable String inviteCode,
            @RequestParam(defaultValue = "EARLIEST_DATE") String sort
    ) {
        return ScheduleViewResponse.from(meetingService.getScheduleView(inviteCode, sort));
    }

    @GetMapping("/invitations/{inviteCode}/view/places")
    @Operation(
            summary = "장소 조율 현황 조회",
            description = """
                    확정 전 모임 상세 화면의 장소 조율 현황을 조회합니다.<br>
                    정원 미달 시 참여자 출발지 좌표와 상권 카탈로그를 이용한 직선거리 기반 미리보기를 반환합니다.<br>
                    정원이 찬 뒤 최초 조회에서는 카카오 실제 이동시간으로 추천을 계산해 저장하며, 이후 조회는 저장된 평균·최대 이동시간 추천을 반환합니다.<br>
                    출발지·이동수단 수정이나 참여 취소·탈퇴로 저장된 추천이 삭제되면, 다음 조회에서 현재 계산 조건에 따라 추천을 다시 계산합니다.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "장소 조율 현황 조회 성공"),
            @ApiResponse(responseCode = "503", description = "정원 충족 후 최초 실제 이동시간 계산 중 카카오 경로 조회 실패"),
            @ApiResponse(
                    responseCode = "404",
                    description = "초대 코드에 해당하는 모임 없음",
                    content = @Content(examples = @ExampleObject(value = """
                            {
                              "code": "MEETING_INVITATION_NOT_FOUND",
                              "status": 404
                            }
                            """))
            )
    })
    public PlaceViewResponse getPlaceView(@PathVariable String inviteCode) {
        return PlaceViewResponse.from(meetingService.getPlaceView(inviteCode));
    }

    @PostMapping("/invitations/{inviteCode}/guests/entry")
    @Operation(
            summary = "게스트 참여 진입 분기",
            description = """
                    게스트 참여 요청 전에 호출하는 공개 분기 API입니다. Bearer Access Token은 사용하지 않습니다.

                    - `NEW_GUEST`: 해당 모임에서 게스트 닉네임이 미사용입니다. 신규 게스트 참여 입력 플로우로 이동합니다.
                    - `EXISTING_GUEST`: 해당 닉네임의 게스트가 있고 비밀번호가 일치합니다. 모임 현황 플로우로 이동합니다.
                    - 이미 사용 중인 닉네임의 비밀번호가 일치하지 않으면 `DUPLICATE_MEETING_PARTICIPANT_NICKNAME`을 반환합니다. 비밀번호 불일치 여부는 별도 오류로 노출하지 않습니다.
                    """,
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = @ExampleObject(
                            name = "GUEST_ENTRY",
                            description = "모임 안에서 사용할 게스트 닉네임과 숫자 4자리 비밀번호를 입력합니다.",
                            value = """
                                    {
                                      "nickname": "민지",
                                      "password": "1234"
                                    }
                                    """
                    ))
            )
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "게스트 참여 진입 분기 성공", content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    examples = {
                            @ExampleObject(
                                    name = "NEW_GUEST",
                                    description = "신규 게스트 참여 입력 플로우로 이동합니다.",
                                    value = """
                                            { "entryType": "NEW_GUEST" }
                                            """
                            ),
                            @ExampleObject(
                                    name = "EXISTING_GUEST",
                                    description = "기존 게스트로 확인되었습니다. 모임 현황 플로우로 이동합니다.",
                                    value = """
                                            { "entryType": "EXISTING_GUEST" }
                                            """
                            )
                    }
            )),
            @ApiResponse(responseCode = "400", description = "유효하지 않은 닉네임 또는 비밀번호"),
            @ApiResponse(responseCode = "404", description = "초대 코드에 해당하는 모임 없음"),
            @ApiResponse(responseCode = "409", description = "이미 사용 중인 게스트 닉네임", content = @Content(mediaType = "application/problem+json", examples = @ExampleObject(value = """
                    { "code": "DUPLICATE_MEETING_PARTICIPANT_NICKNAME", "status": 409 }
                    """)))
    })
    public GuestEntryResponse checkGuestEntry(
            @PathVariable String inviteCode,
            @Valid @RequestBody GuestEntryRequest request
    ) {
        return GuestEntryResponse.from(meetingService.checkGuestEntry(inviteCode, request.nickname(), request.password()));
    }

    @PostMapping("/invitations/{inviteCode}/guests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "게스트 모임 참여",
            description = """
                    **출발지 이름 공통 안내**
                    장소 조율이 포함된 `SCHEDULE_AND_PLACE` 또는 `PLACE_ONLY` 모임에서는 `departure`를 입력합니다.

                    모임 생성 응답의 inviteCode를 경로 변수에 넣어, 해당 모임에 게스트 참여자를 생성합니다.<br>
                    닉네임, 비밀번호와 모임 유형에 맞는 일정 또는 출발지 정보를 한 번에 저장합니다.
                    일정 조율 모임은 scheduleInputType에 맞춰 scheduleResponse.availableDates 또는 scheduleResponse.availableTimeRanges를 입력하고,
                    장소 조율 모임은 departure를 필수로 입력해야 합니다.
                    게스트 참여에는 Bearer Access Token을 사용하지 않습니다.
                    게스트 재입장/수정 인증은 정책 확정 후 함께 보완할 예정입니다.
                    """,
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(
                            mediaType = "application/json",
                            examples = {
                                    @ExampleObject(
                                            name = "SCHEDULE_AND_PLACE_DATE_AND_TIME",
                                            description = "모임 생성의 SCHEDULE_AND_PLACE_DATE_AND_TIME 예시와 연결됩니다. 초대 조회로 받은 모임장 선택 시간대 안에서만 가능한 날짜·시간대를 선택합니다.",
                                            value = """
                                            {
                                              "nickname": "민지친구",
                                              "password": "1234",
                                              "scheduleResponse": {
                                                "availableTimeRanges": [
                                                {
                                                  "candidateDate": "2026-07-10",
                                                  "startTime": "18:00",
                                                  "endTime": "20:00"
                                                }
                                                ]
                                              },
                                              "departure": {
                                                "name": "회사",
                                                "address": "서울 강남구 테헤란로 123",
                                                "latitude": 37.498095,
                                                "longitude": 127.027610,
                                                "transportationMode": "PUBLIC_TRANSIT"
                                              }
                                            }
                                            """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_AND_PLACE_DATE_ONLY",
                                            description = "날짜와 장소를 함께 정하는 모임입니다. 방장이 만든 후보 날짜 중 가능한 날짜와 출발지를 입력합니다.",
                                            value = """
                                            {
                                              "nickname": "민지친구",
                                              "password": "1234",
                                              "scheduleResponse": {
                                                "availableDates": ["2026-07-10", "2026-07-11"]
                                              },
                                              "departure": {
                                                "name": "집",
                                                "address": "서울 마포구 월드컵북로 1",
                                                "latitude": 37.566500,
                                                "longitude": 126.978000,
                                                "transportationMode": "CAR"
                                              }
                                            }
                                            """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_ONLY_DATE_ONLY",
                                            description = "날짜만 정하는 일정 모임입니다. 방장이 만든 후보 날짜 중 가능한 날짜만 입력합니다.",
                                            value = """
                                            {
                                              "nickname": "민지친구",
                                              "password": "1234",
                                              "scheduleResponse": {
                                                "availableDates": ["2026-07-10", "2026-07-11"]
                                              }
                                            }
                                            """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_ONLY_DATE_AND_TIME",
                                            description = "일정과 시간을 정하는 일정 모임입니다. 방장이 만든 후보 날짜 안에서 가능한 시간대를 입력합니다.",
                                            value = """
                                            {
                                              "nickname": "민지친구",
                                              "password": "1234",
                                              "scheduleResponse": {
                                                "availableTimeRanges": [
                                                  {"candidateDate": "2026-07-10", "startTime": "18:00", "endTime": "20:00"}
                                                ]
                                              }
                                            }
                                            """
                                    ),
                                    @ExampleObject(
                                            name = "PLACE_ONLY",
                                            description = "모임 생성의 PLACE_ONLY 예시와 연결됩니다. 출발지만 입력하고 scheduleResponse는 포함하지 않습니다. departure.name은 선택 입력이며 생략하면 출발지 주소가 표시됩니다.",
                                            value = """
                                            {
                                              "nickname": "민지친구",
                                              "password": "1234",
                                              "departure": {
                                                "address": "서울 강남구 테헤란로 123",
                                                "latitude": 37.498095,
                                                "longitude": 127.027610,
                                                "transportationMode": "PUBLIC_TRANSIT"
                                              }
                                            }
                                            """
                                    )
                            }
                    )
            )
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "게스트 참여 성공"),
            @ApiResponse(
                    responseCode = "400",
                    description = "요청 형식 검증 실패 또는 모임 설정과 참여 입력의 불일치",
                    content = @Content(examples = {
                            @ExampleObject(
                                    name = "요청 형식 검증 실패",
                                    value = """
                                            {
                                              "code": "COMMON_VALIDATION_FAILED",
                                              "status": 400
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "모임 설정과 참여 입력 불일치",
                                    value = """
                                            {
                                              "code": "INVALID_MEETING_PARTICIPATION_INPUT",
                                              "status": 400
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "지원하지 않는 출발지 지역",
                                    value = """
                                            {
                                              "code": "UNSUPPORTED_DEPARTURE_REGION",
                                              "status": 400
                                            }
                                            """
                            )
                    })
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "초대 코드에 해당하는 모임 없음",
                    content = @Content(examples = @ExampleObject(value = """
                            {
                              "code": "MEETING_INVITATION_NOT_FOUND",
                              "status": 404
                            }
                            """))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "닉네임 중복, 모임 인원 초과 또는 참여 마감",
                    content = @Content(examples = {
                            @ExampleObject(
                                    name = "모임 참여 마감",
                                    value = """
                                            {
                                              "code": "MEETING_PARTICIPATION_CLOSED",
                                              "status": 409
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "모임 인원 초과",
                                    value = """
                                            {
                                              "code": "MEETING_PARTICIPANT_LIMIT_EXCEEDED",
                                              "status": 409
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "모임 안 닉네임 중복",
                                    value = """
                                            {
                                              "code": "DUPLICATE_MEETING_PARTICIPANT_NICKNAME",
                                              "status": 409
                                            }
                                            """
                            )
                    })
            )
    })
    public ParticipantJoinResponse joinGuest(
            @Parameter(
                    description = "모임 생성 응답의 inviteCode 값입니다.",
                    example = "ABCD234567"
            )
            @PathVariable String inviteCode,
            @Valid @RequestBody GuestJoinRequest request
    ) {
        return ParticipantJoinResponse.from(
                meetingService.joinGuest(inviteCode, request.nickname(), request.password(), request.toParticipationCommand())
        );
    }

    @PostMapping("/invitations/{inviteCode}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "로그인 회원 모임 참여",
            description = """
                    **출발지 이름 공통 안내**
                    장소 조율이 포함된 `SCHEDULE_AND_PLACE` 또는 `PLACE_ONLY` 모임에서는 `departure`를 입력합니다.

                    모임 생성 응답의 inviteCode를 경로 변수에 넣어 현재 로그인한 서비스 사용자를 모임 참여자로 생성합니다.<br>
                    회원 기본 닉네임과 다른 모임 안 표시 닉네임을 입력할 수 있습니다.
                    일정 조율 모임은 scheduleInputType에 맞춰 scheduleResponse.availableDates 또는 scheduleResponse.availableTimeRanges를 입력하고,
                    장소 조율 모임은 departure를 함께 입력해야 합니다.
                    로그인 회원은 Bearer Access Token으로 식별하므로 참여 비밀번호를 입력하지 않습니다.
                    생성에 사용한 방장 토큰이 아니라 참여할 다른 회원의 Access Token을 사용해야 합니다.
                    """,
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(
                            mediaType = "application/json",
                            examples = {
                                    @ExampleObject(
                                            name = "SCHEDULE_AND_PLACE_DATE_AND_TIME",
                                            description = "모임 생성의 SCHEDULE_AND_PLACE_DATE_AND_TIME 예시와 연결됩니다. 생성에 사용한 방장 토큰이 아닌 참여 회원의 Bearer Access Token을 설정하고, 초대 조회로 받은 모임장 선택 시간대 안에서만 가능한 날짜·시간대를 선택합니다.",
                                            value = """
                                            {
                                              "nickname": "민지일",
                                              "scheduleResponse": {
                                                "availableTimeRanges": [
                                                {
                                                  "candidateDate": "2026-07-10",
                                                  "startTime": "18:00",
                                                  "endTime": "20:00"
                                                }
                                                ]
                                              },
                                              "departure": {
                                                "name": "집",
                                                "address": "서울 마포구 월드컵북로 1",
                                                "latitude": 37.566500,
                                                "longitude": 126.978000,
                                                "transportationMode": "CAR"
                                              }
                                            }
                                            """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_AND_PLACE_DATE_ONLY",
                                            description = "날짜와 장소를 함께 정하는 모임입니다. 방장이 만든 후보 날짜 중 가능한 날짜와 출발지를 입력합니다.",
                                            value = """
                                            {
                                              "nickname": "민지이",
                                              "scheduleResponse": {
                                                  "availableDates": ["2026-07-10", "2026-07-11"]
                                              },
                                              "departure": {
                                                "name": "학교",
                                                "address": "서울 성동구 왕십리로 222",
                                                "latitude": 37.561000,
                                                "longitude": 127.036500,
                                                "transportationMode": "PUBLIC_TRANSIT"
                                              }
                                            }
                                            """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_ONLY_DATE_ONLY",
                                            description = "날짜만 정하는 일정 모임입니다. 방장이 만든 후보 날짜 중 가능한 날짜만 입력합니다.",
                                            value = """
                                            {
                                              "nickname": "민지",
                                              "scheduleResponse": {
                                                "availableDates": ["2026-07-10", "2026-07-11"]
                                              }
                                            }
                                            """
                                    ),
                                    @ExampleObject(
                                            name = "SCHEDULE_ONLY_DATE_AND_TIME",
                                            description = "일정과 시간을 정하는 일정 모임입니다. 방장이 만든 후보 날짜 안에서 가능한 시간대를 입력합니다.",
                                            value = """
                                            {
                                              "nickname": "민지시간",
                                              "scheduleResponse": {
                                                "availableTimeRanges": [
                                                  {"candidateDate": "2026-07-10", "startTime": "18:00", "endTime": "20:00"}
                                                ]
                                              }
                                            }
                                            """
                                    ),
                                    @ExampleObject(
                                            name = "PLACE_ONLY",
                                            description = "모임 생성의 PLACE_ONLY 예시와 연결됩니다. 출발지만 입력하고 scheduleResponse는 포함하지 않습니다. departure.name은 선택 입력이며 생략하면 출발지 주소가 표시됩니다.",
                                            value = """
                                            {
                                              "nickname": "민지",
                                              "departure": {
                                                "address": "서울 마포구 월드컵북로 1",
                                                "latitude": 37.566500,
                                                "longitude": 126.978000,
                                                "transportationMode": "CAR"
                                              }
                                            }
                                            """
                                    )
                            }
                    )
            )
    )
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "로그인 회원 모임 참여 성공"),
            @ApiResponse(
                    responseCode = "400",
                    description = "요청 형식 검증 실패 또는 모임 설정과 참여 입력의 불일치",
                    content = @Content(examples = {
                            @ExampleObject(
                                    name = "요청 형식 검증 실패",
                                    value = """
                                            {
                                              "code": "COMMON_VALIDATION_FAILED",
                                              "status": 400
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "모임 설정과 참여 입력 불일치",
                                    value = """
                                            {
                                              "code": "INVALID_MEETING_PARTICIPATION_INPUT",
                                              "status": 400
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "지원하지 않는 출발지 지역",
                                    value = """
                                            {
                                              "code": "UNSUPPORTED_DEPARTURE_REGION",
                                              "status": 400
                                            }
                                            """
                            )
                    })
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Access Token 없음, 만료 또는 유효하지 않음",
                    content = @Content(examples = @ExampleObject(value = """
                            {
                              "code": "AUTHENTICATION_REQUIRED",
                              "status": 401
                            }
                            """))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "초대 코드에 해당하는 모임 없음",
                    content = @Content(examples = @ExampleObject(value = """
                            {
                              "code": "MEETING_INVITATION_NOT_FOUND",
                              "status": 404
                            }
                            """))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "회원 중복 참여, 모임 인원 초과 또는 참여 마감",
                    content = @Content(examples = {
                            @ExampleObject(
                                    name = "이미 참여한 회원",
                                    value = """
                                            {
                                              "code": "DUPLICATE_MEETING_PARTICIPANT_MEMBER",
                                              "status": 409
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "모임 인원 초과",
                                    value = """
                                            {
                                              "code": "MEETING_PARTICIPANT_LIMIT_EXCEEDED",
                                              "status": 409
                                            }
                                            """
                            ),
                            @ExampleObject(
                                    name = "모임 참여 마감",
                                    value = """
                                            {
                                              "code": "MEETING_PARTICIPATION_CLOSED",
                                              "status": 409
                                            }
                                            """
                            )
                    })
            )
    })
    public ParticipantJoinResponse joinMember(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @Parameter(
                    description = "모임 생성 응답의 inviteCode 값입니다.",
                    example = "ABCD234567"
            )
            @PathVariable String inviteCode,
            @Valid @RequestBody MemberJoinRequest request
    ) {
        return ParticipantJoinResponse.from(
                meetingService.joinMember(
                        inviteCode,
                        member,
                        request.nickname(),
                        request.toParticipationCommand()
                )
        );
    }

    @PostMapping("/{meetingId}/schedule-confirmation")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "일정 확정", description = "방장만 실행할 수 있습니다. 일정과 장소가 모두 확정되면 모임이 최종 확정됩니다.")
    public MeetingConfirmationResponse confirmSchedule(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @PathVariable Long meetingId,
            @Valid @RequestBody ConfirmScheduleRequest request
    ) {
        return MeetingConfirmationResponse.from(meetingService.confirmSchedule(meetingId, member, request.toCommand()));
    }

    @PostMapping("/{meetingId}/place-confirmation")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "장소 확정", description = "방장만 실행할 수 있습니다. 일정과 장소가 모두 확정되면 모임이 최종 확정됩니다.")
    public MeetingConfirmationResponse confirmPlace(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @PathVariable Long meetingId,
            @Valid @RequestBody ConfirmPlaceRequest request
    ) {
        return MeetingConfirmationResponse.from(meetingService.confirmPlace(meetingId, member, request.toCommand()));
    }
}
