package com.moyeo.service.member;

import com.moyeo.domain.member.MemberProfileImageCleanupTask;
import com.moyeo.repository.member.MemberProfileImageCleanupTaskRepository;
import com.moyeo.repository.member.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;

@Service
@Transactional(propagation = Propagation.NEVER)
public class MemberProfileImageCleanupProcessor {

    private static final Logger log = LoggerFactory.getLogger(MemberProfileImageCleanupProcessor.class);
    private final MemberProfileImageCleanupTaskRepository tasks;
    private final UserRepository users;
    private final S3MemberProfileImageStorage storage;
    private final TransactionTemplate transaction;

    public MemberProfileImageCleanupProcessor(MemberProfileImageCleanupTaskRepository tasks, UserRepository users,
                                             S3MemberProfileImageStorage storage, PlatformTransactionManager transactionManager) {
        this.tasks = tasks;
        this.users = users;
        this.storage = storage;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Long createDeletionTask(String key) {
        return key == null ? null : tasks.saveAndFlush(new MemberProfileImageCleanupTask(key)).getId();
    }

    public void process(Long taskId) {
        if (taskId == null) {
            return;
        }
        try {
            tasks.findById(taskId).map(MemberProfileImageCleanupTask::getObjectKey)
                    .ifPresent(key -> deleteTaskObject(taskId, key));
        } catch (RuntimeException exception) {
            log.warn("Profile image deletion remains pending. taskId={}", taskId, exception);
        }
    }

    private void deleteTaskObject(Long taskId, String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException exception) {
            transaction.executeWithoutResult(status -> tasks.findByIdForUpdate(taskId)
                    .ifPresent(MemberProfileImageCleanupTask::recordFailure));
            throw exception;
        }
        transaction.executeWithoutResult(status -> tasks.findByIdForUpdate(taskId).ifPresent(tasks::delete));
    }

    public void deleteOrEnqueue(String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException exception) {
            enqueueUnreferenced(key);
        }
    }

    public void enqueueUnreferenced(String key) {
        try {
            tasks.saveAndFlush(new MemberProfileImageCleanupTask(key));
        } catch (DataIntegrityViolationException exception) {
            log.debug("Profile image deletion is already queued. objectKey={}", key);
        } catch (RuntimeException exception) {
            log.warn("Could not queue unreferenced profile image; orphan scan can recover it. objectKey={}", key, exception);
        }
    }

    @Scheduled(fixedDelayString = "5m", initialDelayString = "5m")
    public void retryPending() {
        tasks.findTop100ByOrderByLastAttemptedAtAscIdAsc().forEach(task -> process(task.getId()));
    }

    @Scheduled(fixedDelayString = "24h", initialDelayString = "24h")
    public void scanOrphans() {
        deleteUnreferencedOlderThan(Instant.now().minus(Duration.ofDays(1)));
    }

    public void deleteUnreferencedOlderThan(Instant cutoff) {
        try {
            storage.listOlderKeys(cutoff).stream()
                    .filter(key -> !users.existsByProfileImageKey(key))
                    .forEach(this::deleteOrEnqueue);
        } catch (RuntimeException exception) {
            log.warn("Profile image orphan scan interrupted; remaining objects will be checked on the next scan.", exception);
        }
    }
}
