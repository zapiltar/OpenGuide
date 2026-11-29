-- How many digits the staff PIN has, so the TV can check it as soon as the last digit is in, like a
-- Fire TV's PIN pad. NULL for a PIN set before this was stored: the TV then waits for Hold OK.
ALTER TABLE venues ADD COLUMN staff_pin_length INTEGER;
