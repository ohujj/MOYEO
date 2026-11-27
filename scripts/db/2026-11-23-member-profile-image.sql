-- Apply once after verifying the target schema and recovery path.
ALTER TABLE users
    ADD COLUMN profile_image_key VARCHAR(500) NULL COMMENT '회원 프로필 사진의 S3 객체 키';

CREATE TABLE IF NOT EXISTS member_profile_image_cleanup_tasks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    object_key VARCHAR(500) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    last_attempted_at DATETIME(6) NULL,
    attempt_count INT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_member_profile_image_cleanup_tasks_object_key UNIQUE (object_key)
);
