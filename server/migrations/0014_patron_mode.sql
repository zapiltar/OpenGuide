-- Patron mode: a screen that patrons use with the remote only offers what's needed to watch. Staff turn it
-- off on the TV with the bar's staff PIN, stored here as SHA-256 of "<venue id>:<pin>".
ALTER TABLE venues ADD COLUMN staff_pin_hash TEXT;
ALTER TABLE screens ADD COLUMN patron INTEGER NOT NULL DEFAULT 0;
-- Wrong PINs entered on the TV: after a few, it has to wait before trying again.
ALTER TABLE screens ADD COLUMN pin_fails INTEGER NOT NULL DEFAULT 0;
ALTER TABLE screens ADD COLUMN pin_locked_until INTEGER;
