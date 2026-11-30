package com.moyeo.service.member;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moyeo.controller.TestMemberFactory;
import com.moyeo.domain.member.AuthProvider;
import com.moyeo.domain.member.MemberProfileImageCleanupTask;
import com.moyeo.domain.member.SocialAccount;
import com.moyeo.domain.member.User;
import com.moyeo.global.error.CommonErrorCode;
import com.moyeo.global.error.ErrorCode;
import com.moyeo.global.error.MoyeoException;
import com.moyeo.global.security.AuthenticationErrorCode;
import com.moyeo.repository.member.MemberProfileImageCleanupTaskRepository;
import com.moyeo.repository.member.SocialAccountRepository;
import com.moyeo.repository.member.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.file.AccessDeniedException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class MemberProfileImageIntegrationTest {

    private static final String PATH = "/api/users/me/profile-image";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestMemberFactory members;
    @Autowired UserRepository users;
    @Autowired SocialAccountRepository socialAccounts;
    @Autowired MemberProfileImageCleanupProcessor cleanup;
    @MockitoSpyBean MemberProfileImageCleanupTaskRepository tasks;
    @MockitoBean S3MemberProfileImageStorage storage;
    @MockitoBean KakaoUnlinkProcessor kakaoUnlinkProcessor;

    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();

    @BeforeEach
    void simulateS3() {
        tasks.deleteAll();
        objects.clear();
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            objects.put(call.getArgument(0), call.getArgument(1));
            return null;
        }).when(storage).put(anyString(), any(byte[].class));
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            objects.remove(call.getArgument(0));
            return null;
        }).when(storage).delete(anyString());
        when(storage.get(anyString())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return Optional.ofNullable(objects.get(call.getArgument(0)));
        });
    }

    @Test
    void registersAndReplacesOnlyTheAuthenticatedMembersPhoto() throws Exception {
        String owner = members.createAccessToken("photoOwner");
        String other = members.createAccessToken("otherOwner");
        mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
                .andExpect(status().isNotFound())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
                .andExpect(jsonPath("$.code").value("MEMBER_PROFILE_IMAGE_NOT_FOUND"));

        mvc.perform(upload(owner, image())).andExpect(status().isNoContent()).andExpect(content().string(""));
        User user = user("photoOwner");
        String firstKey = user.getProfileImageKey();
        assertThat(tasks.count()).isZero();
        assertThat(firstKey).startsWith(S3MemberProfileImageStorage.PREFIX);

        mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + other).param("userId", user.getId().toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
                .andExpect(content().bytes(objects.get(firstKey)));

        mvc.perform(upload(owner, image())).andExpect(status().isNoContent());
        String replacement = user("photoOwner").getProfileImageKey();
        assertThat(replacement).isNotEqualTo(firstKey);
        assertThat(objects).containsOnlyKeys(replacement);
        assertThat(tasks.count()).isZero();
    }

    @Test
    void rejectsUnauthenticatedPendingAndInvalidUploads() throws Exception {
        String pending = members.createPendingAccessToken();
        String owner = members.createAccessToken("photoInput");
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + pending)).andExpect(status().isForbidden());
        mvc.perform(multipart(HttpMethod.PUT, PATH).file(image())).andExpect(status().isUnauthorized());
        mvc.perform(upload(pending, image())).andExpect(status().isForbidden());
        mvc.perform(multipart(HttpMethod.PUT, PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_MISSING_REQUIRED_VALUE"));
        mvc.perform(upload(owner, image()).file(image())).andExpect(status().isBadRequest());
        mvc.perform(upload(owner, image()).file(new MockMultipartFile("extra", new byte[]{1}))).andExpect(status().isBadRequest());
        mvc.perform(upload(owner, new MockMultipartFile("image", "empty.png", "image/png", new byte[0])))
                .andExpect(status().isBadRequest());
        mvc.perform(upload(owner, new MockMultipartFile("image", "broken.png", "image/png", new byte[]{1})))
                .andExpect(status().isUnsupportedMediaType());
        verify(storage, never()).put(anyString(), any(byte[].class));
    }

    @Test
    void preservesTheExistingPhotoWhenS3PutTimesOutAndQueuesThePossibleUpload() throws Exception {
        String owner = members.createAccessToken("photoTimeout");
        mvc.perform(upload(owner, image())).andExpect(status().isNoContent());
        String firstKey = user("photoTimeout").getProfileImageKey();
        doAnswer(call -> {
            objects.put(call.getArgument(0), call.getArgument(1));
            throw new MoyeoException(MemberProfileImageErrorCode.MEMBER_PROFILE_IMAGE_UNAVAILABLE);
        }).when(storage).put(anyString(), any(byte[].class));

        mvc.perform(upload(owner, image())).andExpect(status().isServiceUnavailable());
        assertThat(user("photoTimeout").getProfileImageKey()).isEqualTo(firstKey);
        assertThat(tasks.findAll()).singleElement().satisfies(task -> {
            assertThat(task.getObjectKey()).isNotEqualTo(firstKey);
            assertThat(objects).containsKey(task.getObjectKey());
        });
        cleanup.retryPending();
        assertThat(objects).containsOnlyKeys(firstKey);
    }

    @Test
    void distinguishesADamagedImageFromAnUploadFileTheServerCannotOpen() throws Exception {
        String owner = members.createAccessToken("photoFileErrors");
        byte[] validPng = image().getBytes();
        var corrupt = new MockMultipartFile("image", "corrupt.png", "image/png", Arrays.copyOf(validPng, 12));
        var inaccessible = new MockMultipartFile("image", "photo.png", "image/png", validPng) {
            @Override
            public InputStream getInputStream() throws IOException {
                throw new AccessDeniedException("upload-temp-file");
            }
        };

        mvc.perform(upload(owner, corrupt)).andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("COMMON_UNSUPPORTED_MEDIA_TYPE"));
        mvc.perform(upload(owner, inaccessible)).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("COMMON_INTERNAL_SERVER_ERROR"));
        verify(storage, never()).put(anyString(), any(byte[].class));
    }

    @Test
    void treatsUploadStreamReadFailuresAsServerErrorsBeforeAndAfterImageDetection() throws Exception {
        String owner = members.createAccessToken("photoStreamErrors");
        byte[] validPng = image().getBytes();
        for (int prefixLength : List.of(0, 30)) {
            var unreadable = new MockMultipartFile("image", "photo.png", "image/png", validPng) {
                @Override
                public InputStream getInputStream() {
                    InputStream prefix = new ByteArrayInputStream(validPng, 0, prefixLength);
                    InputStream failing = new InputStream() {
                        @Override
                        public int read() throws IOException {
                            throw new IOException("upload temp file read failed");
                        }
                    };
                    return new SequenceInputStream(prefix, failing);
                }
            };
            mvc.perform(upload(owner, unreadable)).andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("COMMON_INTERNAL_SERVER_ERROR"));
        }
        verify(storage, never()).put(anyString(), any(byte[].class));
    }

    @Test
    void deletesOnlyTheNewObjectWhenCreatingTheOldImagesTaskRollsBack() throws Exception {
        String owner = members.createAccessToken("photoRollback");
        mvc.perform(upload(owner, image())).andExpect(status().isNoContent());
        String firstKey = user("photoRollback").getProfileImageKey();
        doThrow(new IllegalStateException("task insert failed")).when(tasks).saveAndFlush(any(MemberProfileImageCleanupTask.class));

        mvc.perform(upload(owner, image())).andExpect(status().isInternalServerError());
        assertThat(user("photoRollback").getProfileImageKey()).isEqualTo(firstKey);
        assertThat(objects).containsOnlyKeys(firstKey);
        assertThat(tasks.count()).isZero();
    }

    @Test
    void returnsSuccessAfterTheSwapWhenDeletingTheOldObjectFails() throws Exception {
        String owner = members.createAccessToken("photoDeleteFail");
        mvc.perform(upload(owner, image())).andExpect(status().isNoContent());
        String firstKey = user("photoDeleteFail").getProfileImageKey();
        doThrow(new IllegalStateException("storage unavailable")).when(storage).delete(firstKey);

        mvc.perform(upload(owner, image())).andExpect(status().isNoContent());
        String replacement = user("photoDeleteFail").getProfileImageKey();
        assertThat(replacement).isNotEqualTo(firstKey);
        mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
                .andExpect(status().isOk()).andExpect(content().bytes(objects.get(replacement)));
        assertThat(tasks.findAll()).singleElement().extracting(MemberProfileImageCleanupTask::getObjectKey).isEqualTo(firstKey);

        doNothing().when(storage).delete(firstKey);
        cleanup.retryPending();
        assertThat(tasks.count()).isZero();
    }

    @Test
    void rereadsTheCurrentKeyWhenThePhotoIsReplacedDuringRead() throws Exception {
        String owner = members.createAccessToken("photoReadRace");
        mvc.perform(upload(owner, image())).andExpect(status().isNoContent());
        String firstKey = user("photoReadRace").getProfileImageKey();
        byte[] jpeg = objects.get(firstKey);
        String replacement = S3MemberProfileImageStorage.PREFIX + "concurrent-replacement.jpg";
        when(storage.get(firstKey)).thenAnswer(call -> {
            User user = user("photoReadRace");
            user.changeProfileImageKey(replacement);
            users.saveAndFlush(user);
            objects.remove(firstKey);
            objects.put(replacement, jpeg);
            return Optional.empty();
        });
        mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
                .andExpect(status().isOk()).andExpect(content().bytes(jpeg));
        verify(storage).get(replacement);

        objects.remove(replacement);
        mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("MEMBER_PROFILE_IMAGE_UNAVAILABLE"));
    }

    @Test
    void orphanScanKeepsReferencedObjectsEvenAfterAnUncertainCommit() throws Exception {
        String owner = members.createAccessToken("photoOrphan");
        mvc.perform(upload(owner, image())).andExpect(status().isNoContent());
        String referenced = user("photoOrphan").getProfileImageKey();
        String unreferenced = S3MemberProfileImageStorage.PREFIX + "unreferenced.jpg";
        Instant cutoff = Instant.now();
        when(storage.listOlderKeys(cutoff)).thenReturn(List.of(referenced, unreferenced));

        cleanup.deleteUnreferencedOlderThan(cutoff);
        verify(storage, never()).delete(referenced);
        verify(storage).delete(unreferenced);
    }

    @Test
    void withdrawalClearsTheCommittedPhotoAndCompensatesAnUploadStillInFlight() throws Exception {
        String owner = members.createAccessToken("photoWithdraw");
        User user = user("photoWithdraw");
        socialAccounts.saveAndFlush(new SocialAccount(user, AuthProvider.KAKAO, "32109876", null));
        mvc.perform(upload(owner, image())).andExpect(status().isNoContent());

        CountDownLatch uploaded = new CountDownLatch(1);
        CountDownLatch withdrawn = new CountDownLatch(1);
        doAnswer(call -> {
            objects.put(call.getArgument(0), call.getArgument(1));
            uploaded.countDown();
            assertThat(withdrawn.await(10, TimeUnit.SECONDS)).isTrue();
            return null;
        }).when(storage).put(anyString(), any(byte[].class));

        try (var executor = Executors.newSingleThreadExecutor()) {
            var replacement = executor.submit(() -> mvc.perform(upload(owner, image())).andReturn());
            try {
                assertThat(uploaded.await(10, TimeUnit.SECONDS)).isTrue();
                mvc.perform(delete("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
                        .andExpect(status().isAccepted());
            } finally {
                withdrawn.countDown();
            }
            assertThat(replacement.get(10, TimeUnit.SECONDS).getResponse().getStatus()).isEqualTo(401);
        }
        assertThat(users.findById(user.getId()).orElseThrow().getProfileImageKey()).isNull();
        assertThat(objects).isEmpty();
        assertThat(tasks.count()).isZero();
    }

    @Test
    void concurrentReplacementsLeaveOnlyTheFinalCommittedPhoto() throws Exception {
        String owner = members.createAccessToken("photoConcurrent");
        mvc.perform(upload(owner, image())).andExpect(status().isNoContent());
        String firstKey = user("photoConcurrent").getProfileImageKey();
        CyclicBarrier uploaded = new CyclicBarrier(2);
        doAnswer(call -> {
            objects.put(call.getArgument(0), call.getArgument(1));
            uploaded.await(10, TimeUnit.SECONDS);
            return null;
        }).when(storage).put(anyString(), any(byte[].class));

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> mvc.perform(upload(owner, image())).andReturn());
            var second = executor.submit(() -> mvc.perform(upload(owner, image())).andReturn());
            assertThat(first.get(15, TimeUnit.SECONDS).getResponse().getStatus()).isEqualTo(204);
            assertThat(second.get(15, TimeUnit.SECONDS).getResponse().getStatus()).isEqualTo(204);
        }
        String latest = user("photoConcurrent").getProfileImageKey();
        assertThat(latest).isNotEqualTo(firstKey);
        assertThat(objects).containsOnlyKeys(latest);
        assertThat(tasks.count()).isZero();
    }

    @Test
    void additiveMigrationPreservesAnExistingMembersColor() throws Exception {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:profile_image_migration;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("create table users (id bigint primary key, profile_color varchar(20) not null)");
            statement.executeUpdate("insert into users values (1, 'PURPLE')");
        }
        new ResourceDatabasePopulator(new FileSystemResource("scripts/db/2026-11-23-member-profile-image.sql"))
                .execute(dataSource);

        try (var connection = dataSource.getConnection(); var statement = connection.createStatement();
             var result = statement.executeQuery("select profile_color, profile_image_key from users where id = 1")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getString("profile_color")).isEqualTo("PURPLE");
            assertThat(result.getString("profile_image_key")).isNull();
            statement.executeUpdate("insert into member_profile_image_cleanup_tasks "
                    + "(object_key, created_at, attempt_count) values ('member-profile-images/example.jpg', current_timestamp, 0)");
        }
    }

    @Test
    void swaggerDescribesTheMultipartInputAndBinaryOutput() throws Exception {
        String resource = "$['paths']['" + PATH + "']";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(resource + ".put.requestBody.content['multipart/form-data'].schema.properties.image.format").value("binary"))
                .andExpect(jsonPath(resource + ".put.requestBody.content['multipart/form-data'].encoding.image.contentType")
                        .value("image/jpeg, image/png"))
                .andExpect(jsonPath(resource + ".put.responses['204'].content").doesNotExist())
                .andExpect(jsonPath(resource + ".put.responses['413'].description")
                        .value(org.hamcrest.Matchers.containsString("멀티파트 파트 수")))
                .andExpect(jsonPath(resource + ".get.responses['200'].content['image/jpeg'].schema.format").value("binary"))
                .andExpect(jsonPath(resource + ".get.responses['200'].headers['Cache-Control'].schema.example").value("private, no-store"))
                .andExpect(jsonPath(resource + ".get.responses['404'].headers['Cache-Control'].schema.example").value("private, no-store"))
                .andExpect(jsonPath(resource + ".get.responses['503'].headers['Cache-Control'].schema.example").value("private, no-store"));
    }

    @Test
    void swaggerErrorExamplesMatchTheRuntimeProblemDetails() throws Exception {
        byte[] openApi = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode operations = objectMapper.readTree(openApi).path("paths").path(PATH);
        JsonNode put = operations.path("put").path("responses");
        JsonNode get = operations.path("get").path("responses");

        assertProblemExamples(put, "400", CommonErrorCode.MALFORMED_REQUEST,
                CommonErrorCode.MISSING_REQUIRED_VALUE, CommonErrorCode.VALIDATION_FAILED);
        assertProblemExamples(put, "413", CommonErrorCode.PAYLOAD_TOO_LARGE);
        assertProblemExamples(put, "415", CommonErrorCode.UNSUPPORTED_MEDIA_TYPE);
        assertProblemExamples(get, "404", MemberProfileImageErrorCode.MEMBER_PROFILE_IMAGE_NOT_FOUND);
        for (JsonNode responses : List.of(put, get)) {
            assertProblemExamples(responses, "401", AuthenticationErrorCode.AUTHENTICATION_REQUIRED);
            assertProblemExamples(responses, "403", AuthenticationErrorCode.ONBOARDING_REQUIRED);
            assertProblemExamples(responses, "500", CommonErrorCode.INTERNAL_SERVER_ERROR);
            assertProblemExamples(responses, "503", MemberProfileImageErrorCode.MEMBER_PROFILE_IMAGE_UNAVAILABLE);
        }
    }

    private void assertProblemExamples(JsonNode responses, String status, ErrorCode... codes) {
        JsonNode examples = responses.path(status).path("content").path("application/problem+json").path("examples");
        assertThat(examples).hasSize(codes.length);
        assertThat(examples).extracting(example -> example.path("value")).containsExactlyInAnyOrderElementsOf(
                Arrays.stream(codes).map(code -> objectMapper.createObjectNode()
                        .put("type", code.type().toString())
                        .put("title", code.title())
                        .put("status", code.status().value())
                        .put("detail", code.detail())
                        .put("instance", PATH)
                        .put("code", code.code())).toList());
    }

    private User user(String nickname) {
        return users.findFirstByNicknameAndDeletedAtIsNullOrderByIdAsc(nickname).orElseThrow();
    }

    private static MockMultipartHttpServletRequestBuilder upload(String token, MockMultipartFile file) {
        return (MockMultipartHttpServletRequestBuilder) multipart(HttpMethod.PUT, PATH).file(file)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private static MockMultipartFile image() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new MockMultipartFile("image", "photo.png", "image/png", bytes.toByteArray());
    }
}
