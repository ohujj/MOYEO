package com.moyeo.global.error;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.Part;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.servlet.multipart.max-file-size=1KB", "spring.servlet.multipart.max-request-size=2KB"
})
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(GlobalExceptionHandlerTest.ErrorTestController.class)
class GlobalExceptionHandlerTest {

    private static final String PROBLEM_JSON = "application/problem+json";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private MultipartResolver multipartResolver;

    @Autowired
    private GlobalExceptionHandler exceptionHandler;

    @Test
    void returnsAllValidationErrorsWithoutRejectedValues() throws Exception {
        mockMvc.perform(post("/test/errors/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "",
                                  "capacity": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:moyeo:problem:validation-failed"))
                .andExpect(jsonPath("$.title").value("요청 검증 실패"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("요청 값이 올바르지 않습니다."))
                .andExpect(jsonPath("$.instance").value("/test/errors/validation"))
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0].field").value("capacity"))
                .andExpect(jsonPath("$.errors[0].reason").value("인원은 1명 이상이어야 합니다."))
                .andExpect(jsonPath("$.errors[1].field").value("name"))
                .andExpect(jsonPath("$.errors[1].reason").value("이름은 필수입니다."))
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
    }

    @Test
    void handlesMethodParameterValidation() throws Exception {
        mockMvc.perform(get("/test/errors/parameter-validation").param("count", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("COMMON_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].reason").value("개수는 1 이상이어야 합니다."));
    }

    @Test
    void handlesMalformedJson() throws Exception {
        mockMvc.perform(post("/test/errors/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("COMMON_MALFORMED_REQUEST"));
    }

    @Test
    void rejectsMultipartWithoutABoundary() {
        assertMultipartProblem(multipartPut("multipart/form-data", "missing boundary"),
                HttpStatus.BAD_REQUEST, "COMMON_MALFORMED_REQUEST");
    }

    @Test
    void rejectsMultipartWithoutAClosingBoundary() {
        assertMultipartProblem(multipartPut("multipart/form-data; boundary=test", filePart("incomplete")),
                HttpStatus.BAD_REQUEST, "COMMON_MALFORMED_REQUEST");
    }

    @Test
    void rejectsNestedMultipartWithoutABoundary() {
        String body = "--test\r\nContent-Disposition: form-data; name=\"image\"\r\n"
                + "Content-Type: multipart/mixed\r\n\r\nunused\r\n--test--\r\n";
        assertMultipartProblem(multipartPut("multipart/form-data; boundary=test", body),
                HttpStatus.BAD_REQUEST, "COMMON_MALFORMED_REQUEST");
    }

    @Test
    void rejectsNestedBoundaryFailureEvenWhenTheParserExceptionHasNoStackTrace() {
        var request = new MockHttpServletRequest("PUT", "/api/users/me/profile-image") {
            @Override
            public Collection<Part> getParts() {
                throw stacklessNullPointer();
            }
        };
        var failure = assertThrows(MultipartException.class, () -> multipartResolver.resolveMultipart(request));
        var response = exceptionHandler.handleMultipartException(failure, new ServletWebRequest(request));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isInstanceOfSatisfying(ProblemDetail.class,
                problem -> assertThat(problem.getProperties()).containsEntry("code", "COMMON_MALFORMED_REQUEST"));
    }

    @Test
    void rejectsMultipartWithAnOversizedBoundary() {
        assertMultipartProblem(multipartPut("multipart/form-data; boundary=" + "a".repeat(5000), "invalid boundary"),
                HttpStatus.BAD_REQUEST, "COMMON_MALFORMED_REQUEST");
    }

    @Test
    void preservesTheUploadSizeError() {
        assertMultipartProblem(multipartPut("multipart/form-data; boundary=test", filePart("x".repeat(1025)) + "\r\n--test--\r\n"),
                HttpStatus.PAYLOAD_TOO_LARGE, "COMMON_PAYLOAD_TOO_LARGE");
    }

    @Test
    void passesWellFormedMultipartToAuthentication() {
        assertMultipartProblem(multipartPut("multipart/form-data; boundary=test", filePart("photo") + "\r\n--test--\r\n"),
                HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED");
    }

    @Test
    void preservesServerSideMultipartIoFailures() throws Exception {
        mockMvc.perform(get("/test/errors/multipart-io"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("COMMON_INTERNAL_SERVER_ERROR"));
    }

    @Test
    void leavesUnrelatedMultipartNullPointersAsServerErrors() throws Exception {
        mockMvc.perform(get("/test/errors/multipart-unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("COMMON_INTERNAL_SERVER_ERROR"));
    }

    private static NullPointerException stacklessNullPointer() {
        var exception = new NullPointerException();
        exception.setStackTrace(new StackTraceElement[0]);
        return exception;
    }

    private ResponseEntity<JsonNode> multipartPut(String contentType, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_TYPE, contentType);
        return http.exchange("/api/users/me/profile-image", HttpMethod.PUT,
                new HttpEntity<>(body.getBytes(StandardCharsets.UTF_8), headers), JsonNode.class);
    }

    private static String filePart(String content) {
        return "--test\r\nContent-Disposition: form-data; name=\"image\"; filename=\"photo.jpg\"\r\n"
                + "Content-Type: image/jpeg\r\n\r\n" + content;
    }

    private static void assertMultipartProblem(ResponseEntity<JsonNode> response, HttpStatus status, String code) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().path("code").asText()).isEqualTo(code);
    }

    @Test
    void handlesMissingRequestParameter() throws Exception {
        mockMvc.perform(get("/test/errors/required"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("COMMON_MISSING_REQUIRED_VALUE"));
    }

    @Test
    void handlesMissingRequestHeader() throws Exception {
        mockMvc.perform(get("/test/errors/header"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("COMMON_MISSING_REQUIRED_VALUE"));
    }

    @Test
    void handlesTypeMismatch() throws Exception {
        mockMvc.perform(get("/test/errors/number").param("value", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("COMMON_TYPE_MISMATCH"));
    }

    @Test
    void handlesUnsupportedHttpMethodAndPreservesAllowHeader() throws Exception {
        mockMvc.perform(post("/test/errors/method"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.code").value("COMMON_METHOD_NOT_ALLOWED"));
    }

    @Test
    void handlesUnsupportedMediaType() throws Exception {
        mockMvc.perform(post("/test/errors/media")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("text"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("COMMON_UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void handlesUnknownEndpoint() throws Exception {
        mockMvc.perform(get("/test/errors/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("COMMON_ENDPOINT_NOT_FOUND"))
                .andExpect(jsonPath("$.instance").value("/test/errors/not-found"));
    }

    @Test
    void handlesMoyeoException() throws Exception {
        mockMvc.perform(get("/test/errors/custom"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(header().string("X-Trace-Id", matchesPattern("[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.code").value("COMMON_INVALID_REQUEST"));
    }

    @Test
    void masksUnexpectedExceptionDetails() throws Exception {
        mockMvc.perform(get("/test/errors/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(header().string("X-Trace-Id", matchesPattern("[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.code").value("COMMON_INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.detail").value("서버 내부 오류가 발생했습니다."))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("secret-internal-message"))));
    }

    @Test
    void leavesHealthResponseUnwrapped() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(jsonPath("$.type").doesNotExist());
    }

    @RestController
    @RequestMapping("/test/errors")
    static class ErrorTestController {

        @PostMapping(path = "/validation", consumes = MediaType.APPLICATION_JSON_VALUE)
        ValidationRequest validate(@Valid @RequestBody ValidationRequest request) {
            return request;
        }

        @GetMapping("/parameter-validation")
        int validateParameter(@RequestParam @Min(value = 1, message = "개수는 1 이상이어야 합니다.") int count) {
            return count;
        }

        @GetMapping("/required")
        String required(@RequestParam String value) {
            return value;
        }

        @GetMapping("/header")
        String header(@RequestHeader("X-Test-Header") String value) {
            return value;
        }

        @GetMapping("/number")
        int number(@RequestParam int value) {
            return value;
        }

        @GetMapping("/method")
        String method() {
            return "ok";
        }

        @PostMapping(path = "/media", consumes = MediaType.APPLICATION_JSON_VALUE)
        String media(@RequestBody String value) {
            return value;
        }

        @GetMapping("/custom")
        void custom() {
            throw new MoyeoException(CommonErrorCode.INVALID_REQUEST);
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("secret-internal-message");
        }

        @GetMapping("/multipart-io")
        void multipartIo() {
            throw new MultipartException("failed to read upload", new IOException("temporary storage unavailable"));
        }

        @GetMapping("/multipart-unexpected")
        void multipartUnexpected() {
            throw new MultipartException("unexpected upload error", stacklessNullPointer());
        }
    }

    record ValidationRequest(
            @NotBlank(message = "이름은 필수입니다.") String name,
            @Min(value = 1, message = "인원은 1명 이상이어야 합니다.") int capacity
    ) {
    }
}
