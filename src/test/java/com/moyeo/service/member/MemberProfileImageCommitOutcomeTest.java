package com.moyeo.service.member;

import com.moyeo.domain.member.User;
import com.moyeo.repository.member.UserRepository;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class MemberProfileImageCommitOutcomeTest {

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void leavesAnUploadForReferenceCheckedRecoveryWhenTheCommitOutcomeIsUnknown(boolean translatedFailure) throws Exception {
        UserRepository users = mock(UserRepository.class);
        S3MemberProfileImageStorage storage = mock(S3MemberProfileImageStorage.class);
        MemberProfileImageCleanupProcessor cleanup = mock(MemberProfileImageCleanupProcessor.class);
        RuntimeException commitFailure = translatedFailure
                ? new DataAccessResourceFailureException("connection lost during commit")
                : new TransactionSystemException("commit result unavailable");
        MemberProfileImageService images = new MemberProfileImageService(users, storage, cleanup, new UncertainCommitManager(commitFailure));
        when(users.findActiveByIdForUpdate(1L)).thenReturn(Optional.of(new User("member")));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", bytes);

        assertThatThrownBy(() -> images.save(1L, new MockMultipartFile("image", "photo.png", "image/png", bytes.toByteArray())))
                .isSameAs(commitFailure);

        verify(storage).checkConfigured();
        verify(storage).put(startsWith(S3MemberProfileImageStorage.PREFIX), any(byte[].class));
        verify(cleanup).createDeletionTask(null);
        verifyNoMoreInteractions(storage, cleanup);
    }

    private static class UncertainCommitManager extends AbstractPlatformTransactionManager {
        private final RuntimeException failure;

        private UncertainCommitManager(RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        protected Object doGetTransaction() { return new Object(); }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {}

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            throw failure;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {}
    }
}
