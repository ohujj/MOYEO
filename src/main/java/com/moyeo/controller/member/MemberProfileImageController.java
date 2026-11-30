package com.moyeo.controller.member;

import com.moyeo.global.error.CommonErrorCode;
import com.moyeo.global.error.MoyeoException;
import com.moyeo.global.security.CurrentMember;
import com.moyeo.service.member.AuthenticatedMember;
import com.moyeo.service.member.MemberProfileImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Encoding;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.SchemaProperty;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import java.util.List;

@RestController
@RequestMapping("/api/users/me/profile-image")
@Tag(name = "Member")
@SecurityRequirement(name = "bearerAuth")
public class MemberProfileImageController {

    private static final String PHOTO_CACHE_CONTROL = "private, no-store";

    private static final String MALFORMED_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:malformed-request",
              "title": "잘못된 요청 본문",
              "status": 400,
              "detail": "요청 본문을 읽을 수 없습니다.",
              "instance": "/api/users/me/profile-image",
              "code": "COMMON_MALFORMED_REQUEST"
            }
            """;

    private static final String MISSING_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:missing-required-value",
              "title": "필수 요청값 누락",
              "status": 400,
              "detail": "필수 요청값이 누락되었습니다.",
              "instance": "/api/users/me/profile-image",
              "code": "COMMON_MISSING_REQUIRED_VALUE"
            }
            """;

    private static final String VALIDATION_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:validation-failed",
              "title": "요청 검증 실패",
              "status": 400,
              "detail": "요청 값이 올바르지 않습니다.",
              "instance": "/api/users/me/profile-image",
              "code": "COMMON_VALIDATION_FAILED"
            }
            """;

    private static final String AUTHENTICATION_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:authentication-required",
              "title": "Authentication required",
              "status": 401,
              "detail": "Authentication is required.",
              "instance": "/api/users/me/profile-image",
              "code": "AUTHENTICATION_REQUIRED"
            }
            """;

    private static final String ONBOARDING_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:onboarding-required",
              "title": "Onboarding required",
              "status": 403,
              "detail": "Nickname onboarding must be completed first.",
              "instance": "/api/users/me/profile-image",
              "code": "ONBOARDING_REQUIRED"
            }
            """;

    private static final String NOT_FOUND_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:member-profile-image-not-found",
              "title": "등록된 프로필 사진이 없습니다.",
              "status": 404,
              "detail": "등록된 프로필 사진이 없습니다.",
              "instance": "/api/users/me/profile-image",
              "code": "MEMBER_PROFILE_IMAGE_NOT_FOUND"
            }
            """;

    private static final String SIZE_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:payload-too-large",
              "title": "요청 크기 초과",
              "status": 413,
              "detail": "요청 데이터의 크기가 허용 범위를 초과했습니다.",
              "instance": "/api/users/me/profile-image",
              "code": "COMMON_PAYLOAD_TOO_LARGE"
            }
            """;

    private static final String MEDIA_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:unsupported-media-type",
              "title": "지원하지 않는 미디어 타입",
              "status": 415,
              "detail": "해당 Content-Type은 지원하지 않습니다.",
              "instance": "/api/users/me/profile-image",
              "code": "COMMON_UNSUPPORTED_MEDIA_TYPE"
            }
            """;

    private static final String INTERNAL_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:internal-server-error",
              "title": "서버 오류",
              "status": 500,
              "detail": "서버 내부 오류가 발생했습니다.",
              "instance": "/api/users/me/profile-image",
              "code": "COMMON_INTERNAL_SERVER_ERROR"
            }
            """;

    private static final String UNAVAILABLE_EXAMPLE = """
            {
              "type": "urn:moyeo:problem:member-profile-image-unavailable",
              "title": "프로필 사진 저장소를 일시적으로 이용할 수 없습니다.",
              "status": 503,
              "detail": "프로필 사진 저장소를 일시적으로 이용할 수 없습니다.",
              "instance": "/api/users/me/profile-image",
              "code": "MEMBER_PROFILE_IMAGE_UNAVAILABLE"
            }
            """;

    private final MemberProfileImageService profileImages;

    public MemberProfileImageController(MemberProfileImageService profileImages) {
        this.profileImages = profileImages;
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "내 프로필 사진 등록·교체", description = "JPEG 또는 PNG 파일 한 장을 등록하거나 교체합니다. "
            + "image 파일 파트의 Content-Type은 image/jpeg 또는 image/png를 사용합니다. "
            + "최대 10MiB, 한 변 8,000픽셀, 전체 1,300만 픽셀까지 허용합니다. 저장 후 같은 경로를 GET으로 다시 조회할 수 있습니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                            encoding = @Encoding(name = "image", contentType = "image/jpeg, image/png"),
                            schema = @Schema(type = "object", requiredProperties = "image"),
                            schemaProperties = @SchemaProperty(name = "image", schema = @Schema(type = "string", format = "binary")))))
    @ApiResponse(responseCode = "204", description = "사진 반영 완료. 응답 본문은 없습니다.")
    @ApiResponse(responseCode = "400", description = "잘못된 멀티파트 본문, 사진 파일 누락, 빈 파일 또는 파트 수 한도 이내의 여러 파일 첨부",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = {
                            @ExampleObject(name = "잘못된 멀티파트 본문", value = MALFORMED_EXAMPLE),
                            @ExampleObject(name = "사진 파일 누락 또는 잘못된 필드명", value = MISSING_EXAMPLE),
                            @ExampleObject(name = "빈 파일 또는 여러 파일", value = VALIDATION_EXAMPLE)
                    }))
    @ApiResponse(responseCode = "401", description = "토큰 누락, 만료 또는 인증 실패",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "인증 필요", value = AUTHENTICATION_EXAMPLE)))
    @ApiResponse(responseCode = "403", description = "최초 닉네임 등록 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "닉네임 등록 필요", value = ONBOARDING_EXAMPLE)))
    @ApiResponse(responseCode = "413", description = "사진 10MiB, 멀티파트 요청 전체 12MiB, 멀티파트 파트 수 또는 이미지 해상도 제한 초과",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "파일 크기 또는 해상도 초과", value = SIZE_EXAMPLE)))
    @ApiResponse(responseCode = "415", description = "멀티파트가 아닌 요청, 미지원 파일 형식 또는 손상된 이미지",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "미지원 형식 또는 손상된 이미지", value = MEDIA_EXAMPLE)))
    @ApiResponse(responseCode = "500", description = "서버의 멀티파트 읽기, 이미지 변환 또는 사진 참조 저장 실패. 반영 여부가 불명확하면 GET으로 다시 조회합니다.",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "서버 내부 오류", value = INTERNAL_EXAMPLE)))
    @ApiResponse(responseCode = "503", description = "사진 저장소 일시 이용 불가",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "사진 저장소 일시 오류", value = UNAVAILABLE_EXAMPLE)))
    public ResponseEntity<Void> save(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member,
            @Parameter(hidden = true) MultipartHttpServletRequest request
    ) {
        List<MultipartFile> images = request.getFiles("image");
        if (images.isEmpty()) {
            throw new MoyeoException(CommonErrorCode.MISSING_REQUIRED_VALUE);
        }
        int fileCount = request.getMultiFileMap().values().stream().mapToInt(List::size).sum();
        if (fileCount != 1 || images.getFirst().isEmpty()) {
            throw new MoyeoException(CommonErrorCode.VALIDATION_FAILED);
        }
        profileImages.save(member.userId(), images.getFirst());
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @Operation(summary = "내 프로필 사진 조회", description = "인증된 회원 본인의 사진을 JPEG로 반환합니다.")
    @ApiResponse(responseCode = "200", description = "프로필 사진 조회 성공",
            headers = @Header(name = HttpHeaders.CACHE_CONTROL, description = "개인 응답의 캐시 저장을 방지합니다.",
                    schema = @Schema(type = "string", example = PHOTO_CACHE_CONTROL)),
            content = @Content(mediaType = MediaType.IMAGE_JPEG_VALUE,
                    schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "401", description = "토큰 누락, 만료 또는 인증 실패",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "인증 필요", value = AUTHENTICATION_EXAMPLE)))
    @ApiResponse(responseCode = "403", description = "최초 닉네임 등록 필요",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "닉네임 등록 필요", value = ONBOARDING_EXAMPLE)))
    @ApiResponse(responseCode = "404", description = "등록된 사진 없음. 기본 이미지를 표시할 수 있습니다.",
            headers = @Header(name = HttpHeaders.CACHE_CONTROL, description = "개인 응답의 캐시 저장을 방지합니다.",
                    schema = @Schema(type = "string", example = PHOTO_CACHE_CONTROL)),
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "사진 미등록", value = NOT_FOUND_EXAMPLE)))
    @ApiResponse(responseCode = "500", description = "사진 참조 조회 중 서버 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "서버 내부 오류", value = INTERNAL_EXAMPLE)))
    @ApiResponse(responseCode = "503", description = "사진 저장소 일시 이용 불가 또는 등록된 사진 파일을 읽을 수 없음",
            headers = @Header(name = HttpHeaders.CACHE_CONTROL, description = "개인 응답의 캐시 저장을 방지합니다.",
                    schema = @Schema(type = "string", example = PHOTO_CACHE_CONTROL)),
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(type = "object"),
                    examples = @ExampleObject(name = "사진 저장소 일시 오류", value = UNAVAILABLE_EXAMPLE)))
    public ResponseEntity<byte[]> get(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member, HttpServletResponse response
    ) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, PHOTO_CACHE_CONTROL);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(profileImages.get(member.userId()));
    }
}
