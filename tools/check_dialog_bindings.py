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

# These adapters use the shared widget factories for every interactive rectangle. Reject
# reintroducing a local button/field or repositioning one after it has been bound.
FACTORY_ONLY = {
    'GuiAPU', 'GuiAnimatedScreenSelector', 'GuiChipAppliance', 'GuiCoupler',
    'GuiProgrammableGlass', 'NativeGlassScreen',
    'GuiDuplifier', 'GuiMatterInfuser', 'GuiProgrammableArmor', 'GuiProgrammableLight',
    'GuiProgrammableTrapdoor', 'GuiSegmentedDoor', 'GuiSynthesisTower',
    'NativeApplianceScreen', 'NativeApuScreen', 'NativeArmorScreen', 'NativeBuilderScreen',
    'NativeCopifierScreen', 'NativeCouplerScreen', 'NativeInfuserScreen',
    'NativeNavigationTableScreen', 'NativePropulsionScreen', 'NativeSegmentedScreen',
    'NativeTrackScreen', 'NativeTrapdoorScreen', 'NativeVehicleControllerScreen',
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
    for name in sorted(FACTORY_ONLY):
        path = native.get(name) or forge[name]
        local = LOCAL_WIDGET.search(java_code(path))
        if local:
            raise ValueError(f'{name} bypasses its widget adapter at {local.group()!r}')
    inventory = {name for name, path in native.items()
                 if re.search(r'\bextends\s+(?:[\w.]+\.)?AbstractContainerScreen\s*<', java_code(path))}
    if bound != inventory:
        raise ValueError(f'Unregistered editors {sorted(inventory-bound)}, stale entries {sorted(bound-inventory)}')
    print(f'PASS {len(inventory)} container editor classes bound to portable layout definitions')


if __name__ == '__main__':
    check()
