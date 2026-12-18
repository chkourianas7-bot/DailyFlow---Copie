# Task Lifecycle Implementation Plan (Summary)

The detailed, task-by-task plan is:

`docs/superpowers/plans/2026-12-12-task-lifecycle-time-tracking.md`

That plan is the source of truth for execution. It contains exact files, interfaces, TDD steps, test commands, dependencies and checkpoints.

## Phase map

1. Room v5 schema, DAOs and migration — Tasks 1
2. Pure lifecycle, time, report and review logic — Tasks 2-4
3. Lifecycle repository and reboot recovery — Tasks 5-6
4. Task cards, task detail, next action and Home timer — Tasks 7-9
5. Status-aware notifications and Do Later/Stop — Tasks 10-11
6. Timeline, notes, corrections and overdue review — Tasks 12-13
7. Time Report and Daily Review — Task 14
8. Home priority order, Arabic strings, polish — Task 15
9. Backup, documentation, full regression and release — Task 16

## Dependency outline

```
Task 1 -> Task 2 -> Task 3 -> Task 4 -> Task 5 -> Task 6
                                      |-> Task 7 -> Task 8 -> Task 9
                                      |-> Task 10 -> Task 11
                                      |-> Task 12 -> Task 13
                                      |-> Task 14 -> Task 15
                                                      -> Task 16
```

Task 16 depends on all earlier tasks. Task 9 depends on Task 7 and Task 8. Task 14 depends on Tasks 3-6 and Task 8. Task 15 depends on Tasks 7-9 and Task 14.

## Testing rule

Every task must leave `testDebugUnitTest` green and `assembleDebug` compiling. Migration, notification, backup and recovery tasks also require their dedicated tests. Final gates are `testDebugUnitTest`, `assembleDebug`, `assembleDebugAndroidTest`, `lintDebug` and `assembleRelease`.

## Status

Design approved with changes. Detailed implementation plan written. No implementation code has been modified.
