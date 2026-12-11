-- R5 PostgreSQL extraction target
CREATE TABLE IF NOT EXISTS dl2_salesforce_extract (
  ID VARCHAR(18) PRIMARY KEY,
  NAME VARCHAR(80),
  EXTERNAL_ID__C VARCHAR(100),
  TEST_NAME__C VARCHAR(100),
  TEST_AMOUNT__C NUMERIC(16,2),
  -- DatabaseWriter sends Salesforce checkbox values as lowercase text.
  TEST_ACTIVE__C VARCHAR(5),
  CREATEDDATE TIMESTAMP,
  EXTRACTED_AT TIMESTAMPTZ DEFAULT NOW()
);

TRUNCATE dl2_salesforce_extract;
