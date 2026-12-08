# DL2 launcher payload
These command files are the unsigned Milestone 1 launcher prototype. They:
- resolve the read-only installation root,
- set the DL2 application classpath,
- select the private JRE if present, otherwise a managed Java 17,
- delegate session/config/status/temp isolation to `com.dl2.launcher.LauncherMain`.

The production launcher will be a signed executable with the same contract.
