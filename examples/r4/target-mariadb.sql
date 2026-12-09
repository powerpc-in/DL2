CREATE TABLE IF NOT EXISTS dl2_salesforce_extract (
  ID               VARCHAR(18)  NOT NULL PRIMARY KEY,
  NAME             VARCHAR(80),
  EXTERNAL_ID__C   VARCHAR(100),
  TEST_NAME__C     VARCHAR(100),
  TEST_AMOUNT__C   DECIMAL(16,2),
  -- DatabaseWriter sends Salesforce checkbox values as lowercase "true"/"false".
  -- A text-compatible target column avoids a dialect-specific boolean expression.
  TEST_ACTIVE__C   VARCHAR(5),
  EXTRACTED_AT     TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS dl2_salesforce_extract_fail (
  ID               VARCHAR(18)  NOT NULL PRIMARY KEY,
  NAME             VARCHAR(80),
  EXTERNAL_ID__C   VARCHAR(100),
  TEST_NAME__C     VARCHAR(100),
  TEST_AMOUNT__C   DECIMAL(16,2),
  -- DatabaseWriter sends Salesforce checkbox values as lowercase "true"/"false".
  -- A text-compatible target column avoids a dialect-specific boolean expression.
  TEST_ACTIVE__C   VARCHAR(5),
  EXTRACTED_AT     TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT chk_r4_reject_002 CHECK (EXTERNAL_ID__C <> 'DL2-R3-002')
);
