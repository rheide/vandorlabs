# Native standalone Ramps

The conversion keeps standalone Ramp Controllers, their Slab variant and generated controlled-ramp cells in scope. Vehicle adapters remain deferred. Existing portable `RampControllerData`, `RampCellData`, `ControllerPlatform`, `RampGeometry`, `RampAxis` and `VerticalRampGeometry` provide scalar persistence, bounded platform discovery and motion geometry. They do not replace the controller's snapshot/journal ownership protocol.

## Current native support

The default build registers both Ramp Controllers, generated parts, the
dedicated editor, and the durable standalone capture and return lanes. See the
[current recovery guide](../native-ramp-recovery.md) for actor and migration limits.

[Earlier implementation and test history](https://github.com/rheide/vandorlabs/blob/3.1.0/docs/development/native-ramps.md).
