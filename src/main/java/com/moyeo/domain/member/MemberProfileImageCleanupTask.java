package com.moyeo.domain.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(name = "member_profile_image_cleanup_tasks", uniqueConstraints = @UniqueConstraint(
        name = "uk_member_profile_image_cleanup_tasks_object_key", columnNames = "object_key"))
public class MemberProfileImageCleanupTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 500)
    private String objectKey;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant lastAttemptedAt;

    @Column(nullable = false)
    private int attemptCount;

    protected MemberProfileImageCleanupTask() {
    }

    public MemberProfileImageCleanupTask(String objectKey) {
        this.objectKey = objectKey;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public void recordFailure() {
        lastAttemptedAt = Instant.now();
        attemptCount++;
    }
}
