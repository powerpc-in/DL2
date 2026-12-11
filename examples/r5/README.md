# R5 — PostgreSQL live checks

The isolated local cluster used for R5 listened on `127.0.0.1:5433` with the
existing `dl2` role and a trust-auth test cluster. No production service
authentication was changed.

```powershell
psql -h 127.0.0.1 -p 5433 -U dl2 -d dl2_demo -f examples/r5/pg-source.sql
psql -h 127.0.0.1 -p 5433 -U dl2 -d dl2_demo -f examples/r5/pg-target.sql
```

Database-to-Salesforce uses the R3 mapping and command with:

```text
--dialect postgresql
--url jdbc:postgresql://127.0.0.1:5433/dl2_demo
--db-user dl2
--query "SELECT external_id AS EXTERNAL_ID__C, name AS NAME, test_name AS TEST_NAME__C, test_amount AS TEST_AMOUNT__C, test_active AS TEST_ACTIVE__C FROM dl2_r5_source ORDER BY external_id"
--entity DL2_Migration_Test__c --operation upsert
--external-id-field External_ID__c
--mapping-file examples/r3/DL2_Migration_Test__c.sdl
--auth oauth
```

Salesforce-to-PostgreSQL uses:

```text
--direction salesforce-to-db --dialect postgresql
--url jdbc:postgresql://127.0.0.1:5433/dl2_demo --db-user dl2
--target-schema public --target-table dl2_salesforce_extract
--mapping-file examples/r5/pg-salesforce-to-db.sdl
--entity DL2_Migration_Test__c
--soql "SELECT Id, Name, External_ID__c, Test_Name__c, Test_Amount__c, Test_Active__c, CreatedDate FROM DL2_Migration_Test__c WHERE External_ID__c IN ('R5-PG-001','R5-PG-002') ORDER BY External_ID__c"
--write-mode insert --auth oauth
```

PostgreSQL native `BOOLEAN` was tested and rejected the upstream writer's
`"true"`/`"false"` text with `column ... is of type boolean but expression is of
type character varying`. The supported target design is a text-compatible
column (`VARCHAR(5)`). This is documented as a compatibility limitation.
