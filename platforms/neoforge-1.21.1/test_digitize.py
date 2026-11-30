#!/usr/bin/env python3
"""Native completion-owned Digitize work, actual cold partial save and exact dynamic manufacturing."""
import argparse
import hashlib
import os
from pathlib import Path
from test_transmitter import ROOT,command,run,jdk_home
from test_sampled_materials import fixture_world
from navigation_test_artifact import snapshot
from native_test_artifacts import artifact_directory,retain_artifacts

OPTIONAL_MOD_FIXTURES = {
    'ferritecore': ('ferritecore-7.0.2-neoforge.jar', '235e2081dfe050d7642b0d432a786668f079168505ba5d6bf0ec70c962a36539'),
    'industrialrenewal': ('industrialrenewal-1.21.1-0.23.0B02.jar', '7f35c67c0d2fdf3f48d28d675954cf7ff9425dd91ccacab34d05c50dc29fb3c1'),
    'chisel': ('chisel-neoforge-2.0.1+mc1.21.1.jar', '66ae1f65374a7409af069d5ccde63a338d1754494555b3b5a00f1e862e50e2a6'),
    'cryonicconfig': ('cryonicconfig-neoforge-1.0.0+mc1.21.11.jar', 'a33856fd37d787b3bd4103d5c045e669c2f4274efb8d10f1ee0a759911a21e2c'),
    'architectury': ('architectury-13.0.12-neoforge.jar', 'aa558d884c9d35399bf5471e042d6be30c32e4a1cf0a5d06a4480ad49dba3ac0'),
    'immersiveengineering': ('ImmersiveEngineering-1.21.1-12.4.1-193.jar', 'b2f33ecd8a2e802a40a419a146f5ace579b1972150c9f16c9b1a500405b32f32'),
    'carpentersblocks': ('carpenterblocksrevived-neoforge-0.1.4.jar', 'b84b3edc7bcc7a5f46e7325a2e7f96e363d0f994ad438b0d088eb49aed094d8b'),
    'mekanism': ('Mekanism-1.21.1-10.7.19.85.jar', '004dbc9f3106f4d192aeaa1ee1190dd16ec9ca8059ed3d093b80034f4c574f43'),
    'mekanismadditions': ('MekanismAdditions-1.21.1-10.7.19.85.jar', '3d8a6ed67f5ccf3797ad9d5236ec4e22b74481aa9cd45636feb16f89e1d56311'),
    'mekanismgenerators': ('MekanismGenerators-1.21.1-10.7.19.85.jar', '0e5783b111e756f27b48c62b2f0e02fff750c77f7985ff809bfadc5f444ba4ac'),
    'scpfr': ('SCP Foundation Requisites 4.0.jar', '7e7f58ac323fd557f82009dee02161d51fa348f5b1d71034b5162a09f6633f0e'),
    'securitycraft': ('[1.21.1] SecurityCraft v1.10.2.1.jar', '75ac9e73c60caf58df7069f167dbacc00a640e1418207dff654f56a5fdb5f229'),
    'mcwdoors': ('mcw-doors-1.1.5-mc1.21.1neoforge.jar', '87261e309f5e10c9910169d5acbba613cab3a2d2270698b0bd47e657a45b0518'),
    'mcwtrpdoors': ('mcw-trapdoors-1.1.5-mc1.21.1neoforge.jar', '1408d46bc2e7515b25b4da8393f8dbb3d79bcd9fb6d51fcf26fe84734c2597af'),
    'material_decorations': ('material_decorations-neoforge-1.21-1.21.1-2.0.9.jar', 'ca16cfc07b9be57c2d3497945eedd8efa6f3cac9da30bf11859136d9712261d8'),
    'framedblocks': ('FramedBlocks-10.6.3.jar', '4c2d7de3bee56eb2d0e4e336734c7fc15fcbeb4f20cfc320e747722386f61b66'),
}
YUUSHYA_FIXTURES = {
    'architectury': OPTIONAL_MOD_FIXTURES['architectury'],
    'yuushya': ('yuushya-1.21.0-neoforge-2.3.0.jar', 'c410c51e1ecdd9d3ff55eb34b84d71da761a8990ec0993a766c9ba40e8c360e8'),
}

def optional_properties(out, directory, fixtures=OPTIONAL_MOD_FIXTURES):
    build = ROOT / 'platforms/neoforge-1.21.1/build'
    mods = {'vandorlabs': os.pathsep.join(str(build / path) for path in (
        'classes/java/main', 'resources/main', 'classes/java/smoke', 'resources/smoke'))}
    hashes = []
    for mod_id, (name, expected) in fixtures.items():
        path = (directory / name).resolve()
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        if digest != expected:
            raise ValueError('Optional fixture hash mismatch: ' + str(path))
        mods[mod_id] = str(path)
        hashes.append(f'{digest}  {name}')
    properties = out / 'dev-mod-folders.properties'
    properties.write_text(''.join(key+'='+value.replace('\\','\\\\')+'\n' for key,value in mods.items()))
    (out / 'optional-mods.sha256').write_text('\n'.join(hashes)+'\n')
    return properties.resolve()

@retain_artifacts
def main():
 parser=argparse.ArgumentParser();parser.add_argument('--tower-31',action='store_true');parser.add_argument('--optional-mods-dir',type=Path);parser.add_argument('--yuushya',action='store_true',help='Use only Yuushya Townscape and Architectury for the installed Tower focus');options=parser.parse_args()
 if options.optional_mods_dir and not options.tower_31:parser.error('--optional-mods-dir requires --tower-31')
 if options.yuushya and not options.optional_mods_dir:parser.error('--yuushya requires --optional-mods-dir and --tower-31')
 base=ROOT/'build/test-artifacts';base.mkdir(parents=True,exist_ok=True)
 out=Path(artifact_directory(prefix='digitize-',dir=base));saved=out/'saved-world';fixture_world(saved,0);frozen=snapshot(out,'before')
 env=dict(os.environ,JAVA_HOME=str(jdk_home(21)),JAVA_TOOL_OPTIONS=os.environ.get('JAVA_TOOL_OPTIONS','')+' -Dvandorlabs.digitizeChecks=true')
 if options.tower_31:env['JAVA_TOOL_OPTIONS']+=' -Dvandorlabs.tower31Checks=true'
 if options.optional_mods_dir:
  properties=optional_properties(out,options.optional_mods_dir,YUUSHYA_FIXTURES if options.yuushya else OPTIONAL_MOD_FIXTURES)
  env['JAVA_TOOL_OPTIONS']+=f' -Dvandorlabs.tower31Optional=true -Dfml.modFoldersFile="{properties}"'
  if options.yuushya:env['JAVA_TOOL_OPTIONS']+=' -Dvandorlabs.optionalYuushya=true'
 for phase in ('tower31',) if options.tower_31 else ('save','read'):
  phase_env=dict(env,JAVA_TOOL_OPTIONS=env['JAVA_TOOL_OPTIONS']+' -Dvandorlabs.digitizePhase='+phase)
  run(command('runServer','-PmodernServerRunDirectory='+str(saved),'-x','compileJava','-x','compileSmokeJava','-x','processResources'),out/(phase+'.log'),'[vandorlabs][digitize] '+phase+' PASS',phase_env)
 snapshot(out,'after',frozen,require_source_unchanged=False)
 print('Native Digitize PASS '+str(out),flush=True)
if __name__=='__main__':main()
