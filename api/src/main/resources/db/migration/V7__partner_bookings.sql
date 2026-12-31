-- Bookings that arrive from BF-property carry its own reference. A request sent twice finds the
-- first booking instead of making another.
ALTER TABLE reservations ADD COLUMN partner_reference VARCHAR(64) UNIQUE;
CREATE INDEX IF NOT EXISTS idx_reservations_updated ON reservations(updated_at);
