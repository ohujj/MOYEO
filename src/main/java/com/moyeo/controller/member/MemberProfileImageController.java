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
    private final MemberProfileImageService profileImages;

    public MemberProfileImageController(MemberProfileImageService profileImages) {
        this.profileImages = profileImages;
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "내 프로필 사진 등록·교체", description = "JPEG 또는 PNG 파일 한 장을 등록하거나 교체합니다. "
            + "최대 10MiB, 한 변 8,000픽셀, 전체 1,300만 픽셀까지 허용합니다. 저장 후 같은 경로를 GET으로 다시 조회할 수 있습니다.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                            schema = @Schema(type = "object", requiredProperties = "image"),
                            schemaProperties = @SchemaProperty(name = "image", schema = @Schema(type = "string", format = "binary")))))
    @ApiResponse(responseCode = "204", description = "사진 반영 완료. 응답 본문은 없습니다.")
    @ApiResponse(responseCode = "400", description = "잘못된 멀티파트 본문, 사진 파일 누락, 빈 파일 또는 여러 파일 첨부",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, examples = @ExampleObject(
                    name = "잘못된 멀티파트 본문", value = "{\"code\":\"COMMON_MALFORMED_REQUEST\",\"status\":400}")))
    @ApiResponse(responseCode = "401", description = "인증 필요")
    @ApiResponse(responseCode = "403", description = "최초 닉네임 등록 필요", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, examples = @ExampleObject(value = "{\"code\":\"ONBOARDING_REQUIRED\",\"status\":403}")))
    @ApiResponse(responseCode = "413", description = "파일 크기 또는 이미지 해상도 제한 초과")
    @ApiResponse(responseCode = "415", description = "지원하지 않는 형식 또는 손상된 이미지")
    @ApiResponse(responseCode = "500", description = "서버의 파일 읽기·변환 또는 사진 참조 저장 실패. 반영 여부가 불명확하면 사진을 다시 조회합니다.")
    @ApiResponse(responseCode = "503", description = "사진 저장소 일시 이용 불가")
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
    @ApiResponse(responseCode = "401", description = "인증 필요")
    @ApiResponse(responseCode = "403", description = "최초 닉네임 등록 필요", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, examples = @ExampleObject(value = "{\"code\":\"ONBOARDING_REQUIRED\",\"status\":403}")))
    @ApiResponse(responseCode = "404", description = "등록된 사진 없음",
            headers = @Header(name = HttpHeaders.CACHE_CONTROL, description = "사진 미등록 응답의 캐시 저장을 방지합니다.",
                    schema = @Schema(type = "string", example = PHOTO_CACHE_CONTROL)),
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(value = "{\"code\":\"MEMBER_PROFILE_IMAGE_NOT_FOUND\",\"status\":404}")))
    @ApiResponse(responseCode = "503", description = "사진 저장소 일시 이용 불가",
            headers = @Header(name = HttpHeaders.CACHE_CONTROL, description = "일시 오류 응답의 캐시 저장을 방지합니다.",
                    schema = @Schema(type = "string", example = PHOTO_CACHE_CONTROL)),
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    examples = @ExampleObject(value = "{\"code\":\"MEMBER_PROFILE_IMAGE_UNAVAILABLE\",\"status\":503}")))
    public ResponseEntity<byte[]> get(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember member, HttpServletResponse response
    ) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, PHOTO_CACHE_CONTROL);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(profileImages.get(member.userId()));
    }
}
