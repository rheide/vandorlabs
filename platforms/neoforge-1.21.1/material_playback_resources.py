"""Direct (non-atlas) display textures for per-host playback; no global sprite animation."""
import json
import struct
import shutil
from pathlib import Path
from PIL import Image


def _source(root, name, suffix):
    for directory in ['texture-packs/additional', 'texture-packs/default', 'src/main/resources']:
        path=root/directory/('assets/vandorlabs/textures/blocks/'+name+suffix)
        if path.is_file():return path
    return None


def package_animation(root, name, base, assets, prefix):
    """Keep layered alpha artwork as PNG and ship legacy RGB deltas verbatim."""
    layered = _source(root, name, '_animated.png')
    if layered is not None:
        with Image.open(layered) as strip:
            count = strip.height // base.height
            if strip.width != base.width or strip.height != count * base.height or not 2 <= count <= 64 or max(base.size) > 128:
                raise ValueError('Layered playback dimensions: ' + str(layered))
        source = layered
    else:
        source = _source(root, name, '_animated.anim')
        if source is None:
            return None, 1
        with source.open('rb') as stream:
            magic, width, height, count, length = struct.unpack('>5sHHHI', stream.read(15))
        if (magic != b'VLTA\x02' or base.size != (width, height) or count < 2
                or width * height * count > 64 * 1024 * 1024 or length != (count - 1) * width * height * 3):
            raise ValueError('Compact playback header: ' + str(source))
    stem = prefix + '_animated'
    shutil.copyfile(source, assets / (stem + source.suffix))
    # Keep the public PNG texture ID so existing resource packs can override it.
    return 'vandorlabs:' + stem + '.png', count


class PlaybackResources:
    def __init__(self,root,assets):
        self.root=root;self.assets=assets;self.done={}
        self.displays={entry['id'] for entry in json.loads((root/'generated-resources/assets/vandorlabs/data/blocks.json').read_text()) if entry.get('type')=='display' and not entry.get('retired',False)}
        self.inputs={entry['id']:entry.get('frames',1) if entry.get('animated',False) else 1 for entry in json.loads((root/'generated-resources/assets/vandorlabs/data/input_surfaces.json').read_text())}
        source=_source(root,'screen_off','.png')
        if source is None:raise ValueError('Missing plain screen Off artwork')
        self.off='vandorlabs:textures/playback/screen_off.png';target=assets/'textures/playback/screen_off.png';target.parent.mkdir(parents=True,exist_ok=True)
        with Image.open(source) as image:image.convert('RGBA').save(target,optimize=True)

    def entry(self,original,canonical):
        if original.get('category')!='Screens':return None
        source=canonical['source'];key=canonical['id']
        if key in self.done:return self.done[key]
        path=_source(self.root,source,'.png')
        if path is None:raise ValueError('Missing playback static '+source)
        base=Image.open(path).convert('RGBA');prefix='textures/playback/'+key
        base.save(self.assets/(prefix+'_static.png'),optimize=True)
        texture='vandorlabs:'+prefix+'_static.png';animation=None;count=1
        input_source=source.startswith('console_inputs/');name=source[15:] if input_source else source
        if name.endswith('_static'):name=name[:-7]
        animated=self.inputs.get(name,1)>1 if input_source else name in self.displays
        if animated:
            animation,count=package_animation(self.root,source.removesuffix('_static'),base,self.assets,prefix)
        result=dict(staticTexture=texture,offTexture=self.off,animationTexture=animation,frameCount=count,aspect=base.width/base.height);self.done[key]=result;return result
