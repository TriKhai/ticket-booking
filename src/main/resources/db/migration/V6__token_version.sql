-- Task 2.6: mỗi access token mang "tv" (token version). Tăng token_version = vô hiệu mọi access token cũ.
ALTER TABLE users ADD COLUMN token_version INT NOT NULL DEFAULT 0;

-- Lý do thu hồi refresh token. Chỉ token bị thu hồi vì ROTATED (đã đổi lấy token mới) mà còn bị gửi lên
-- mới là dấu hiệu bị đánh cắp. Token bị thu hồi vì đăng nhập nơi khác / logout thì chỉ trả 401.
ALTER TABLE refresh_tokens ADD COLUMN revoke_reason VARCHAR(20);
UPDATE refresh_tokens SET revoke_reason = 'ROTATED' WHERE revoked_at IS NOT NULL;   -- dữ liệu cũ: giữ hành vi cũ
ALTER TABLE refresh_tokens ADD CONSTRAINT refresh_tokens_revoke_reason_check
    CHECK (revoke_reason IN ('ROTATED', 'LOGOUT', 'SESSION_REPLACED', 'ROLE_CHANGED', 'REUSE_DETECTED'));
ALTER TABLE refresh_tokens ADD CONSTRAINT refresh_tokens_revoked_consistent
    CHECK ((revoked_at IS NULL) = (revoke_reason IS NULL));                          -- có cái này thì phải có cái kia