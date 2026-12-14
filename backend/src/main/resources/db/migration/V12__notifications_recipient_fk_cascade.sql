-- Allow cascading cleanup of notification rows if a user record is removed
-- (production flows disable accounts rather than hard-deleting users; this also
-- preserves compatibility with existing integration test user teardowns).

ALTER TABLE notifications
    DROP CONSTRAINT IF EXISTS notifications_recipient_user_id_fkey;

ALTER TABLE notifications
    ADD CONSTRAINT notifications_recipient_user_id_fkey
        FOREIGN KEY (recipient_user_id) REFERENCES users (id) ON DELETE CASCADE;
