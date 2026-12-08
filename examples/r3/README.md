# DL2 R3 live acceptance fixtures

These files are for the dedicated Developer Edition acceptance org only. They
contain no credentials.

## Salesforce schema

Create the object in Setup if it does not already exist:

1. Setup → Object Manager → Create → Custom Object.
2. Label: `DL2 Migration Test`
3. Plural Label: `DL2 Migration Tests`
4. API Name: `DL2_Migration_Test__c`
5. Record Name: `Name` (Text).
6. Add fields:

| Label | API Name | Type | Required |
|---|---|---|---|
| External ID | `External_ID__c` | Text(64), External ID, Unique | Yes |
| Test Name | `Test_Name__c` | Text(200) | No |
| Test Amount | `Test_Amount__c` | Currency(16,2) | No |
| Test Active | `Test_Active__c` | Checkbox | No |

7. Grant the integration user create/edit/read access to the object and fields.

Do not create metadata through the API unless the org explicitly permits it.

## MariaDB source

```sql
CREATE TABLE dl2_migration_test (
  external_id  VARCHAR(64)  NOT NULL PRIMARY KEY,
  name         VARCHAR(200) NOT NULL,
  test_name    VARCHAR(200),
  test_amount  DECIMAL(16,2),
  test_active  BOOLEAN
);

INSERT INTO dl2_migration_test (external_id, name, test_name, test_amount, test_active)
VALUES
  ('DL2-R3-001', 'DL2 R3 One',   'Alpha', 1250.50, 1),
  ('DL2-R3-002', 'DL2 R3 Two',   'Beta',   875.25, 0),
  ('DL2-R3-003', 'DL2 R3 Three', 'Gamma',  430.00, 1);
```

Source query:

```sql
SELECT external_id AS External_ID__c,
       name        AS Name,
       test_name   AS Test_Name__c,
       test_amount AS Test_Amount__c,
       test_active AS Test_Active__c
FROM dl2_migration_test
ORDER BY external_id
```

## Mapping file

Use `DL2_Migration_Test__c.sdl` from this directory.

## Migration

```powershell
$env:DL2_DB_PASSWORD='<db-password>'
$env:DL2_SFDC_USERNAME='<developer-edition-username>'
$env:DL2_SFDC_PASSWORD='<developer-edition-password>'
# Only if the org requires a security token:
# $env:DL2_SFDC_SECURITY_TOKEN='<security-token>'
$env:DL2_SFDC_KEY_FILE="$env:USERPROFILE\.dataloader\dataLoader.key"

java -cp "<classpath>" com.dl2.jdbc.cli.DatabaseToSalesforceCommand `
  --dialect mysql --host 127.0.0.1 --port 3307 --database dl2_demo `
  --db-user dl2 `
  --query "SELECT external_id AS External_ID__c, name AS Name, test_name AS Test_Name__c, test_amount AS Test_Amount__c, test_active AS Test_Active__c FROM dl2_migration_test ORDER BY external_id" `
  --entity DL2_Migration_Test__c `
  --operation upsert `
  --external-id-field External_ID__c `
  --mapping-file .\examples\r3\DL2_Migration_Test__c.sdl `
  --sfdc-username $env:DL2_SFDC_USERNAME `
  --sfdc-endpoint https://login.salesforce.com `
  --work-dir .\work\r3-live
```

## Independent verification

With the Salesforce CLI authenticated to the same org:

```powershell
sf org login web --alias dl2dev --instance-url https://login.salesforce.com
sf data query --target-org dl2dev --query "SELECT Id, Name, External_ID__c, Test_Name__c, Test_Amount__c, Test_Active__c FROM DL2_Migration_Test__c ORDER BY External_ID__c"
```

Verify the three rows, run the migration again to test idempotency, then change
`DL2-R3-002` in MariaDB and rerun to test update.
