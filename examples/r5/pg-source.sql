-- R5 PostgreSQL source fixture
CREATE TABLE IF NOT EXISTS dl2_r5_source (
  external_id VARCHAR(64) PRIMARY KEY,
  name VARCHAR(200) NOT NULL,
  test_name VARCHAR(200),
  test_amount NUMERIC(16,2),
  test_active BOOLEAN,
  test_date DATE,
  test_timestamp TIMESTAMP
);

TRUNCATE dl2_r5_source;
INSERT INTO dl2_r5_source
  (external_id,name,test_name,test_amount,test_active,test_date,test_timestamp)
VALUES
 ('R5-PG-001','R5 PG One','PG Alpha',1234.56,TRUE,'2026-12-01','2026-12-01 10:15:00'),
 ('R5-PG-002','R5 PG Two','PG Beta',-45.67,FALSE,'2026-12-02','2026-12-02 11:30:00');
