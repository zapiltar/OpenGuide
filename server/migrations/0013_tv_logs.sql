-- Recent app logs a TV sends when channels won't play, so a problem on one device can be looked into
-- without a computer attached to it. Only the last few per screen are kept.
CREATE TABLE tv_logs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  screen_id TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  app_version TEXT,
  body TEXT NOT NULL
);
CREATE INDEX tv_logs_screen ON tv_logs (screen_id, id);
