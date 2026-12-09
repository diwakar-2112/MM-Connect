-- Retain the identifier in audit history even if the photo is later removed.
ALTER TABLE admin_audit_events ADD COLUMN photo_id UUID;
