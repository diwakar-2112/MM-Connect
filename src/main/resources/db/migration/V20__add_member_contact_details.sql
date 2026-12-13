CREATE TABLE member_contact_details (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    email VARCHAR(254) NOT NULL,
    phone_number VARCHAR(16) NOT NULL
);
