ALTER TABLE profiles
    ADD COLUMN father_name varchar(100),
    ADD COLUMN mother_name varchar(100),
    ADD COLUMN sibling_details jsonb;
