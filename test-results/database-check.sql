SELECT count(*) AS users,
       bool_and(password_hash ~ '^[$]2[aby][$]') AS all_passwords_bcrypt
FROM app_users;
SELECT count(*) AS cards,
       bool_and(pin_cipher ~ '^[A-Za-z0-9+/=]+\.[A-Za-z0-9+/=]+$') AS all_pins_encrypted_envelope
FROM cards;
SELECT count(*) AS seeded_areas FROM areas;
SELECT version FROM schema_migrations ORDER BY version;
