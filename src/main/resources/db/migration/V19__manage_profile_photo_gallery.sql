WITH ranked AS (
    SELECT id, row_number() OVER (
        PARTITION BY user_id
        ORDER BY (moderation_status = 'APPROVED') DESC, is_primary DESC, sort_order, created_at, id
    ) AS position
    FROM profile_photos
    WHERE moderation_status = 'APPROVED' OR (is_primary AND moderation_status = 'PENDING')
)
UPDATE profile_photos AS photo
SET is_primary = EXISTS (SELECT 1 FROM ranked WHERE ranked.id = photo.id AND ranked.position = 1)
WHERE photo.is_primary OR photo.moderation_status = 'APPROVED';

CREATE UNIQUE INDEX idx_profile_photos_one_primary ON profile_photos (user_id) WHERE is_primary;

CREATE TABLE removed_profile_photo_objects (
    storage_key VARCHAR(255) PRIMARY KEY,
    next_attempt_at TIMESTAMPTZ
);

CREATE INDEX idx_removed_photo_objects_due ON removed_profile_photo_objects (next_attempt_at, storage_key)
    WHERE next_attempt_at IS NOT NULL;
