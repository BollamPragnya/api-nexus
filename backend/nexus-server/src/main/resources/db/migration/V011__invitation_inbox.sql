ALTER TABLE invitations DROP COLUMN token_hash,
    ADD COLUMN recipient uuid REFERENCES accounts,
    ADD COLUMN outcome text CHECK (outcome IN ('ACCEPTED','DECLINED','REVOKED'));
UPDATE invitations i SET recipient=a.id FROM accounts a WHERE a.email=i.email;
UPDATE invitations SET outcome='REVOKED', closed_at=coalesce(closed_at,now())
WHERE recipient IS NULL AND closed_at IS NULL;
ALTER TABLE invitations ADD CHECK (closed_at IS NOT NULL OR recipient IS NOT NULL);
CREATE INDEX invitation_inbox ON invitations(recipient,expires_at) WHERE closed_at IS NULL;
