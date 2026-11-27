package com.moyeo.repository.member;

import com.moyeo.domain.member.MemberProfileImageCleanupTask;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MemberProfileImageCleanupTaskRepository extends JpaRepository<MemberProfileImageCleanupTask, Long> {

    List<MemberProfileImageCleanupTask> findTop100ByOrderByLastAttemptedAtAscIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select task from MemberProfileImageCleanupTask task where task.id = :id")
    Optional<MemberProfileImageCleanupTask> findByIdForUpdate(@Param("id") Long id);
}
