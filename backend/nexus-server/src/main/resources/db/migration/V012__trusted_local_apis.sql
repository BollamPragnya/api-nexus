CREATE TABLE trusted_local_apis (
    id uuid PRIMARY KEY,
    name varchar(80) NOT NULL,
    origin varchar(32) NOT NULL UNIQUE,
    approved_by uuid NOT NULL REFERENCES accounts,
    approved_at timestamptz NOT NULL DEFAULT now(),
    CHECK (origin ~ '^http://(localhost|127[.]0[.]0[.]1):[1-9][0-9]{0,4}$')
);
