CREATE TABLE IF NOT EXISTS dl2_migration_test (
  external_id  VARCHAR(64)  NOT NULL PRIMARY KEY,
  name         VARCHAR(200) NOT NULL,
  test_name    VARCHAR(200),
  test_amount  DECIMAL(16,2),
  test_active  BOOLEAN
);

DELETE FROM dl2_migration_test;

INSERT INTO dl2_migration_test (external_id, name, test_name, test_amount, test_active)
VALUES
  ('DL2-R3-001', 'DL2 R3 One',   'Alpha', 1250.50, 1),
  ('DL2-R3-002', 'DL2 R3 Two',   'Beta',   875.25, 0),
  ('DL2-R3-003', 'DL2 R3 Three', 'Gamma',  430.00, 1);
