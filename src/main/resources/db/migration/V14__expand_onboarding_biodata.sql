ALTER TABLE profiles
    ADD COLUMN qualifications jsonb,
    ADD COLUMN current_activity varchar(50),
    ADD COLUMN current_course varchar(200),
    ADD COLUMN preparing_for varchar(200),
    ADD COLUMN profession_other varchar(100),
    ADD COLUMN work_type_other varchar(100),
    ADD COLUMN family_member_count integer CHECK (family_member_count > 0);
