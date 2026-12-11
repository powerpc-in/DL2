# DL2 Data Migration Platform — Documentation Index

**Current direction:** Internal-use RDBMS extension of Salesforce Data Loader (see doc 12)  
**Foundation:** Salesforce Data Loader v67.0.0, commit `6cc5719ff4bbe9d240ec5de0ae6c21b3d2ac422a`  
**Production source modified:** No

> Documents 00–11 capture the original foundation and commercial-grade assessment.
> Some enterprise priorities in those documents are now deliberately deferred.
> [12 — Internal-use RDBMS reassessment](12-internal-rdbms-reassessment.md) is the
> current product direction. The approved architecture and upstream protections
> remain in force.

---

## Read in this order

1. **[00 — Assessment overview](00-assessment-overview.md)**  
   Executive summary, findings, recommendation, decisions requested, and limitations.

2. **[01 — Source, version and architecture](01-source-version-and-architecture.md)**  
   Exact release lineage, repository inventory, architecture, extension points, protected subsystem boundary.

3. **[02 — Existing functionality and limitations](02-existing-functionality-and-limitations.md)**  
   Full feature inventory, configuration behavior, DAO reuse assessment, gaps.

4. **[03 — Database connector feasibility](03-database-connector-feasibility.md)**  
   SQL Server, Snowflake, MySQL, PostgreSQL feasibility; drivers; licensing; connector SPI; testing.

5. **[04 — Windows deployment and session isolation](04-windows-deployment-and-session-isolation.md)**  
   Machine-wide installation design, directory/ACL model, launcher contract, per-user and per-session isolation, installer design, validation matrix.

6. **[05 — Regression baseline and test strategy](05-regression-baseline-and-test-strategy.md)**  
   Actual upstream test results, failure triage, hardening plan, test layers, CI gates.

7. **[06 — Architecture, structure and milestones](06-proposed-architecture-and-milestones.md)**  
   Sidecar module design, runtime components, domain model, execution/checkpoint/retry design, UI, milestone plan, governance.

8. **[07 — Installation and operations guide outline](07-installation-and-operations-guide-outline.md)**  
   Provisional administrator/user procedures and the required Milestone 7 documentation set.

9. **[08 — Architecture decision register](08-architecture-decision-register.md)**  
   Approved D1–D8 decisions, consequences, and change control.

10. **[09 — Mixed-sharing architecture](09-mixed-sharing-architecture.md)**  
    Private vs shared resources, ACLs, project locking, versioning, conflicts, and audit.

11. **[10 — Windows multi-user validation plan](10-windows-multiuser-validation-plan.md)**  
    D4 test matrix, current M1 evidence, gaps, and sign-off criteria.

12. **[11 — Milestone 1 report](11-milestone-1-report.md)**  
    Delivered scope, actual test evidence, open items, and the Milestone 2 boundary.

13. **[12 — Internal-use RDBMS reassessment](12-internal-rdbms-reassessment.md)**  
    Current internal-use scope, existing-vs-missing database capability matrix,
    driver decisions, recommended sequence, and R1 evidence.

14. **[13 — RDBMS connector status](13-rdbms-connector-status.md)**  
    Snowflake/SQL Server/MySQL driver decisions, shared design, live test
    evidence, Data Loader process handoff, and remaining gaps.

15. **[14 — R3 database-to-Salesforce execution](14-r3-database-to-salesforce.md)**  
    Encrypted Salesforce credentials, direct `databaseRead` execution through
    `DataLoaderRunner`, actual execution evidence, and live-validation status.

16. **[15 — R3 live OAuth acceptance](15-r3-live-acceptance.md)**  
    Developer Edition OAuth PKCE result, live upsert/idempotency/update/rejection
    evidence, output files, and security notes.

17. **[16 — R4 Salesforce-to-database extraction](16-r4-salesforce-to-database.md)**  
    Existing `DatabaseWriter` reverse path, CLI, mapping, insert/update
    semantics, live MariaDB evidence, and dialect limitations.

18. **[17 — R5 multi-RDBMS validation](17-r5-multi-rdbms-validation.md)**  
    MariaDB regression, PostgreSQL live reader/writer evidence, native boolean
    limitation, and pending SQL Server/Snowflake validation.

---

## Bottom line

- The classic Salesforce Data Loader should be preserved as an independent launch target.
- A **sidecar Maven reactor** using `com.dl2.*` is the safest way to add the migration platform without destabilizing upstream packages.
- The four requested databases are technically feasible through a new JDBC connector layer; licensing (especially MySQL Connector/J) and Snowflake driver complexity require decisions.
- Machine-wide installation and multi-session isolation are achievable **without modifying classic source**, by using a dedicated launcher plus `salesforce.config.dir`, per-session config/status/temp/log directories, and a machine-wide MSI.
- The upstream test suite is **not green as found**. It must be hardened and baselined before milestone gates can be enforced.
- Windows Server is not listed as supported by the v67.0.0 release notes; it must be validated and formally risk-accepted.

---

## Evidence

```text
artifacts/
  logs/
    baseline-as-found.log
    baseline-controlled.log
  inventory/
    source-files.csv
    java-classes.csv
    config-keys.csv
    config-property-metadata.csv
```

The complete upstream source is preserved under `upstream/dataloader-67.0.0/`; the official release under `release/v67.0.0/`.

---

## Approval requested

Approval of this package authorizes Milestone 1 only:

- create the DL2 fork/branch structure,
- scaffold the sidecar reactor,
- prototype the session-aware launcher and machine-wide installer,
- harden the regression harness,
- validate classic behavior and Windows multi-session isolation.

It does **not** authorize migration feature implementation. The specific decisions are listed in section 5 of the assessment overview.
