package com.moyeo.service.member;

import com.moyeo.domain.member.User;
import com.moyeo.global.error.MoyeoException;
import com.moyeo.global.image.ImageUploadProcessor;
import com.moyeo.global.security.AuthenticationErrorCode;
import com.moyeo.repository.member.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@Transactional(propagation = Propagation.NEVER)
public class MemberProfileImageService {

    private static final ImageUploadProcessor IMAGES = new ImageUploadProcessor(new ImageUploadProcessor.Limits(
            DataSize.ofMegabytes(10).toBytes(), 720, 720, 8000, 8000, 13_000_000, 0.85f));

    private final UserRepository users;
    private final S3MemberProfileImageStorage storage;
    private final MemberProfileImageCleanupProcessor cleanup;
    private final TransactionTemplate transaction;

    public MemberProfileImageService(UserRepository users, S3MemberProfileImageStorage storage,
                                     MemberProfileImageCleanupProcessor cleanup, PlatformTransactionManager transactionManager) {
        this.users = users;
        this.storage = storage;
        this.cleanup = cleanup;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    public void save(Long userId, MultipartFile image) {
        byte[] jpeg = IMAGES.resizeToJpeg(image);
        storage.checkConfigured();
        String newKey = S3MemberProfileImageStorage.PREFIX + UUID.randomUUID() + ".jpg";
        try {
            storage.put(newKey, jpeg);
        } catch (RuntimeException failure) {
            // S3 can complete a timed-out PUT even though there is no DB reference.
            cleanup.enqueueUnreferenced(newKey);
            throw failure;
        }

        AtomicInteger completion = new AtomicInteger(TransactionSynchronization.STATUS_UNKNOWN);
        AtomicBoolean databaseWorkFinished = new AtomicBoolean();
        Long oldImageTaskId;
        try {
            oldImageTaskId = transaction.execute(status -> {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        completion.set(status);
                    }
                });
                User user = requireOnboarded(users.findActiveByIdForUpdate(userId));
                Long taskId = cleanup.createDeletionTask(user.getProfileImageKey());
                user.changeProfileImageKey(newKey);
                users.flush();
                databaseWorkFinished.set(true);
                return taskId;
            });
        } catch (RuntimeException failure) {
            // A commit-time exception can report ROLLED_BACK even when the commit acknowledgement was lost.
            if (!databaseWorkFinished.get() && completion.get() == TransactionSynchronization.STATUS_ROLLED_BACK) {
                cleanup.deleteOrEnqueue(newKey);
            }
            // For an unknown outcome, only the reference-checked orphan scan may delete the upload.
            throw failure;
        }
        if (completion.get() != TransactionSynchronization.STATUS_COMMITTED) {
            throw new IllegalStateException("Profile image commit was not confirmed.");
        }
        cleanup.process(oldImageTaskId);
    }

    public byte[] get(Long userId) {
        String firstKey = currentKey(userId);
        Optional<byte[]> image = storage.get(firstKey);
        if (image.isPresent()) {
            return image.get();
        }
        // A concurrent replacement may have removed the object between the DB read and the S3 read.
        String currentKey = currentKey(userId);
        if (!currentKey.equals(firstKey)) {
            return storage.get(currentKey).orElseThrow(MemberProfileImageService::storageUnavailable);
        }
        throw storageUnavailable();
    }

    private String currentKey(Long userId) {
        UserRepository.ProfileImageState profile = users.findActiveProfileImageState(userId)
                .orElseThrow(() -> new MoyeoException(AuthenticationErrorCode.AUTHENTICATION_REQUIRED));
        if (profile.getNickname() == null) {
            throw new MoyeoException(AuthenticationErrorCode.ONBOARDING_REQUIRED);
        }
        if (profile.getProfileImageKey() == null) {
            throw new MoyeoException(MemberProfileImageErrorCode.MEMBER_PROFILE_IMAGE_NOT_FOUND);
        }
        return profile.getProfileImageKey();
    }

    private static User requireOnboarded(Optional<User> activeUser) {
        User user = activeUser.orElseThrow(() -> new MoyeoException(AuthenticationErrorCode.AUTHENTICATION_REQUIRED));
        if (!user.isOnboardingCompleted()) {
            throw new MoyeoException(AuthenticationErrorCode.ONBOARDING_REQUIRED);
        }
        return user;
    }

    private static MoyeoException storageUnavailable() {
        return new MoyeoException(MemberProfileImageErrorCode.MEMBER_PROFILE_IMAGE_UNAVAILABLE);
    }
}
