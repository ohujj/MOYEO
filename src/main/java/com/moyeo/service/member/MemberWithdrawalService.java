package com.moyeo.service.member;

import com.moyeo.domain.member.AppleRevokeTask;
import com.moyeo.repository.member.AppleRevokeTaskRepository;
import com.moyeo.domain.member.KakaoUnlinkTask;
import com.moyeo.repository.member.KakaoUnlinkTaskRepository;
import com.moyeo.domain.meeting.Meeting;
import com.moyeo.domain.meeting.MeetingCoverCleanupTask;
import com.moyeo.domain.meeting.MeetingParticipant;
import com.moyeo.domain.member.AuthProvider;
import com.moyeo.domain.member.AppleRefreshTokenClient;
import com.moyeo.domain.member.SocialAccount;
import com.moyeo.domain.member.User;
import com.moyeo.global.error.MoyeoException;
import com.moyeo.global.security.AuthenticationErrorCode;
import com.moyeo.repository.feedback.FeedbackRepository;
import com.moyeo.repository.meeting.MeetingCoverCleanupTaskRepository;
import com.moyeo.repository.meeting.MeetingParticipantRepository;
import com.moyeo.repository.meeting.MeetingPlaceRecommendationSnapshotRepository;
import com.moyeo.repository.meeting.MeetingParticipantScheduleAvailabilityRepository;
import com.moyeo.repository.meeting.MeetingParticipantScheduleDateAvailabilityRepository;
import com.moyeo.repository.meeting.MeetingRepository;
import com.moyeo.repository.meeting.MeetingScheduleCandidateRepository;
import com.moyeo.repository.meeting.MeetingScheduleCandidateAvailabilityRepository;
import com.moyeo.repository.member.SocialAccountRepository;
import com.moyeo.repository.member.UserRepository;
import com.moyeo.repository.place.SavedPlaceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MemberWithdrawalService {

    private final UserRepository userRepository;
    private final SocialAccountRepository socialAccountRepository;
    private final SavedPlaceRepository savedPlaceRepository;
    private final FeedbackRepository feedbackRepository;
    private final MeetingRepository meetingRepository;
    private final MeetingParticipantRepository meetingParticipantRepository;
    private final MeetingPlaceRecommendationSnapshotRepository meetingPlaceRecommendationSnapshotRepository;
    private final MeetingParticipantScheduleAvailabilityRepository scheduleAvailabilityRepository;
    private final MeetingParticipantScheduleDateAvailabilityRepository scheduleDateAvailabilityRepository;
    private final MeetingScheduleCandidateRepository meetingScheduleCandidateRepository;
    private final MeetingScheduleCandidateAvailabilityRepository meetingScheduleCandidateAvailabilityRepository;
    private final MeetingCoverCleanupTaskRepository coverCleanupTaskRepository;
    private final AppleRevokeTaskRepository appleRevokeTaskRepository;
    private final KakaoUnlinkTaskRepository kakaoUnlinkTaskRepository;
    private final List<MemberWithdrawalSocialAccountExemption> socialAccountExemptions;
    private final RefreshTokenService refreshTokenService;
    private final MemberProfileImageCleanupProcessor profileImageCleanup;

    public MemberWithdrawalService(
            UserRepository userRepository,
            SocialAccountRepository socialAccountRepository,
            SavedPlaceRepository savedPlaceRepository,
            FeedbackRepository feedbackRepository,
            MeetingRepository meetingRepository,
            MeetingParticipantRepository meetingParticipantRepository,
            MeetingPlaceRecommendationSnapshotRepository meetingPlaceRecommendationSnapshotRepository,
            MeetingParticipantScheduleAvailabilityRepository scheduleAvailabilityRepository,
            MeetingParticipantScheduleDateAvailabilityRepository scheduleDateAvailabilityRepository,
            MeetingScheduleCandidateRepository meetingScheduleCandidateRepository,
            MeetingScheduleCandidateAvailabilityRepository meetingScheduleCandidateAvailabilityRepository,
            MeetingCoverCleanupTaskRepository coverCleanupTaskRepository,
            AppleRevokeTaskRepository appleRevokeTaskRepository,
            KakaoUnlinkTaskRepository kakaoUnlinkTaskRepository,
            List<MemberWithdrawalSocialAccountExemption> socialAccountExemptions,
            RefreshTokenService refreshTokenService,
            MemberProfileImageCleanupProcessor profileImageCleanup
    ) {
        this.userRepository = userRepository;
        this.socialAccountRepository = socialAccountRepository;
        this.savedPlaceRepository = savedPlaceRepository;
        this.feedbackRepository = feedbackRepository;
        this.meetingRepository = meetingRepository;
        this.meetingParticipantRepository = meetingParticipantRepository;
        this.meetingPlaceRecommendationSnapshotRepository = meetingPlaceRecommendationSnapshotRepository;
        this.scheduleAvailabilityRepository = scheduleAvailabilityRepository;
        this.scheduleDateAvailabilityRepository = scheduleDateAvailabilityRepository;
        this.meetingScheduleCandidateRepository = meetingScheduleCandidateRepository;
        this.meetingScheduleCandidateAvailabilityRepository = meetingScheduleCandidateAvailabilityRepository;
        this.coverCleanupTaskRepository = coverCleanupTaskRepository;
        this.appleRevokeTaskRepository = appleRevokeTaskRepository;
        this.kakaoUnlinkTaskRepository = kakaoUnlinkTaskRepository;
        this.socialAccountExemptions = socialAccountExemptions;
        this.refreshTokenService = refreshTokenService;
        this.profileImageCleanup = profileImageCleanup;
    }

    @Transactional
    public WithdrawalResult withdraw(Long userId) {
        User user = userRepository.findActiveByIdForUpdate(userId)
                .orElseThrow(() -> new MoyeoException(AuthenticationErrorCode.AUTHENTICATION_REQUIRED));
        SocialDisconnectTarget disconnectTarget = resolveDisconnectTarget(user);
        List<Meeting> hostedMeetings = meetingRepository.findAllByHostUserIdForUpdate(userId);
        List<String> coverImageKeys = hostedMeetings.stream()
                .map(Meeting::getCoverImageKey)
                .filter(key -> key != null && !key.isBlank())
                .distinct()
                .toList();
        List<Long> coverCleanupTaskIds = createCoverCleanupTasks(coverImageKeys);
        Long profileImageCleanupTaskId = profileImageCleanup.createDeletionTask(user.getProfileImageKey());

        deleteHostedMeetings(hostedMeetings);
        deleteMemberParticipations(userId);
        deleteMemberOwnedData(userId);
        user.withdraw();
        userRepository.flush();
        WithdrawalTask task = null;
        if (disconnectTarget != null) {
            if (disconnectTarget.provider() == AuthProvider.KAKAO) {
                Long id = kakaoUnlinkTaskRepository.saveAndFlush(
                        new KakaoUnlinkTask(userId, disconnectTarget.providerUserId())).getId();
                task = new WithdrawalTask(AuthProvider.KAKAO, id);
            } else if (disconnectTarget.provider() == AuthProvider.APPLE) {
                Long id = appleRevokeTaskRepository.saveAndFlush(new AppleRevokeTask(userId,
                        disconnectTarget.providerUserId(), disconnectTarget.providerRefreshTokenCiphertext(),
                        disconnectTarget.appleRefreshTokenClient())).getId();
                task = new WithdrawalTask(AuthProvider.APPLE, id);
            }
        }
        return new WithdrawalResult(task, coverCleanupTaskIds, profileImageCleanupTaskId);
    }

    private SocialDisconnectTarget resolveDisconnectTarget(User user) {
        List<SocialAccount> socialAccounts = socialAccountRepository.findAllByUserId(user.getId());
        if (socialAccounts.isEmpty()) {
            if (isSocialAccountExempt(user)) {
                return null;
            }
            throw new IllegalStateException("Active non-development user must have one social account.");
        }
        if (socialAccounts.size() != 1) {
            throw new IllegalStateException("Active user must have exactly one social account.");
        }

        SocialAccount socialAccount = socialAccounts.getFirst();
        if (socialAccount.getProvider() == AuthProvider.APPLE
                && (socialAccount.getProviderRefreshTokenCiphertext() == null
                || socialAccount.getProviderRefreshTokenCiphertext().isBlank())) {
            throw new MoyeoException(AuthenticationErrorCode.SOCIAL_LOGIN_UNAVAILABLE);
        }
        return new SocialDisconnectTarget(
                socialAccount.getProvider(),
                socialAccount.getProviderUserId(),
                socialAccount.getProviderRefreshTokenCiphertext(),
                socialAccount.getAppleRefreshTokenClient()
        );
    }

    private boolean isSocialAccountExempt(User user) {
        return socialAccountExemptions.stream()
                .anyMatch(exemption -> exemption.appliesTo(user));
    }

    private void deleteHostedMeetings(List<Meeting> hostedMeetings) {
        if (hostedMeetings.isEmpty()) {
            return;
        }

        for (Meeting meeting : hostedMeetings) {
            deletePlaceRecommendationSnapshots(meeting.getId());
            List<MeetingParticipant> participants =
                    meetingParticipantRepository.findAllByMeetingIdOrderByIdAsc(meeting.getId());
            for (MeetingParticipant participant : participants) {
                scheduleDateAvailabilityRepository.deleteAllByParticipantId(participant.getId());
                scheduleAvailabilityRepository.deleteAllByParticipantId(participant.getId());
            }
            scheduleDateAvailabilityRepository.flush();
            scheduleAvailabilityRepository.flush();

            meetingParticipantRepository.deleteAll(participants);
            meetingParticipantRepository.flush();
            meetingScheduleCandidateAvailabilityRepository.deleteAllByMeetingId(meeting.getId());
            meetingScheduleCandidateAvailabilityRepository.flush();
            meetingScheduleCandidateRepository.deleteAllByMeetingId(meeting.getId());
            meetingScheduleCandidateRepository.flush();
        }

        meetingRepository.deleteAll(hostedMeetings);
        meetingRepository.flush();
    }

    private void deleteMemberOwnedData(Long userId) {
        refreshTokenService.deleteAllByUserId(userId);
        savedPlaceRepository.deleteAllByUserId(userId);
        savedPlaceRepository.flush();
        feedbackRepository.deleteAllByUserId(userId);
        feedbackRepository.flush();
        socialAccountRepository.deleteAllByUserId(userId);
        socialAccountRepository.flush();
    }

    private void deleteMemberParticipations(Long userId) {
        List<MeetingParticipant> participations = meetingParticipantRepository.findAllByUserIdWithMeeting(userId);
        for (MeetingParticipant participant : participations) {
            Meeting meeting = meetingRepository.findByIdForUpdate(participant.getMeeting().getId())
                    .orElseThrow(() -> new IllegalStateException("Meeting disappeared during member withdrawal."));
            removeMemberParticipant(meeting, participant);
        }
    }

    private void removeMemberParticipant(Meeting meeting, MeetingParticipant participant) {
        if (meetingParticipantRepository.countByMeetingId(meeting.getId()) == meeting.getMaxParticipants()) {
            deletePlaceRecommendationSnapshots(meeting.getId());
        }
        scheduleDateAvailabilityRepository.deleteAllByParticipantId(participant.getId());
        scheduleAvailabilityRepository.deleteAllByParticipantId(participant.getId());
        scheduleDateAvailabilityRepository.flush();
        scheduleAvailabilityRepository.flush();
        meetingParticipantRepository.delete(participant);
        meetingParticipantRepository.flush();
        meeting.decreaseMaxParticipants();
    }

    private void deletePlaceRecommendationSnapshots(Long meetingId) {
        meetingPlaceRecommendationSnapshotRepository.deleteAllByMeetingId(meetingId);
        meetingPlaceRecommendationSnapshotRepository.flush();
    }

    private List<Long> createCoverCleanupTasks(List<String> objectKeys) {
        if (objectKeys.isEmpty()) {
            return List.of();
        }
        List<MeetingCoverCleanupTask> tasks = objectKeys.stream()
                .map(MeetingCoverCleanupTask::new)
                .toList();
        coverCleanupTaskRepository.saveAllAndFlush(tasks);
        return tasks.stream().map(MeetingCoverCleanupTask::getId).toList();
    }

    public record WithdrawalResult(WithdrawalTask socialTask, List<Long> coverCleanupTaskIds, Long profileImageCleanupTaskId) {}

    public record WithdrawalTask(AuthProvider provider, Long taskId) {}

    private record SocialDisconnectTarget(
            AuthProvider provider,
            String providerUserId,
            String providerRefreshTokenCiphertext,
            AppleRefreshTokenClient appleRefreshTokenClient
    ) {
    }
}
