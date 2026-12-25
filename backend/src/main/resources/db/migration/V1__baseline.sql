CREATE TABLE installation (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    installed_at timestamptz NOT NULL DEFAULT now()
);
INSERT INTO installation(singleton) VALUES (true);
GRANT SELECT ON installation TO finledger_app;
