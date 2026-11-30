#!/usr/bin/env python3
"""Check that each container editor binds its designated portable layout on both loaders."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
# The second column is the production 1.12.2 binding, including specializations of shared screens.
BINDINGS = """
NativeApplianceScreen GuiChipAppliance ApplianceDialog
NativeApuScreen GuiAPU ApuDialog
NativeArmorScreen GuiProgrammableArmor ArmorDialog
NativeBinaryControlScreen GuiRedstoneChannel MountedControlDialog
NativeBufferScreen GuiStorageStatus BufferDialog
NativeBuilderScreen GuiSynthesisTower SynthesisDialog
NativeCanopyScreen GuiLargeCanopy CanopyDialog
NativeCockpitScreen GuiCockpit CockpitDialogLayout
NativeCopifierScreen GuiDuplifier CopifierDialog
NativeCopyScreen GuiCopyController CopyControllerDialog
NativeCouplerScreen GuiCoupler CouplerDialog
NativeCredentialReaderScreen GuiTokenSlot CredentialReaderDialog
NativeCubeScreen GuiProgrammableWall ProgrammableBlockDialog
NativeCubeScreen GuiProgrammableWall SlabStairDialog
NativeCubeScreen GuiProgrammableWall PlainWallDialog
NativeCubeScreen GuiProgrammableWall DiagonalWallDialog
NativeCubeScreen GuiProgrammableWall WallVariantDialog
NativeDoorScreen GuiSpaceDoor SpaceDoorDialog
NativeDriveScreen GuiNavigationTable DriveDialog
NativeGearScreen GuiModularGear GearDialog
NativeGlassScreen GuiProgrammableGlass GlassDialog
NativeInfuserScreen GuiMatterInfuser InfuserDialog
NativeLegacyLandingScreen GuiLandingGear LandingGearDialog
NativeLightScreen GuiProgrammableLight LightDialog
NativeNavigationTableScreen GuiNavigationTable NavigationTableDialog
NativeObserverScreen GuiNavigationTable ObserverDialog
NativePlateScreen GuiPressurePlate PlateDialog
NativePortScreen GuiResourcePort ResourcePortDialog
NativeProgrammerScreen GuiProgrammer ProgrammerDialog
NativePropulsionScreen GuiRedstoneChannel PropulsionDialog
NativeRackScreen GuiModuleRack ModuleRackDialog
NativeRampScreen GuiRampController RampDialog
NativeScreenScreen GuiAnimatedScreenSelector ScreenEditorDialog
NativeScreenScreen DisplayArmPane DisplayArmDialog
NativeSeatScreen GuiProgrammableChair SeatDialogLayout
NativeSeatScreen GuiConnectedSeat SeatDialogLayout
NativeSegmentedScreen GuiSegmentedDoor SegmentedDoorDialog
NativeStorageScreen GuiProgrammableWall ProgrammableBlockDialog
NativeSurfaceScreen GuiProgrammableSurface SurfaceDialog
NativeTrackScreen GuiTrack TrackDialog
NativeTrapdoorScreen GuiProgrammableTrapdoor TrapdoorDialog
NativeTriggerScreen GuiProgrammableTrigger TriggerDialog
NativeTurntableScreen GuiTurntable TurntableDialog
NativeVehicleControllerScreen VehicleClient VehicleControllerDialog
NativeWaypointScreen GuiAutopilot WaypointDialog
NativeWirelessScreen GuiWirelessRedstone WirelessDialog
TransmitterScreen GuiTransmitterItem WirelessDialog
""".splitlines()


# Delegated pages have production bindings too, but are not standalone container screens.
PANES = """
NativePortholePane GuiProgrammableWall PortholeDialog
NativePortholePane GuiProgrammableWall DiagonalGlassDialog
NativeGlassScreen GlassNavigationSettingsPane GlassNavigationDialog
NativeGlassNavigationField GlassNavigationSettingsPane GlassNavigationDialog
""".splitlines()

# Existing direct widget construction and resizing sites. All new adapters default to zero.
# Lower a ceiling when migrating the remaining bindings to ForgeDialogWidgets/NativeDialogWidgets.
LEGACY_SITES = {
    'DisplayArmPane': 1,
    'GuiAutopilot': 3,
    'GuiCockpit': 2,
    'GuiConnectedSeat': 2,
    'GuiCopyController': 4,
    'GuiLandingGear': 3,
    'GuiLargeCanopy': 1,
    'GuiModularGear': 6,
    'GuiModuleRack': 2,
    'GuiNavigationTable': 5,
    'GuiPressurePlate': 2,
    'GuiProgrammableChair': 3,
    'GuiProgrammableSurface': 1,
    'GuiProgrammableTrigger': 3,
    'GuiProgrammableWall': 2,
    'GuiProgrammer': 2,
    'GuiRampController': 5,
    'GuiRedstoneChannel': 10,
    'GuiResourcePort': 4,
    'GuiSpaceDoor': 1,
    'GuiStorageStatus': 1,
    'GuiTokenSlot': 3,
    'GuiTrack': 1,
    'GuiTransmitterItem': 2,
    'GuiTurntable': 1,
    'GuiWirelessRedstone': 3,
    'NativeBinaryControlScreen': 2,
    'NativeBufferScreen': 2,
    'NativeCanopyScreen': 1,
    'NativeCockpitScreen': 5,
    'NativeCopyScreen': 4,
    'NativeCredentialReaderScreen': 1,
    'NativeCubeScreen': 1,
    'NativeDoorScreen': 2,
    'NativeDriveScreen': 4,
    'NativeGearScreen': 5,
    'NativeLegacyLandingScreen': 3,
    'NativeLightScreen': 1,
    'NativeObserverScreen': 1,
    'NativePlateScreen': 2,
    'NativePortScreen': 5,
    'NativeProgrammerScreen': 1,
    'NativeRackScreen': 4,
    'NativeRampScreen': 5,
    'NativeScreenScreen': 5,
    'NativeSeatScreen': 4,
    'NativeStorageScreen': 1,
    'NativeSurfaceScreen': 3,
    'NativeTriggerScreen': 2,
    'NativeTurntableScreen': 2,
    'NativeWaypointScreen': 1,
    'NativeWirelessScreen': 3,
    'TransmitterScreen': 1,
    'VehicleClient': 4,
}

LOCAL_WIDGET = re.compile(
    r'\bnew\s+(?:[\w.]+\.)?(?:GuiButton\w*|GuiTextField|GuiSlider|EditBox|'
    r'Native\w*Button|NativeIntegerSlider|DialogControl)\s*\(|'
    r'\.(?:bounds|setX|setY|setPosition|setSize|setWidth|setHeight)\s*\('
)


def sources(directory):
    return {path.stem: path for path in (ROOT / directory).rglob('*.java')}


def java_code(path):
    # Strings, imports and documentation do not establish a live binding.
    text = re.sub(r'"(?:\\.|[^"\\])*"|//[^\n]*|/\*.*?\*/', ' ', path.read_text(encoding='utf-8'), flags=re.S)
    return re.sub(r'\bimport\s+[^;]+;', '', text)


def check():
    native = sources('platforms/neoforge-1.21.1/src/main/java')
    forge = sources('src/main/java')
    portable = sources('src/portable/java/com/vandorlabs/ui')
    bound = set()
    for line in filter(str.strip, BINDINGS + PANES):
        modern, source, layout = line.split()
        if line in BINDINGS:
            bound.add(modern)
        if layout not in portable:
            raise ValueError(f'{layout} must live in the portable UI package')
        usage = rf'\b{layout}\s*\.|\bnew\s+(?:[\w.]+\.)?{layout}\s*\('
        for path in (native[modern], forge[source]):
            if not re.search(usage, java_code(path)):
                raise ValueError(f'{path.name} is missing its {layout} binding')
    adapters = {name for line in filter(str.strip, BINDINGS + PANES) for name in line.split()[:2]}
    for name in sorted(adapters):
        path = native.get(name) or forge[name]
        count = len(LOCAL_WIDGET.findall(java_code(path)))
        allowed = LEGACY_SITES.get(name, 0)
        if count > allowed:
            raise ValueError(f'{name} has {count} direct widget sites (allowed {allowed}). Bind the portable control instead.')
    inventory = {name for name, path in native.items()
                 if re.search(r'\bextends\s+(?:[\w.]+\.)?AbstractContainerScreen\s*<', java_code(path))}
    if bound != inventory:
        raise ValueError(f'Unregistered editors {sorted(inventory-bound)}, stale entries {sorted(bound-inventory)}')
    print(f'PASS {len(inventory)} container editor classes bound to portable layout definitions')


if __name__ == '__main__':
    check()
